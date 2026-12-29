package com.pan115.player

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pan115.player.data.local.CachedFolderMetaEntity
import com.pan115.player.data.local.CoverCacheManager
import com.pan115.player.data.local.Pan115Database
import com.pan115.player.data.local.PlaybackHistoryEntity
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppLaunchInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun appLaunchesToLoginAndRendersQrAndWebTabs() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_qr_login").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_web_login").assertIsDisplayed()
        composeRule.onNodeWithTag("qr_code_box").assertIsDisplayed()
        composeRule.onNodeWithTag("qr_status_text").assertIsDisplayed()

        // Switch to WebView login tab and back
        composeRule.onNodeWithTag("tab_web_login").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_qr_login").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("qr_code_box").assertIsDisplayed()
    }

    @Test
    fun coverCacheAndRoomPlaybackHistoryPersistOnDevice() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val cache = CoverCacheManager(context, OkHttpClient())
        val bitmap = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.DKGRAY)
        }
        val saved = cache.saveBitmapCover("test_sha1_key", bitmap)
        bitmap.recycle()
        assertNotNull(saved)
        assertNotNull(cache.getCachedCoverFile("test_sha1_key"))

        val db = Pan115Database.create(context)
        val entry = PlaybackHistoryEntity(
            pickCode = "test_pickcode_01",
            fileId = "fid_01",
            parentId = "0",
            title = "Sample.BT.4K.mkv",
            sizeBytes = 10_000_000_000L,
            sha1 = "test_sha1_key",
            positionMs = 123_456L,
            durationMs = 7_200_000L,
            localCoverPath = saved!!.absolutePath,
            lastPlayedAtMs = System.currentTimeMillis()
        )
        db.playbackHistoryDao().upsert(entry)
        val loaded = db.playbackHistoryDao().getByPickCode("test_pickcode_01")
        assertNotNull(loaded)
        assertEquals(123_456L, loaded!!.positionMs)
        db.playbackHistoryDao().delete("test_pickcode_01")
        cache.clearCache()
    }

    @Test
    fun previewFramesCacheAndRoomV2FolderMetaPersistAndClearCleanly() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val cache = CoverCacheManager(context, OkHttpClient())
        val key = "test_preview_sha1"

        val colors = listOf(Color.RED, Color.GREEN, Color.BLUE)
        colors.forEachIndexed { idx, c ->
            val bmp = Bitmap.createBitmap(360, 202, Bitmap.Config.ARGB_8888).apply { eraseColor(c) }
            val saved = cache.savePreviewFrame(key, idx, bmp)
            bmp.recycle()
            assertNotNull(saved)
        }

        val cachedFrames = cache.getCachedPreviewFrames(key)
        assertEquals(3, cachedFrames.size)
        assertTrue(cachedFrames.map { it.name }.let { it == it.sorted() })
        assertTrue(cache.getCacheStats().second > 0L)

        cache.clearCache()
        assertTrue(cache.getCachedPreviewFrames(key).isEmpty())

        // Verify Room v2 FolderMetaDao & PlaybackHistoryDao.clearAll()
        val db = Pan115Database.create(context)
        db.folderMetaDao().upsert(
            CachedFolderMetaEntity(
                cid = "test_cid_meta",
                totalCount = 320,
                fetchedOffset = 100,
                hasMore = true,
                sortOrder = "file_name",
                sortAscending = true,
                updatedAtMs = System.currentTimeMillis()
            )
        )
        val meta = db.folderMetaDao().getByCid("test_cid_meta")
        assertNotNull(meta)
        assertEquals(320, meta!!.totalCount)
        assertTrue(meta.hasMore)
        db.folderMetaDao().deleteByCid("test_cid_meta")
        assertNull(db.folderMetaDao().getByCid("test_cid_meta"))

        db.playbackHistoryDao().upsert(
            PlaybackHistoryEntity(
                pickCode = "test_clear_all_pc",
                fileId = "f_clear",
                parentId = "0",
                title = "ClearAll.mkv",
                sizeBytes = 1000L,
                sha1 = "sha_clear",
                positionMs = 5000L,
                durationMs = 60000L,
                lastPlayedAtMs = System.currentTimeMillis()
            )
        )
        db.playbackHistoryDao().clearAll()
        assertNull(db.playbackHistoryDao().getByPickCode("test_clear_all_pc"))
    }
}
