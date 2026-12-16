package com.mirnasir.mediaplayer

import android.app.Application
import android.app.RecoverableSecurityException
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.media.AudioManager
import android.os.Build
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ScanBundle(
    val videos: List<MediaEntry>,
    val audios: List<MediaEntry>,
    val videoFolders: List<FolderInfo>,
    val audioFolders: List<FolderInfo>
)

private val KNOWN_EXT = setOf(
    "mp4", "mkv", "webm", "3gp", "avi", "mov", "m4v", "ts",
    "mp3", "m4a", "wav", "aac", "ogg", "flac", "opus", "amr", "wma"
)

class PlayerViewModel(app: Application) : AndroidViewModel(app) {

    private val ctx: Context = app.applicationContext
    private val prefs = ctx.getSharedPreferences("AccessibleMediaPlayerPrefs", Context.MODE_PRIVATE)
    private val repo = MediaRepository(ctx)
    val player: ExoPlayer = PlayerProvider.get(ctx)

    // ---- UI state ----
    var videos by mutableStateOf<List<MediaEntry>>(emptyList())
        private set
    var audios by mutableStateOf<List<MediaEntry>>(emptyList())
        private set
    var videoFolders by mutableStateOf<List<FolderInfo>>(emptyList())
        private set
    var audioFolders by mutableStateOf<List<FolderInfo>>(emptyList())
        private set
    var activeItems by mutableStateOf<List<MediaEntry>>(emptyList())
        private set
    var currentIndex by mutableIntStateOf(0)
        private set
    var folderLabel by mutableStateOf("All Videos")
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var audioMode by mutableStateOf(prefs.getBoolean("isAudioOnlyMode", false))
        private set
    var repeat by mutableStateOf(
        RepeatSetting.values().getOrElse(prefs.getInt("repeatMode", 0)) { RepeatSetting.ALL }
    )
        private set
    var speedIndex by mutableIntStateOf(
        prefs.getInt("speedIndex", 0).coerceIn(0, SPEED_STEPS.lastIndex)
    )
        private set
    var sortMode by mutableStateOf(
        SortMode.values().firstOrNull { it.name == prefs.getString("sortMode", "") } ?: SortMode.NAME_AZ
    )
        private set
    var scanning by mutableStateOf(false)
        private set
    var scanDone by mutableStateOf(false)
        private set
    var permissionDenied by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set

    val messages = MutableSharedFlow<UiMsg>(extraBufferCapacity = 16)
    val writeRequests = MutableSharedFlow<IntentSender>(extraBufferCapacity = 1)

    // ---- internal ----
    private var savedFolderKey: String = prefs.getString("folderKey", "") ?: ""
    private var savedFolderLabel: String = prefs.getString("folderLabel", "") ?: ""
    private var playerDirty = true
    private var seeking = false
    private var pausedByLifecycle = false
    private var pendingAction: (() -> Unit)? = null

