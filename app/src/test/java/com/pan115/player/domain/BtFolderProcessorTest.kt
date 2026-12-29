package com.pan115.player.domain

import com.pan115.player.data.model.CloudItem
import com.pan115.player.data.model.FileSortOrder
import com.pan115.player.data.model.UserSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BtFolderProcessorTest {

    private fun makeItem(
        id: String,
        name: String,
        isDir: Boolean = false,
        sizeMb: Long = 0L,
        isVideo: Boolean = false,
        isImage: Boolean = false,
        thumbUrl: String = "",
        updatedAt: Long = 1000L
    ) = CloudItem(
        id = id,
        parentId = "0",
        name = name,
        isDirectory = isDir,
        sizeBytes = sizeMb * 1024L * 1024L,
        pickCode = "pc_$id",
        sha1 = "sha_$id",
        thumbUrl = thumbUrl,
        isVideo = isVideo,
        isImage = isImage,
        updatedAtSeconds = updatedAt
    )

    @Test
    fun processFolderItems_filtersBtJunkAndDoesNotAttachSiblingOrCloudCovers() {
        val items = listOf(
            makeItem("d1", "Season 1", isDir = true),
            makeItem("f1", "readme.txt", sizeMb = 1),
            makeItem("f2", "movie.nfo", sizeMb = 1),
            makeItem("f3", "video.sample.mkv", sizeMb = 80, isVideo = true),
            makeItem("f4", "promo_ad.mp4", sizeMb = 12, isVideo = true),
            makeItem("f5", "poster.jpg", sizeMb = 2, isImage = true, thumbUrl = "https://img.115.com/poster.jpg"),
            makeItem("f6", "Main.Video.4K.mkv", sizeMb = 14_500, isVideo = true, thumbUrl = "")
        )

        val processed = BtFolderProcessor.processFolderItems(
            rawItems = items,
            settings = UserSettings(
                filterNonVideoFiles = true,
                minVideoSizeMb = 50,
                useFolderImageAsCover = true
            )
        )

        assertEquals(2, processed.size)
        assertEquals("d1", processed[0].id)
        assertEquals("f6", processed[1].id)
        // Covers must come purely from local frame extraction, never from sibling images
        assertEquals("", processed[1].thumbUrl)
    }

    @Test
    fun findSingleMainVideo_detectsSingleVideoBtFolder() {
        val items = listOf(
            makeItem("f1", "info.nfo", sizeMb = 1),
            makeItem("f2", "cover.jpg", sizeMb = 3, isImage = true, thumbUrl = "https://img.115.com/c.jpg"),
            makeItem("f3", "Sample-clip.mkv", sizeMb = 40, isVideo = true),
            makeItem("f4", "Full.Feature.2160p.mkv", sizeMb = 18_000, isVideo = true)
        )

        val single = BtFolderProcessor.findSingleMainVideo(items, UserSettings())
        assertNotNull(single)
        assertEquals("f4", single!!.id)

        // Adding a second real video disables single-video shortcut
        val multi = items + makeItem("f5", "Part2.2160p.mkv", sizeMb = 12_000, isVideo = true)
        assertNull(BtFolderProcessor.findSingleMainVideo(multi, UserSettings()))
    }

    @Test
    fun sortingAndFormatting_workCorrectly() {
        val items = listOf(
            makeItem("v1", "B.mkv", sizeMb = 4000, isVideo = true, updatedAt = 200),
            makeItem("v2", "A.mkv", sizeMb = 12000, isVideo = true, updatedAt = 100)
        )

        val bySizeDesc = BtFolderProcessor.processFolderItems(
            items,
            UserSettings(sortOrder = FileSortOrder.FILE_SIZE, sortAscending = false)
        )
        assertEquals("v2", bySizeDesc[0].id)

        val byNameAsc = BtFolderProcessor.processFolderItems(
            items,
            UserSettings(sortOrder = FileSortOrder.FILE_NAME, sortAscending = true)
        )
        assertEquals("v2", byNameAsc[0].id)

        assertEquals("1.50 GB", BtFolderProcessor.formatFileSize((1.5 * 1024 * 1024 * 1024).toLong()))
        assertEquals("1:05:09", BtFolderProcessor.formatDurationSeconds(3909))
        assertEquals("08:05", BtFolderProcessor.formatDurationSeconds(485))
        assertEquals("00:00", BtFolderProcessor.formatTimeMs(0))
    }

    @Test
    fun naturalNameSort_ordersEpisodesHumanNaturally() {
        val episodes = listOf(
            makeItem("e10", "Show.EP10.2160p.mkv", sizeMb = 5000, isVideo = true),
            makeItem("e2", "Show.EP2.2160p.mkv", sizeMb = 5000, isVideo = true),
            makeItem("e1", "Show.EP1.2160p.mkv", sizeMb = 5000, isVideo = true),
            makeItem("e12", "Show.EP12.2160p.mkv", sizeMb = 5000, isVideo = true)
        )

        val sorted = BtFolderProcessor.processFolderItems(
            episodes,
            UserSettings(sortOrder = FileSortOrder.FILE_NAME, sortAscending = true)
        )

        assertEquals(listOf("e1", "e2", "e10", "e12"), sorted.map { it.id })
    }
}
