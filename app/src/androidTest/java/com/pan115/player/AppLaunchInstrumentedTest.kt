package com.pan115.player

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pan115.player.data.local.CoverCacheManager
import com.pan115.player.data.local.Pan115Database
import com.pan115.player.data.local.PlaybackHistoryEntity
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
}
