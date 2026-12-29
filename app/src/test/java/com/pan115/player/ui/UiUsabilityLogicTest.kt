package com.pan115.player.ui

import com.pan115.player.data.model.CloudItem
import com.pan115.player.domain.BtFolderProcessor
import com.pan115.player.ui.browser.BrowserItemFilter
import com.pan115.player.ui.browser.BrowserUiState
import com.pan115.player.ui.update.formatReleaseNotesForDisplay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiUsabilityLogicTest {

    @Test
    fun formatDisplayTitle_insertsZeroWidthBreakAfterDelimiters() {
        val formatted = BtFolderProcessor.formatDisplayTitle("Dune.Part.Two_2160p-REMUX.mkv")
        assertTrue(formatted.contains(".\u200B"))
        assertTrue(formatted.contains("_\u200B"))
        assertTrue(formatted.contains("-\u200B"))
        assertFalse(formatted.endsWith("\u200B"))
    }

    @Test
    fun formatReleaseNotesForDisplay_stripsMarkdownAndTidiesCompareUrl() {
        val raw = """
            ## What's Changed
            - **液态玻璃** 全面优化
            * 新增 `锁屏防误触`
            **Full Changelog**: https://github.com/hestudy/115s/compare/v0.1.0...v0.2.0
        """.trimIndent()

        val formatted = formatReleaseNotesForDisplay(raw)
        assertFalse(formatted.contains("**"))
        assertFalse(formatted.contains("https://github.com"))
        assertTrue(formatted.contains("• 液态玻璃 全面优化"))
        assertTrue(formatted.contains("• 新增 锁屏防误触"))
        assertTrue(formatted.contains("• 完整版本变更：v0.1.0 → v0.2.0"))
    }

    @Test
    fun browserUiState_visibleItemsFiltersByQueryAndType() {
        val folder = CloudItem(
            id = "f1",
            parentId = "0",
            name = "Dune.Part.Two.2024.2160p",
            isDirectory = true,
            sizeBytes = 0L,
            pickCode = "",
            sha1 = "",
            thumbUrl = ""
        )
        val video4k = CloudItem(
            id = "v1",
            parentId = "0",
            name = "Blade.Runner.2049.2160p.REMUX.mkv",
            isDirectory = false,
            sizeBytes = 64_000_000_000L,
            pickCode = "p1",
            sha1 = "s1",
            thumbUrl = "",
            isVideo = true
        )
        val video1080 = CloudItem(
            id = "v2",
            parentId = "0",
            name = "Interstellar.1080p.BluRay.mkv",
            isDirectory = false,
            sizeBytes = 14_000_000_000L,
            pickCode = "p2",
            sha1 = "s2",
            thumbUrl = "",
            isVideo = true
        )

        val base = BrowserUiState(displayItems = listOf(folder, video4k, video1080))
        assertEquals(3, base.visibleItems.size)
        assertEquals(listOf(video4k, video1080), base.copy(itemFilter = BrowserItemFilter.VIDEOS).visibleItems)
        assertEquals(listOf(folder), base.copy(itemFilter = BrowserItemFilter.FOLDERS).visibleItems)
        assertEquals(listOf(folder, video4k), base.copy(searchQuery = "2160p").visibleItems)
        assertEquals(
            listOf(video4k),
            base.copy(itemFilter = BrowserItemFilter.VIDEOS, searchQuery = "2160p").visibleItems
        )
        // Remote search trusts server matches while still applying itemFilter
        assertEquals(
            listOf(folder, video4k, video1080),
            base.copy(searchQuery = "tokenized-query", isRemoteSearchActive = true).visibleItems
        )
        assertEquals(
            listOf(video4k, video1080),
            base.copy(
                itemFilter = BrowserItemFilter.VIDEOS,
                searchQuery = "tokenized-query",
                isRemoteSearchActive = true
            ).visibleItems
        )
    }
}
