package com.pan115.player.domain

import com.pan115.player.data.model.CloudItem
import com.pan115.player.data.model.FileSortOrder
import com.pan115.player.data.model.UserSettings
import java.util.Locale

/**
 * Pure domain logic for cleaning up messy BT download directories:
 * - Filters out .nfo / .txt / .url / tiny sample videos
 * - Matches sibling BT poster/cover images to videos when appropriate
 * - Formats file sizes and durations consistently
 */
object BtFolderProcessor {

    private val SAMPLE_REGEX = Regex("""(^|[._\-\s])sample([._\-\s]|$)""", RegexOption.IGNORE_CASE)
    private val COVER_NAME_PRIORITY = listOf("poster", "cover", "folder", "fanart", "thumb")

    fun processFolderItems(
        rawItems: List<CloudItem>,
        settings: UserSettings
    ): List<CloudItem> {
        val directories = rawItems.filter { it.isDirectory }
        val images = rawItems.filter { !it.isDirectory && it.isImage }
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

        val bestFolderImageThumb = if (settings.useFolderImageAsCover) {
            pickBestFolderCoverImage(images)?.thumbUrl.orEmpty()
        } else {
            ""
        }

        val enrichedFiles = filteredFiles.map { video ->
            if (video.thumbUrl.isBlank() && video.localCoverPath.isNullOrBlank() && bestFolderImageThumb.isNotBlank()) {
                val matchedImage = findMatchingImageForVideo(video, images)?.thumbUrl.orEmpty()
                    .ifBlank { bestFolderImageThumb }
                video.copy(thumbUrl = matchedImage)
            } else {
                video
            }
        }

        val sortedDirs = sortItems(directories, settings.sortOrder, settings.sortAscending)
        val sortedFiles = sortItems(enrichedFiles, settings.sortOrder, settings.sortAscending)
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

    private fun pickBestFolderCoverImage(images: List<CloudItem>): CloudItem? {
        val withThumb = images.filter { it.thumbUrl.isNotBlank() }
        if (withThumb.isEmpty()) return null
        for (keyword in COVER_NAME_PRIORITY) {
            withThumb.firstOrNull { it.name.contains(keyword, ignoreCase = true) }?.let { return it }
        }
        return withThumb.maxByOrNull { it.sizeBytes }
    }

    private fun findMatchingImageForVideo(video: CloudItem, images: List<CloudItem>): CloudItem? {
        val baseName = video.name.substringBeforeLast('.')
        if (baseName.length < 3) return null
        return images.firstOrNull { img ->
            img.thumbUrl.isNotBlank() &&
                img.name.substringBeforeLast('.').equals(baseName, ignoreCase = true)
        }
    }

    private fun sortItems(
        items: List<CloudItem>,
        order: FileSortOrder,
        ascending: Boolean
    ): List<CloudItem> {
        val comparator = when (order) {
            FileSortOrder.FILE_NAME -> compareBy<CloudItem> { it.name.lowercase(Locale.getDefault()) }
            FileSortOrder.FILE_SIZE -> compareBy<CloudItem> { it.sizeBytes }
            FileSortOrder.USER_PTIME -> compareBy<CloudItem> { maxOf(it.updatedAtSeconds, it.createdAtSeconds) }
        }
        return if (ascending) items.sortedWith(comparator) else items.sortedWith(comparator.reversed())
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
