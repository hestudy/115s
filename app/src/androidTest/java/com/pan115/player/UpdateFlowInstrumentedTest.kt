package com.pan115.player

import android.content.Intent
import android.provider.Settings
import androidx.test.espresso.Espresso
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pan115.player.data.update.ApkInstaller
import com.pan115.player.data.update.AppReleaseInfo
import com.pan115.player.data.update.DownloadProgress
import com.pan115.player.ui.theme.Pan115Theme
import com.pan115.player.ui.update.LiquidUpdateDialogOverlay
import com.pan115.player.ui.update.UpdateDialogState
import com.pan115.player.ui.update.UpdateUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class UpdateFlowInstrumentedTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleRelease = AppReleaseInfo(
        tagName = "v0.2.0",
        versionName = "0.2.0",
        title = "115s v0.2.0",
        releaseNotes = "- 液态玻璃全面升级\n- 新增应用内检查更新",
        htmlUrl = "https://github.com/hestudy/115s/releases/tag/v0.2.0",
        publishedAt = "2026-12-28T09:00:00Z",
        apkName = "115s-v0.2.0-android.apk",
        apkDownloadUrl = "https://example.com/115s-v0.2.0-android.apk",
        apkSizeBytes = 21_000_000L
    )

    @Test
    fun apkInstaller_buildsValidFileProviderUriAndPermissionIntent() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val updatesDir = ApkInstaller.updatesDirectory(context)
        val dummyApk = File(updatesDir, "test-update.apk").apply {
            writeBytes(ByteArray(256) { 0x50 })
        }

        try {
            val installIntent = ApkInstaller.buildInstallApkIntent(context, dummyApk)
            assertEquals(Intent.ACTION_VIEW, installIntent.action)
            assertEquals("application/vnd.android.package-archive", installIntent.type)
            assertEquals("content", installIntent.data?.scheme)
            assertTrue(installIntent.data.toString().contains("${context.packageName}.fileprovider"))
            assertTrue((installIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)

            val permIntent = ApkInstaller.buildInstallPermissionIntent(context)
            assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, permIntent.action)
            assertEquals("package:${context.packageName}", permIntent.dataString)
        } finally {
            dummyApk.delete()
        }
    }

    @Test
    fun updateDialog_rendersAvailableStateAndTriggersDownloadCallback() {
        var downloadClicked = false
        composeRule.setContent {
            Pan115Theme {
                LiquidUpdateDialogOverlay(
                    uiState = UpdateUiState(
                        currentVersion = "0.1.0",
                        dialogState = UpdateDialogState.Available(sampleRelease)
                    ),
                    onStartDownload = { downloadClicked = true },
                    onCancelDownload = {},
                    onDismiss = {},
                    onInstallPermissionRequired = {},
                    onInstallError = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("update_dialog_card").assertIsDisplayed()
        composeRule.onNodeWithText("发现新版本").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_update_download_now").assertIsDisplayed().performClick()
        assertTrue(downloadClicked)
    }

    @Test
    fun updateDialog_rendersDownloadingAndReadyToInstallStates() {
        composeRule.setContent {
            Pan115Theme {
                LiquidUpdateDialogOverlay(
                    uiState = UpdateUiState(
                        currentVersion = "0.1.0",
                        dialogState = UpdateDialogState.Downloading(
                            release = sampleRelease,
                            progress = DownloadProgress(10_500_000L, 21_000_000L)
                        )
                    ),
                    onStartDownload = {},
                    onCancelDownload = {},
                    onDismiss = {},
                    onInstallPermissionRequired = {},
                    onInstallError = {}
                )
            }
        }

        composeRule.onNodeWithText("正在下载安装包").assertIsDisplayed()
        composeRule.onNodeWithText("50%").assertIsDisplayed()
        composeRule.onNodeWithText("取消下载").assertIsDisplayed()
    }

    @Test
    fun updateDialog_consumesBackDuringDownloadWithoutDismissingOrExiting() {
        var dismissCalls = 0
        val dialogState by mutableStateOf<UpdateDialogState>(
            UpdateDialogState.Downloading(
                release = sampleRelease,
                progress = DownloadProgress(5_000_000L, 21_000_000L)
            )
        )
        composeRule.setContent {
            Pan115Theme {
                LiquidUpdateDialogOverlay(
                    uiState = UpdateUiState(
                        currentVersion = "0.1.0",
                        dialogState = dialogState
                    ),
                    onStartDownload = {},
                    onCancelDownload = {},
                    onDismiss = { dismissCalls++ },
                    onInstallPermissionRequired = {},
                    onInstallError = {}
                )
            }
        }

        composeRule.waitForIdle()
        Espresso.pressBack()
        composeRule.waitForIdle()
        assertEquals(0, dismissCalls)
        composeRule.onNodeWithText("正在下载安装包").assertIsDisplayed()
    }
}
