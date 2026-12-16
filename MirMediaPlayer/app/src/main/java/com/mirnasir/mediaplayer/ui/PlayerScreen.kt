package com.mirnasir.mediaplayer.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.mirnasir.mediaplayer.PlayerViewModel
import com.mirnasir.mediaplayer.RepeatSetting
import com.mirnasir.mediaplayer.SPEED_LABELS
import com.mirnasir.mediaplayer.formatTime
import kotlin.math.abs

fun requiredPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 33 -> arrayOf(
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_AUDIO,
        Manifest.permission.POST_NOTIFICATIONS
    )
    Build.VERSION.SDK_INT >= 29 -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    else -> arrayOf(
        Manifest.permission.READ_EXTERNAL_STORAGE,
        Manifest.permission.WRITE_EXTERNAL_STORAGE
    )
}

fun hasMediaPermission(ctx: Context): Boolean {
    fun granted(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
    return if (Build.VERSION.SDK_INT >= 33) {
        granted(Manifest.permission.READ_MEDIA_VIDEO) || granted(Manifest.permission.READ_MEDIA_AUDIO)
    } else {
        granted(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowScope.ActionButton(
    label: String,
    description: String,
    color: Color,
    onLongClick: (() -> Unit)? = null,
    longClickLabel: String? = null,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .weight(1f)
            .padding(2.dp)
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(color)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = longClickLabel,
                role = Role.Button
            )
            .semantics { contentDescription = description }
            .padding(4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoArea(vm: PlayerViewModel) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(240.dp)
            .padding(2.dp)
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    player = vm.player
                }
            },
            update = { it.player = vm.player },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize()
        )
        // Gestures + accessibility ke liye transparent layer
        Box(
            Modifier
                .matchParentSize()
                .semantics {
                    contentDescription = "Video screen. Double tap to play or pause"
                    onClick(label = "Play or pause") {
                        vm.togglePlayPause()
                        true
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { vm.togglePlayPause() })
                }
                .pointerInput(Unit) {
                    var totalX = 0f
                    var totalY = 0f
                    detectDragGestures(
                        onDragStart = {
                            totalX = 0f
                            totalY = 0f
                        },
                        onDragEnd = {
                            val ax = abs(totalX)
                            val ay = abs(totalY)
                            val minDist = 60.dp.toPx()
                            if (ay >= ax && ay > minDist) {
                                if (totalY > 0) vm.previous() else vm.next()
                            } else if (ax > minDist) {
                                if (totalX > 0) vm.seekForward() else vm.seekBackward()
                            }
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            totalX += amount.x
                            totalY += amount.y
                        }
                    )
                }
        )
    }
}