    val pool: List<MediaEntry> get() = if (audioMode) audios else videos
    val folders: List<FolderInfo> get() = if (audioMode) audioFolders else videoFolders
    val currentItem: MediaEntry? get() = activeItems.getOrNull(currentIndex)

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            refreshPlaying()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            refreshPlaying()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (playerDirty) return
            currentIndex = player.currentMediaItemIndex.coerceAtLeast(0)
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK
            ) {
                announceCurrent()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            say("Unable to play this file")
            refreshPlaying()
        }
    }

    init {
        player.repeatMode = repeat.toPlayerMode()
        player.setPlaybackSpeed(SPEED_STEPS[speedIndex])
        player.addListener(listener)
        viewModelScope.launch {
            while (true) {
                delay(500)
                updatePosition()
            }
        }
    }

    // ---------------------------------------------------------------- helpers
    fun say(text: String, toast: Boolean = true) {
        messages.tryEmit(UiMsg(text, toast))
    }

    private fun RepeatSetting.toPlayerMode(): Int = when (this) {
        RepeatSetting.ALL -> Player.REPEAT_MODE_ALL
        RepeatSetting.ONE -> Player.REPEAT_MODE_ONE
        RepeatSetting.OFF -> Player.REPEAT_MODE_OFF
    }

    private fun refreshPlaying() {
        val st = player.playbackState
        isPlaying = !playerDirty && player.playWhenReady &&
            st != Player.STATE_ENDED && st != Player.STATE_IDLE
    }

    private fun updatePosition() {
        if (seeking) return
        if (playerDirty || player.mediaItemCount == 0) {
            positionMs = 0L
            durationMs = 0L
            return
        }
        positionMs = player.currentPosition.coerceAtLeast(0L)
        val d = player.duration
        durationMs = if (d == C.TIME_UNSET) 0L else d.coerceAtLeast(0L)
    }

    private fun MediaEntry.toMediaItem(): MediaItem =
        MediaItem.Builder()
            .setMediaId(uri.toString())
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder().setTitle(name).setArtist(folderName).build()
            )
            .build()

    private fun savePrefs() {
        prefs.edit()
            .putBoolean("isAudioOnlyMode", audioMode)
            .putString("folderKey", savedFolderKey)
            .putString("folderLabel", savedFolderLabel)
            .putInt("repeatMode", repeat.ordinal)
            .putInt("speedIndex", speedIndex)
            .putString("sortMode", sortMode.name)
            .apply()
    }

    private fun startService() {
        runCatching { ctx.startService(Intent(ctx, PlaybackService::class.java)) }
    }

    private fun announceCurrent() {
        val item = currentItem ?: return
        say("${currentIndex + 1}/${activeItems.size}: ${item.name}", toast = false)
    }

    fun allFolder(): FolderInfo {
        val list = pool
        return FolderInfo(
            key = "",
            name = if (audioMode) "All Audio" else "All Videos",
            path = "",
            items = list,
            totalSize = list.sumOf { it.size },
            oldest = 0L,
            newest = 0L
        )
    }

    fun itemsForFolder(key: String): List<MediaEntry> =
        if (key.isEmpty()) pool else folders.firstOrNull { it.key == key }?.items ?: emptyList()

    // ---------------------------------------------------------------- scanning
    fun onStoragePermissionResult(granted: Boolean) {
        if (granted) {
            rescan()
        } else {
            permissionDenied = true
            say("Storage permission nahi mili. Browse Folder dabayen ya app settings se permission den.")
        }
    }

    fun rescan() {
        if (scanning) return
        scanning = true
        permissionDenied = false
        viewModelScope.launch {
            val bundle = withContext(Dispatchers.Default) {
                val r = repo.scan()
                ScanBundle(r.videos, r.audios, buildFolders(r.videos), buildFolders(r.audios))
            }
            videos = bundle.videos
            audios = bundle.audios
            videoFolders = bundle.videoFolders
            audioFolders = bundle.audioFolders
            scanning = false
            scanDone = true
            if (activeItems.isEmpty()) restoreFolder(autoPlay = false)
            if (videos.isEmpty() && audios.isEmpty()) {
                say("Koi media file nahi mili. Storage permission check karein aur Rescan karein.")
            } else {
                say("Scan complete: ${videos.size} videos, ${audios.size} audio files", toast = false)
            }
        }
    }

    private fun restoreFolder(autoPlay: Boolean) {
        val matched = if (savedFolderKey.isNotEmpty()) folders.firstOrNull { it.key == savedFolderKey } else null
        if (matched != null && matched.items.isNotEmpty()) {
            loadItems(matched.items, 0, autoPlay, matched.key, matched.name, persist = false, presorted = false)
        } else {
            loadItems(
                pool, 0, autoPlay, "", if (audioMode) "All Audio" else "All Videos",
                persist = false, presorted = false
            )
        }
    }

    // ---------------------------------------------------------------- playlist
    fun playItems(
        items: List<MediaEntry>,
        startIndex: Int,
        folderKey: String,
        label: String,
        persist: Boolean,
        presorted: Boolean
    ) = loadItems(items, startIndex, true, folderKey, label, persist, presorted)

    private fun loadItems(
        items: List<MediaEntry>,
        startIndex: Int,
        autoPlay: Boolean,
        folderKey: String,
        label: String,
        persist: Boolean,
        presorted: Boolean
    ) {
        val list = if (presorted) items else sortItems(items, sortMode)
        activeItems = list
        folderLabel = label
        if (persist) {
            savedFolderKey = folderKey
            savedFolderLabel = label
            savePrefs()
        }
        currentIndex = if (list.isEmpty()) 0 else startIndex.coerceIn(0, list.lastIndex)
        pausedByLifecycle = false

        if (list.isEmpty()) {
            player.stop()
            player.clearMediaItems()
            playerDirty = true
            refreshPlaying()
            return
        }
        if (autoPlay) {
            syncPlayer(true)
            startService()
        } else {
            player.stop()
            player.clearMediaItems()
            playerDirty = true
        }
        refreshPlaying()
        announceCurrent()
    }

    /** Playlist sirf tab ExoPlayer me daalte hain jab play karna ho (bari list par memory/time bachti hai). */
    private fun syncPlayer(play: Boolean) {
        val list = activeItems
        if (list.isEmpty()) {
            player.stop()
            player.clearMediaItems()
            playerDirty = true
            return
        }
        player.setMediaItems(list.map { it.toMediaItem() }, currentIndex.coerceIn(0, list.lastIndex), 0L)
        player.prepare()
        player.playWhenReady = play
        playerDirty = false
    }

    fun setSort(mode: SortMode) {
        sortMode = mode
        savePrefs()
        resortActive()
    }

    private fun resortActive() {
        if (activeItems.size <= 1) return
        val cur = currentItem
        val sorted = sortItems(activeItems, sortMode)
        val newIndex = sorted.indexOfFirst { it.uri == cur?.uri }.coerceAtLeast(0)
        activeItems = sorted
        currentIndex = newIndex
        if (!playerDirty) {
            val pos = player.currentPosition
            player.setMediaItems(sorted.map { it.toMediaItem() }, newIndex, pos)
        }
    }

    // ---------------------------------------------------------------- transport
    fun togglePlayPause() {
        if (activeItems.isEmpty()) {
            say("No media in current folder", toast = false)
            return
        }
        if (playerDirty) {
            syncPlayer(true)
            startService()
            refreshPlaying()
            say("Playing", toast = false)
            return
        }
        if (player.playWhenReady && player.playbackState != Player.STATE_ENDED) {
            player.pause()
            say("Paused", toast = false)
        } else {
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(player.currentMediaItemIndex, 0L)
            player.play()
            startService()
            say("Playing", toast = false)
        }
        refreshPlaying()
    }

    fun next() {
        if (activeItems.isEmpty()) return
        if (playerDirty) {
            currentIndex = (currentIndex + 1) % activeItems.size
            syncPlayer(true)
            startService()
            refreshPlaying()
            announceCurrent()
            return
        }
        if (player.hasNextMediaItem()) player.seekToNextMediaItem() else player.seekTo(0, 0L)
        player.play()
    }

    fun previous() {
        if (activeItems.isEmpty()) return
        if (playerDirty) {
            currentIndex = if (currentIndex - 1 < 0) activeItems.lastIndex else currentIndex - 1
            syncPlayer(true)
            startService()
            refreshPlaying()
            announceCurrent()
            return
        }
        if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem()
        else player.seekTo(activeItems.lastIndex, 0L)
        player.play()
    }

    private fun seekRelative(deltaMs: Long, message: String) {
        if (playerDirty || player.mediaItemCount == 0) return
        val d = player.duration
        if (d == C.TIME_UNSET || d <= 0) return
        player.seekTo((player.currentPosition + deltaMs).coerceIn(0L, d))
        say(message, toast = false)
    }

    fun seekForward() = seekRelative(10_000L, "Forwarded 10 seconds")
    fun seekBackward() = seekRelative(-10_000L, "Rewound 10 seconds")

    fun setSeeking(value: Boolean) {
        seeking = value
    }

    fun seekToFraction(fraction: Float) {
        if (playerDirty || player.mediaItemCount == 0) return
        val d = player.duration
        if (d == C.TIME_UNSET || d <= 0) return
        val target = (fraction.coerceIn(0f, 1f) * d).toLong()
        player.seekTo(target)
        positionMs = target
        say("Seeked to ${formatTime(target)}", toast = false)
    }

    fun cycleRepeat() {
        repeat = when (repeat) {
            RepeatSetting.ALL -> RepeatSetting.ONE
            RepeatSetting.ONE -> RepeatSetting.OFF
            RepeatSetting.OFF -> RepeatSetting.ALL
        }
        player.repeatMode = repeat.toPlayerMode()
        savePrefs()
        say(
            when (repeat) {
                RepeatSetting.ALL -> "Repeat all in folder"
                RepeatSetting.ONE -> "Repeat current track"
                RepeatSetting.OFF -> "Repeat off"
            }
        )
    }

    fun cycleSpeed() {
        speedIndex = (speedIndex + 1) % SPEED_STEPS.size
        player.setPlaybackSpeed(SPEED_STEPS[speedIndex])
        savePrefs()
        say("Playback speed ${SPEED_LABELS[speedIndex]}")
    }

    fun toggleAudioMode() {
        audioMode = !audioMode
        savePrefs()
        restoreFolder(autoPlay = true)
        say(if (audioMode) "Audio Mode enabled" else "Video Mode enabled")
    }

    fun adjustVolume(raise: Boolean) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            if (raise) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            AudioManager.FLAG_SHOW_UI
        )
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        say("Volume ${if (max > 0) cur * 100 / max else 0} percent", toast = false)
    }

    // ---------------------------------------------------------------- lifecycle
    fun onAppStopped() {
        val cur = currentItem
        if (!playerDirty && player.playWhenReady && cur != null && !cur.isAudio) {
            player.pause()
            pausedByLifecycle = true
        }
    }

    fun onAppStarted() {
        if (pausedByLifecycle) {
            pausedByLifecycle = false
            player.play()
        }
    }

    // ---------------------------------------------------------------- share
    fun shareCurrent() {
        val item = currentItem
        if (item == null) {
            say("No currently playing file to share")
            return
        }
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = if (item.isAudio) "audio/*" else "video/*"
                putExtra(Intent.EXTRA_STREAM, item.uri)
                clipData = ClipData.newRawUri("", item.uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Share Current Media")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(chooser)
        } catch (e: Exception) {
            say("Unable to share current file")
        }
    }

    // ---------------------------------------------------------------- rename
    fun onWriteRequestResult(granted: Boolean) {
        val action = pendingAction
        pendingAction = null
        if (granted) action?.invoke() else say("Permission denied")
    }

    private fun writeRequestSender(e: SecurityException, uri: android.net.Uri): IntentSender? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            MediaStore.createWriteRequest(ctx.contentResolver, listOf(uri)).intentSender
        } else if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
            e.userAction.actionIntent.intentSender
        } else {
            null
        }
    }

    private fun updateName(item: MediaEntry, newName: String): Boolean {
        val values = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, newName) }
        return ctx.contentResolver.update(item.uri, values, null, null) > 0
    }

    fun renameCurrent(raw: String) {
        val item = currentItem
        if (item == null) {
            say("No valid file selected to rename")
            return
        }
        var newName = raw.trim()
        if (newName.isEmpty()) {
            say("File name cannot be empty")
            return
        }
        if (newName.contains('/') || newName.contains('\\')) {
            say("File name cannot contain slash characters")
            return
        }
        val newExt = newName.substringAfterLast('.', "").lowercase()
        val oldExt = item.name.substringAfterLast('.', "")
        if (oldExt.isNotEmpty() && newExt !in KNOWN_EXT) newName += ".$oldExt"
        if (newName == item.name) {
            say("File name unchanged")
            return
        }
        val exists = (videos + audios).any {
            it.folderKey == item.folderKey && it.uri != item.uri && it.name.equals(newName, ignoreCase = true)
        }
        if (exists) {
            say("A file with this name already exists")
            return
        }
        val finalName = newName
        try {
            if (updateName(item, finalName)) applyRename(item, finalName) else say("Rename failed")
        } catch (e: SecurityException) {
            val sender = writeRequestSender(e, item.uri)
            if (sender != null) {
                pendingAction = {
                    try {
                        if (updateName(item, finalName)) applyRename(item, finalName) else say("Rename failed")
                    } catch (e2: Exception) {
                        say("Rename failed")
                    }
                }
                writeRequests.tryEmit(sender)
            } else {
                say("Rename failed: permission denied")
            }
        } catch (e: Exception) {
            say("Rename failed")
        }
    }

    private fun applyRename(old: MediaEntry, newName: String) {
        val updated = old.copy(name = newName)
        fun swap(list: List<MediaEntry>) = list.map { if (it.uri == old.uri) updated else it }
        videos = swap(videos)
        audios = swap(audios)
        activeItems = swap(activeItems)
        videoFolders = buildFolders(videos)
        audioFolders = buildFolders(audios)
        say("File renamed successfully", toast = false)
    }

    // ---------------------------------------------------------------- delete
    fun deleteCurrent() {
        val item = currentItem
        if (item == null) {
            say("No file to delete")
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val sender = MediaStore.createDeleteRequest(ctx.contentResolver, listOf(item.uri)).intentSender
            pendingAction = { onDeleted(item) }
            writeRequests.tryEmit(sender)
            return
        }
        try {
            if (ctx.contentResolver.delete(item.uri, null, null) > 0) onDeleted(item) else say("Could not delete file")
        } catch (e: SecurityException) {
            val sender = if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
                e.userAction.actionIntent.intentSender
            } else null
            if (sender != null) {
                pendingAction = {
                    try {
                        if (ctx.contentResolver.delete(item.uri, null, null) > 0) onDeleted(item)
                        else say("Could not delete file")
                    } catch (e2: Exception) {
                        say("Could not delete file")
                    }
                }
                writeRequests.tryEmit(sender)
            } else {
                say("Could not delete file")
            }
        } catch (e: Exception) {
            say("Could not delete file")
        }
    }

    private fun onDeleted(item: MediaEntry) {
        videos = videos.filter { it.uri != item.uri }
        audios = audios.filter { it.uri != item.uri }
        videoFolders = buildFolders(videos)
        audioFolders = buildFolders(audios)

        val idx = activeItems.indexOfFirst { it.uri == item.uri }
        if (idx >= 0) {
            activeItems = activeItems.toMutableList().also { it.removeAt(idx) }
            if (!playerDirty && idx < player.mediaItemCount) player.removeMediaItem(idx)
            currentIndex = when {
                activeItems.isEmpty() -> 0
                idx < currentIndex -> currentIndex - 1
                currentIndex > activeItems.lastIndex -> activeItems.lastIndex
                else -> currentIndex
            }
            if (activeItems.isEmpty()) {
                player.stop()
                player.clearMediaItems()
                playerDirty = true
            }
        }
        refreshPlaying()
        say("File deleted")
    }

    override fun onCleared() {
        player.removeListener(listener)
        runCatching { ctx.stopService(Intent(ctx, PlaybackService::class.java)) }
        PlayerProvider.release()
        super.onCleared()
    }
}
