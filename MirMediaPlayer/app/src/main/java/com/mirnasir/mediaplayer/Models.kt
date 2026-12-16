package com.mirnasir.mediaplayer

import android.net.Uri
import java.util.Locale

data class MediaEntry(
    val uri: Uri,
    val id: Long,
    val name: String,
    val folderKey: String,
    val folderName: String,
    val folderPath: String,
    val size: Long,
    val modified: Long,
    val isAudio: Boolean
) {
    val lname: String = name.lowercase()
}

data class FolderInfo(
    val key: String,
    val name: String,
    val path: String,
    val items: List<MediaEntry>,
    val totalSize: Long,
    val oldest: Long,
    val newest: Long
) {
    val lname: String = name.lowercase()
}

enum class SortMode(val label: String, val short: String) {
    NAME_AZ("Name: A to Z", "A to Z"),
    NAME_ZA("Name: Z to A", "Z to A"),
    SIZE_LARGEST("Size: Largest First", "Largest First"),
    SIZE_SMALLEST("Size: Smallest First", "Smallest First"),
    DATE_OLDEST("Date: Oldest First", "Oldest First"),
    DATE_NEWEST("Date: Newest First", "Newest First")
}

enum class RepeatSetting { ALL, ONE, OFF }

data class UiMsg(val text: String, val toast: Boolean = true)

val SPEED_STEPS = listOf(1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
val SPEED_LABELS = listOf("1.0x", "1.25x", "1.5x", "1.75x", "2.0x")

fun formatTime(ms: Long): String {
    val total = (if (ms < 0) 0L else ms) / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%02d:%02d", m, s)
}

private val itemNameOrder = compareBy<MediaEntry> { it.lname }
private val folderNameOrder = compareBy<FolderInfo> { it.lname }

fun sortItems(list: List<MediaEntry>, mode: SortMode): List<MediaEntry> = when (mode) {
    SortMode.NAME_AZ -> list.sortedWith(itemNameOrder)
    SortMode.NAME_ZA -> list.sortedWith(itemNameOrder.reversed())
    SortMode.SIZE_LARGEST -> list.sortedWith(compareByDescending<MediaEntry> { it.size }.then(itemNameOrder))
    SortMode.SIZE_SMALLEST -> list.sortedWith(compareBy<MediaEntry> { it.size }.then(itemNameOrder))
    SortMode.DATE_OLDEST -> list.sortedWith(compareBy<MediaEntry> { it.modified }.then(itemNameOrder))
    SortMode.DATE_NEWEST -> list.sortedWith(compareByDescending<MediaEntry> { it.modified }.then(itemNameOrder))
}

fun sortFolders(list: List<FolderInfo>, mode: SortMode): List<FolderInfo> = when (mode) {
    SortMode.NAME_AZ -> list.sortedWith(folderNameOrder)
    SortMode.NAME_ZA -> list.sortedWith(folderNameOrder.reversed())
    SortMode.SIZE_LARGEST -> list.sortedWith(compareByDescending<FolderInfo> { it.totalSize }.then(folderNameOrder))
    SortMode.SIZE_SMALLEST -> list.sortedWith(compareBy<FolderInfo> { it.totalSize }.then(folderNameOrder))
    SortMode.DATE_OLDEST -> list.sortedWith(compareBy<FolderInfo> { it.oldest }.then(folderNameOrder))
    SortMode.DATE_NEWEST -> list.sortedWith(compareByDescending<FolderInfo> { it.newest }.then(folderNameOrder))
}

fun buildFolders(list: List<MediaEntry>): List<FolderInfo> =
    list.groupBy { it.folderKey }.map { (key, items) ->
        val first = items.first()
        FolderInfo(
            key = key,
            name = first.folderName,
            path = first.folderPath,
            items = items,
            totalSize = items.sumOf { it.size },
            oldest = items.minOf { it.modified },
            newest = items.maxOf { it.modified }
        )
    }

fun filterItems(pool: List<MediaEntry>, query: String): List<MediaEntry> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return pool
    return pool.filter { it.lname.contains(q) || it.folderName.lowercase().contains(q) }
}