@Composable
fun PlayerScreen(vm: PlayerViewModel) {
    val context = LocalContext.current
    val view = LocalView.current
    var dialog by remember { mutableStateOf<Dlg>(Dlg.None) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        vm.onStoragePermissionResult(hasMediaPermission(context))
    }
    val senderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        vm.onWriteRequestResult(result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(Unit) {
        if (hasMediaPermission(context)) vm.rescan() else permissionLauncher.launch(requiredPermissions())
    }
    LaunchedEffect(Unit) {
        vm.writeRequests.collect { sender ->
            senderLauncher.launch(IntentSenderRequest.Builder(sender).build())
        }
    }
    LaunchedEffect(Unit) {
        vm.messages.collect { msg ->
            val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
            val screenReader = am.isEnabled && am.isTouchExplorationEnabled
            if (screenReader) {
                view.announceForAccessibility(msg.text)
            } else if (msg.toast) {
                Toast.makeText(context, msg.text, Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Video background me jaye to pause, wapas aaye to resume
    val activity = remember(context) { context.findActivity() }
    DisposableEffect(activity) {
        val lifecycle = (activity as? ComponentActivity)?.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> vm.onAppStopped()
                Lifecycle.Event.ON_START -> vm.onAppStarted()
                else -> Unit
            }
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }

    val keepOn = vm.isPlaying && !vm.audioMode
    SideEffect { view.keepScreenOn = keepOn }
    DisposableEffect(Unit) { onDispose { view.keepScreenOn = false } }

    val item = vm.currentItem
    val modeLabel = if (vm.audioMode) "Audio Mode" else "Video Mode"
    val trackText = when {
        item != null -> "[$modeLabel | ${vm.folderLabel}] ${vm.currentIndex + 1}/${vm.activeItems.size}: ${item.name}"
        vm.scanning -> "Scanning storage & folders in background..."
        vm.permissionDenied -> "Storage permission chahiye. Browse Folder dabayen aur permission den."
        else -> "[$modeLabel] No matching media files found"
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Bg, contentColor = Color.White) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(6.dp)
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(2.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Indigo)
                    .padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(trackText, color = Color.White, fontSize = 17.sp, textAlign = TextAlign.Center)
            }

            if (vm.audioMode) {
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(2.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF283593))
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Audio Mode Active", color = Color(0xFFFFF59D), fontSize = 15.sp)
                }
            } else {
                Spacer(Modifier.height(4.dp))
                VideoArea(vm)
            }

            // ---- waqt + slider ----
            var dragging by remember { mutableStateOf(false) }
            var dragFraction by remember { mutableFloatStateOf(0f) }
            val duration = vm.durationMs
            val fraction = if (duration > 0) (vm.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
            val shown = if (dragging) dragFraction else fraction
            val shownPos = if (dragging) (dragFraction * duration).toLong() else vm.positionMs
            val timeText = "${formatTime(shownPos)} / ${formatTime(duration)}"

            Text(
                timeText,
                color = Color(0xFFE8EAF6),
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp)
            )
            Slider(
                value = shown,
                onValueChange = {
                    dragging = true
                    dragFraction = it
                    vm.setSeeking(true)
                },
                onValueChangeFinished = {
                    vm.seekToFraction(dragFraction)
                    dragging = false
                    vm.setSeeking(false)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = "Playback position slider"
                        stateDescription = "${formatTime(shownPos)} of ${formatTime(duration)}"
                    }
            )

            // ---- Qatar 1 ----
            Row(Modifier.fillMaxWidth()) {
                ActionButton("Prev", "Previous item in current folder", Color(0xFF3949AB)) { vm.previous() }
                ActionButton(
                    if (vm.isPlaying) "Pause" else "Play",
                    if (vm.isPlaying) "Pause playback" else "Play media",
                    Color(0xFF00897B)
                ) { vm.togglePlayPause() }
                ActionButton("Next", "Next item in current folder", Color(0xFF3949AB)) { vm.next() }
            }
            // ---- Qatar 2 ----
            Row(Modifier.fillMaxWidth()) {
                ActionButton("-10s", "Rewind 10 seconds", Color(0xFF5E35B1)) { vm.seekBackward() }
                ActionButton("+10s", "Forward 10 seconds", Color(0xFF5E35B1)) { vm.seekForward() }
                ActionButton(
                    if (vm.audioMode) "Video Mode" else "Audio Mode",
                    if (vm.audioMode) "Switch to Video Mode" else "Switch to Audio Mode",
                    if (vm.audioMode) Color(0xFF2E7D32) else Color(0xFFE65100)
                ) { vm.toggleAudioMode() }
            }
            // ---- Qatar 3 ----
            Row(Modifier.fillMaxWidth()) {
                val repeatLabel = when (vm.repeat) {
                    RepeatSetting.ALL -> "Rep: All"
                    RepeatSetting.ONE -> "Rep: One"
                    RepeatSetting.OFF -> "Rep: Off"
                }
                val repeatDesc = when (vm.repeat) {
                    RepeatSetting.ALL -> "Repeat all. Tap to change"
                    RepeatSetting.ONE -> "Repeat one. Tap to change"
                    RepeatSetting.OFF -> "Repeat off. Tap to change"
                }
                val repeatColor = when (vm.repeat) {
                    RepeatSetting.ALL -> Color(0xFF1565C0)
                    RepeatSetting.ONE -> Color(0xFF00838F)
                    RepeatSetting.OFF -> Color(0xFF455A64)
                }
                ActionButton(repeatLabel, repeatDesc, repeatColor) { vm.cycleRepeat() }
                ActionButton(
                    SPEED_LABELS[vm.speedIndex],
                    "Playback speed ${SPEED_LABELS[vm.speedIndex]}. Tap to change",
                    Color(0xFF6A1B9A)
                ) { vm.cycleSpeed() }
                ActionButton(
                    "Browse Folder",
                    "Browse folders with sorting and search. Long press to rescan storage",
                    Color(0xFF1E88E5),
                    onLongClick = {
                        if (vm.scanning) vm.say("Scan pehle se jari hai")
                        else {
                            vm.say("Storage dobara scan ho raha hai")
                            vm.rescan()
                        }
                    },
                    longClickLabel = "Rescan storage"
                ) {
                    if (!hasMediaPermission(context)) {
                        permissionLauncher.launch(requiredPermissions())
                    } else if (vm.folders.isEmpty()) {
                        if (vm.scanning) {
                            vm.say("Scan abhi jari hai, kuch der baad dobara koshish karein")
                        } else {
                            vm.say("Koi folder nahi mila. Dobara scan shuru kar raha hoon")
                            vm.rescan()
                        }
                    } else {
                        dialog = Dlg.Folders
                    }
                }
                ActionButton("Search", "Search folders or audio and video files", Color(0xFF0277BD)) {
                    dialog = Dlg.MainSearchInput
                }
            }
            // ---- Qatar 4 ----
            Row(Modifier.fillMaxWidth()) {
                ActionButton("Vol -", "Decrease media volume", Color(0xFF00695C)) { vm.adjustVolume(false) }
                ActionButton("Vol +", "Increase media volume", Color(0xFF00695C)) { vm.adjustVolume(true) }
                ActionButton("Rename", "Rename current file", Color(0xFF6D4C41)) {
                    if (vm.currentItem == null) vm.say("No valid file selected to rename")
                    else dialog = Dlg.Rename
                }
                ActionButton("Share", "Share currently playing file", Color(0xFF039BE5)) {
                    dialog = Dlg.None
                    vm.shareCurrent()
                }
            }
            // ---- Qatar 5 ----
            Row(Modifier.fillMaxWidth()) {
                ActionButton("Delete", "Delete current file", Color(0xFFC62828)) {
                    if (vm.currentItem == null) vm.say("No file to delete")
                    else dialog = Dlg.ConfirmDelete
                }
                ActionButton("About", "About this app and usage guide", Color(0xFF37474F)) {
                    dialog = Dlg.About
                }
            }
        }
    }

    DialogHost(vm, dialog) { dialog = it }
}
