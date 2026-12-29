package com.pan115.player.domain

import com.pan115.player.data.model.CloudItem
import com.pan115.player.data.model.FileSortOrder
import com.pan115.player.data.model.UserSettings
import java.util.Locale

/**
 * Pure domain logic for cleaning up messy BT download directories:
 * - Filters out .nfo / .txt / .url / images / tiny sample videos
 * - Formats file sizes and durations consistently
 *
 * Video covers are extracted purely from local video frames (cloud thumbs and folder images are not used).
 */
object BtFolderProcessor {

    private val SAMPLE_REGEX = Regex("""(^|[._\-\s])sample([._\-\s]|$)""", RegexOption.IGNORE_CASE)

    fun processFolderItems(
        rawItems: List<CloudItem>,
        settings: UserSettings
    ): List<CloudItem> {
        val directories = rawItems.filter { it.isDirectory }
        val minBytes = settings.minVideoSizeMb.coerceAtLeast(0).toLong() * 1024L * 1024L

        val filteredFiles = rawItems.filter { item ->
            if (item.isDirectory) return@filter false
            if (!settings.filterNonVideoFiles) return@filter true
            if (!item.isVideo) return@filter false
            if (minBytes > 0L && item.sizeBytes in 1 until minBytes) return@filter false
            if (SAMPLE_REGEX.containsMatchIn(item.name) && item.sizeBytes < 150L * 1024L * 1024L) {
                return@filter false
            }
            true
        }

        val sortedDirs = sortItems(directories, settings.sortOrder, settings.sortAscending)
        val sortedFiles = sortItems(filteredFiles, settings.sortOrder, settings.sortAscending)
        return sortedDirs + sortedFiles
    }

    /**
     * If a cached subfolder contains exactly one qualifying main video, returns it
     * so the folder card can display its cover and offer 1-tap play.
     */
    fun findSingleMainVideo(
        childItems: List<CloudItem>,
        settings: UserSettings
    ): CloudItem? {
        val processed = processFolderItems(childItems, settings.copy(filterNonVideoFiles = true))
        val videos = processed.filter { it.isVideo }
        val subDirs = processed.filter { it.isDirectory }
        return if (videos.size == 1 && subDirs.isEmpty()) videos.first() else null
    }

    private fun sortItems(
        items: List<CloudItem>,
        order: FileSortOrder,
        ascending: Boolean
    ): List<CloudItem> {
        val comparator = when (order) {
            FileSortOrder.FILE_NAME -> Comparator<CloudItem> { a, b -> compareNatural(a.name, b.name) }
            FileSortOrder.FILE_SIZE -> compareBy<CloudItem> { it.sizeBytes }
            FileSortOrder.USER_PTIME -> compareBy<CloudItem> { maxOf(it.updatedAtSeconds, it.createdAtSeconds) }
        }
        return if (ascending) items.sortedWith(comparator) else items.sortedWith(comparator.reversed())
    }

    /**
     * Natural alphanumeric comparator so TV/anime episodes sort in human order
     * (e.g., EP1 < EP2 < EP10 instead of EP1 < EP10 < EP2).
     */
    internal fun compareNatural(a: String, b: String): Int {
        var ia = 0
        var ib = 0
        val lenA = a.length
        val lenB = b.length
        while (ia < lenA && ib < lenB) {
            val ca = a[ia]
            val cb = b[ib]
            if (ca.isDigit() && cb.isDigit()) {
                val startA = ia
                while (ia < lenA && a[ia].isDigit()) ia++
                val startB = ib
                while (ib < lenB && b[ib].isDigit()) ib++

                var nzA = startA
                while (nzA < ia - 1 && a[nzA] == '0') nzA++
                var nzB = startB
                while (nzB < ib - 1 && b[nzB] == '0') nzB++

                val sigLenA = ia - nzA
                val sigLenB = ib - nzB
                if (sigLenA != sigLenB) return sigLenA.compareTo(sigLenB)

                for (k in 0 until sigLenA) {
                    val diff = a[nzA + k].compareTo(b[nzB + k])
                    if (diff != 0) return diff
                }
                val rawLenDiff = (ia - startA).compareTo(ib - startB)
                if (rawLenDiff != 0) return rawLenDiff
            } else {
                val diff = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (diff != 0) return diff
                ia++
                ib++
            }
        }
        return (lenA - ia).compareTo(lenB - ib)
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatDurationSeconds(seconds: Long): String {
        if (seconds <= 0L) return ""
        val h = seconds / 3600L
        val m = (seconds % 3600L) / 60L
        val s = seconds % 60L
        return if (h > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%02d:%02d", m, s)
        }
    }

    fun formatTimeMs(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L) / 1000L)
        return formatDurationSeconds(totalSec).ifBlank { "00:00" }
    }

    /**
     * Inserts zero-width break opportunities after '.', '_', '-' so long dot-separated BT filenames
     * wrap cleanly at token boundaries instead of splitting words mid-token (e.g., "UH" / "D").
     */
    fun formatDisplayTitle(rawName: String): String {
        if (rawName.isEmpty()) return rawName
        return buildString(rawName.length + 12) {
            rawName.forEachIndexed { idx, ch ->
                append(ch)
                if ((ch == '.' || ch == '_' || ch == '-') && idx < rawName.lastIndex) {
                    append('\u200B')
                }
            }
        }
    }
}
