package com.mirnasir.mediaplayer

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.File

/** MediaStore se saari video aur audio files ki list leta hai (scoped storage friendly). */
class MediaRepository(private val context: Context) {

    data class ScanResult(val videos: List<MediaEntry>, val audios: List<MediaEntry>)

    fun scan(): ScanResult = ScanResult(
        videos = query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, false),
        audios = query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true)
    )

    private fun query(collection: Uri, isAudio: Boolean): List<MediaEntry> {
        val result = ArrayList<MediaEntry>()
        val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val projection = if (modern) {
            arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_MODIFIED,
                MediaStore.MediaColumns.RELATIVE_PATH,
                MediaStore.MediaColumns.VOLUME_NAME
            )
        } else {
            arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_MODIFIED,
                MediaStore.MediaColumns.DATA
            )
        }
        try {
            context.contentResolver.query(collection, projection, null, null, null)?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val modCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                val pathCol = c.getColumnIndexOrThrow(
                    if (modern) MediaStore.MediaColumns.RELATIVE_PATH else MediaStore.MediaColumns.DATA
                )
                val volCol = if (modern) c.getColumnIndexOrThrow(MediaStore.MediaColumns.VOLUME_NAME) else -1

                while (c.moveToNext()) {
                    val name = c.getString(nameCol) ?: continue
                    val id = c.getLong(idCol)
                    val size = c.getLong(sizeCol)
                    val modified = c.getLong(modCol) * 1000L
                    val raw = c.getString(pathCol) ?: ""

                    val key: String
                    val folderName: String
                    val folderPath: String
                    if (modern) {
                        val rel = raw.trim('/')
                        val vol = if (volCol >= 0) (c.getString(volCol) ?: "external_primary") else "external_primary"
                        key = "$vol:$rel"
                        folderPath = rel
                        folderName = if (rel.isEmpty()) {
                            if (vol == "external_primary") "Internal Storage" else "SD Card"
                        } else {
                            rel.substringAfterLast('/')
                        }
                    } else {
                        val parent = File(raw).parent ?: ""
                        key = parent.ifEmpty { "/" }
                        folderPath = parent
                        folderName = parent.substringAfterLast('/').ifEmpty { "Storage" }
                    }

                    result.add(
                        MediaEntry(
                            uri = ContentUris.withAppendedId(collection, id),
                            id = id,
                            name = name,
                            folderKey = key,
                            folderName = folderName,
                            folderPath = folderPath,
                            size = size,
                            modified = modified,
                            isAudio = isAudio
                        )
                    )
                }
            }
        } catch (e: Exception) {
            // permission na ho ya provider available na ho to khali list wapas
        }
        return result
    }
}
