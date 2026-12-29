package com.pan115.player

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pan115.player.data.local.PlaybackHistoryEntity
import com.pan115.player.data.model.CloudItem
import com.pan115.player.data.model.FileSortOrder
import com.pan115.player.data.model.Pan115Credential
import com.pan115.player.data.model.UserSettings
import com.pan115.player.data.model.VideoStreamSource
import com.pan115.player.data.update.AppReleaseInfo
import com.pan115.player.ui.browser.BreadcrumbEntry
import com.pan115.player.ui.browser.BrowserItemFilter
import com.pan115.player.ui.browser.BrowserScreenContent
import com.pan115.player.ui.browser.BrowserUiState
import com.pan115.player.ui.player.GestureHudFeedback
import com.pan115.player.ui.player.PlayerAspectMode
import com.pan115.player.ui.player.PlayerHudOverlay
import com.pan115.player.ui.player.PreviewMode
import com.pan115.player.ui.theme.Pan115Theme
import com.pan115.player.ui.update.LiquidUpdateDialogOverlay
import com.pan115.player.ui.update.UpdateDialogState
import com.pan115.player.ui.update.UpdateUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class UiUsabilityInstrumentedTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun saveDeviceScreenshot(name: String, captureDialog: Boolean = false) {
        composeRule.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val node = if (captureDialog) composeRule.onNode(isDialog()) else composeRule.onRoot()
        val bmp = node.captureToImage().asAndroidBitmap()
        val dir = File(instrumentation.targetContext.getExternalFilesDir(null), "craft_shots").apply { mkdirs() }
        val outFile = File(dir, "$name.png")
        FileOutputStream(outFile).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
    }

    private fun createPosterFile(fileName: String, topColor: Int, bottomColor: Int, accentColor: Int): String {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "test_posters").apply { mkdirs() }
        val file = File(dir, fileName)
        val bmp = Bitmap.createBitmap(480, 270, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgPaint = Paint().apply {
            shader = LinearGradient(0f, 0f, 480f, 270f, topColor, bottomColor, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, 480f, 270f, bgPaint)
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            alpha = 110
        }
        canvas.drawCircle(350f, 90f, 120f, glowPaint)
        val ridgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.argb(120, 5, 10, 20)
        }
        canvas.drawRect(0f, 185f, 480f, 270f, ridgePaint)
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bmp.recycle()
        return file.absolutePath
    }

    @Test
    fun browserProbe_searchFilterViewModesAndSettingsLogoutConfirm() {
        val poster1 = createPosterFile("p1.jpg", 0xFF1A365D.toInt(), 0xFF0A1220.toInt(), 0xFF38BDF8.toInt())
        val poster2 = createPosterFile("p2.jpg", 0xFF451A03.toInt(), 0xFF120B08.toInt(), 0xFFF59E0B.toInt())
        val poster3 = createPosterFile("p3.jpg", 0xFF1E1B4B.toInt(), 0xFF090B1A.toInt(), 0xFF818CF8.toInt())
        val poster4 = createPosterFile("p4.jpg", 0xFF064E3B.toInt(), 0xFF061514.toInt(), 0xFF34D399.toInt())

        val items = listOf(
            CloudItem(
                id = "dir_dune",
                parentId = "0",
                name = "Dune.Part.Two.2024.2160p.UHD.BluRay.REMUX.DV",
                isDirectory = true,
                sizeBytes = 0L,
                pickCode = "",
                sha1 = "",
                thumbUrl = ""
            ),
            CloudItem(
                id = "dir_series",
                parentId = "0",
                name = "4K 蓝光原盘收藏夹",
                isDirectory = true,
                sizeBytes = 0L,
                pickCode = "",
                sha1 = "",
                thumbUrl = ""
            ),
            CloudItem(
                id = "vid_br2049",
                parentId = "0",
                name = "Blade.Runner.2049.2017.2160p.UHD.BluRay.REMUX.HDR.TrueHD.7.1.Atmos-FraMeSToR.mkv",
                isDirectory = false,
                sizeBytes = 68_400_000_000L,
                pickCode = "pc_br",
                sha1 = "sha_br",
                thumbUrl = "",
                localCoverPath = poster2,
                durationSeconds = 9820L,
                videoDefinition = 5,
                isVideo = true,
                lastPlayedPositionMs = 2_540_000L,
                lastPlayedDurationMs = 9_820_000L
            ),
            CloudItem(
                id = "vid_inter",
                parentId = "0",
                name = "Interstellar.2014.IMAX.2160p.BluRay.DTS-HD.MA.5.1.mkv",
                isDirectory = false,
                sizeBytes = 54_200_000_000L,
                pickCode = "pc_int",
                sha1 = "sha_int",
                thumbUrl = "",
                localCoverPath = poster3,
                durationSeconds = 10140L,
                videoDefinition = 4,
                isVideo = true
            ),
            CloudItem(
                id = "vid_oppen",
                parentId = "0",
                name = "Oppenheimer.2023.1080p.BluRay.x265.10bit.mkv",
                isDirectory = false,
                sizeBytes = 16_800_000_000L,
                pickCode = "pc_opp",
                sha1 = "sha_opp",
                thumbUrl = "",
                localCoverPath = poster4,
                durationSeconds = 10805L,
                videoDefinition = 3,
                isVideo = true,
                lastPlayedPositionMs = 10_600_000L,
                lastPlayedDurationMs = 10_805_000L
            )
        )
        val duneMain = CloudItem(
            id = "vid_dune_inner",
            parentId = "dir_dune",
            name = "Dune.Part.Two.2024.2160p.mkv",
            isDirectory = false,
            sizeBytes = 76_900_000_000L,
            pickCode = "pc_dune",
            sha1 = "sha_dune",
            thumbUrl = "",
            localCoverPath = poster1,
            durationSeconds = 9960L,
            videoDefinition = 5,
            isVideo = true
        )
        val history = listOf(
            PlaybackHistoryEntity(
                pickCode = "pc_br",
                fileId = "vid_br2049",
                parentId = "0",
                title = "Blade.Runner.2049.2160p.UHD.REMUX.mkv",
                sizeBytes = 68_400_000_000L,
                sha1 = "sha_br",
                positionMs = 2_540_000L,
                durationMs = 9_820_000L,
                localCoverPath = poster2,
                lastPlayedAtMs = System.currentTimeMillis()
            ),
            PlaybackHistoryEntity(
                pickCode = "pc_dune",
                fileId = "vid_dune_inner",
                parentId = "dir_dune",
                title = "Dune.Part.Two.2024.2160p.UHD.BluRay.mkv",
                sizeBytes = 76_900_000_000L,
                sha1 = "sha_dune",
                positionMs = 4_120_000L,
                durationMs = 9_960_000L,
                localCoverPath = poster1,
                lastPlayedAtMs = System.currentTimeMillis() - 60_000L
            )
        )

        var state by mutableStateOf(
            BrowserUiState(
                breadcrumbs = listOf(BreadcrumbEntry("0", "全部文件")),
                rawItems = items,
                displayItems = items,
                folderCoverMap = mapOf("dir_dune" to duneMain),
                totalCount = 128,
                coverCacheCount = 18,
                coverCacheBytes = 4_250_000L,
                settings = UserSettings(gridColumns = 2, minVideoSizeMb = 50)
            )
        )
        var logoutTriggered = false

        val sampleUpdate = UpdateUiState(
            currentVersion = "0.1.0",
            statusSummary = "发现新版本 v0.2.0",
            latestRelease = AppReleaseInfo(
                tagName = "v0.2.0",
                versionName = "0.2.0",
                title = "115s v0.2.0",
                releaseNotes = "**Full Changelog**: https://github.com/hestudy/115s/compare/v0.1.0...v0.2.0",
                htmlUrl = "https://github.com/hestudy/115s/releases/tag/v0.2.0",
                publishedAt = "2026-12-28T09:00:00Z",
                apkName = "115s-v0.2.0.apk",
                apkDownloadUrl = "https://example.com/115s.apk",
                apkSizeBytes = 21_300_000L
            )
        )

        composeRule.setContent {
            Pan115Theme {
                BrowserScreenContent(
                    state = state,
                    credential = Pan115Credential(uid = "10086", userName = "CinemaVIP", isVip = true, loginApp = "alipaymini"),
                    recentHistory = history,
                    updateState = sampleUpdate,
                    onNavigateUp = {},
                    onNavigateBreadcrumb = {},
                    onOpenFolder = {},
                    onPlayVideo = {},
                    onPlayHistory = {},
                    onRemoveHistory = {},
                    onRefresh = {},
                    onLoadMore = {},
                    onSearchQueryChange = { q -> state = state.copy(searchQuery = q) },
                    onItemFilterChange = { f -> state = state.copy(itemFilter = f) },
                    onPrefetchCovers = {},
                    onCycleViewMode = {
                        val next = when (state.settings.gridColumns) {
                            2 -> 3
                            3 -> 1
                            else -> 2
                        }
                        state = state.copy(settings = state.settings.copy(gridColumns = next))
                    },
                    onSetViewMode = { cols -> state = state.copy(settings = state.settings.copy(gridColumns = cols)) },
                    onToggleFilterNonVideo = { state = state.copy(settings = state.settings.copy(filterNonVideoFiles = it)) },
                    onSelectMinSizeMb = { state = state.copy(settings = state.settings.copy(minVideoSizeMb = it)) },
                    onToggleAutoExtractCovers = { state = state.copy(settings = state.settings.copy(autoExtractCovers = it)) },
                    onTogglePreferOriginal = { state = state.copy(settings = state.settings.copy(preferOriginalQuality = it)) },
                    onSelectLongPressSpeed = { state = state.copy(settings = state.settings.copy(longPressBoostSpeed = it)) },
                    onSelectSort = { order, asc -> state = state.copy(settings = state.settings.copy(sortOrder = order, sortAscending = asc)) },
                    onToggleSortDirection = { state = state.copy(settings = state.settings.copy(sortAscending = !state.settings.sortAscending)) },
                    onCheckForUpdate = {},
                    onClearCoverCache = {},
                    onRefreshCacheStats = {},
                    onConsumeToast = {},
                    onDismissRiskControl = {},
                    onRetryRiskControl = {},
                    onLogout = { logoutTriggered = true }
                )
            }
        }

        // 1. Capture 2-column grid view
        saveDeviceScreenshot("02_browser_grid2")

        // 2. Toggle sort direction & switch to 1-column Detail List + Search "2160p"
        composeRule.onNodeWithTag("btn_quick_sort_dir").performClick()
        assertTrue(state.settings.sortAscending)

        composeRule.onNodeWithTag("btn_toggle_view_mode").performClick() // 2 -> 3
        composeRule.onNodeWithTag("btn_toggle_view_mode").performClick() // 3 -> 1
        assertEquals(1, state.settings.gridColumns)

        composeRule.onNodeWithTag("btn_browser_search").performClick()
        composeRule.onNodeWithTag("browser_search_input").performTextInput("2160p")
        composeRule.onNodeWithTag("filter_chip_videos").performClick()
        saveDeviceScreenshot("03_browser_list1_search")

        // 3. Open Settings Sheet & verify 2-step Logout Confirmation
        composeRule.onNodeWithTag("btn_browser_settings").performClick()
        composeRule.waitForIdle()
        saveDeviceScreenshot("04_browser_settings", captureDialog = true)

        composeRule.onNodeWithTag("btn_settings_logout").performScrollTo().performClick()
        assertFalse("First logout tap must require confirmation", logoutTriggered)
        composeRule.onNodeWithText("再次点击确认退出").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_settings_logout").performClick()
        assertTrue("Second logout tap should trigger logout", logoutTriggered)
    }

    @Test
    fun playerProbe_hudResumeLockGesturesAndModals() {
        val previewFrame = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888).apply {
            val c = Canvas(this)
            val p = Paint().apply {
                shader = LinearGradient(0f, 0f, 320f, 180f, 0xFF0EA5E9.toInt(), 0xFF1E1B4B.toInt(), Shader.TileMode.CLAMP)
            }
            c.drawRect(0f, 0f, 320f, 180f, p)
        }

        var showControls by mutableStateOf(true)
        var isLocked by mutableStateOf(false)
        var showLockOrb by mutableStateOf(false)
        var isScrubbing by mutableStateOf(false)
        var isBoosting by mutableStateOf(false)
        var feedback by mutableStateOf<GestureHudFeedback?>(null)
        var resumePromptMs by mutableStateOf<Long?>(2_540_000L)
        var showSpeedMenu by mutableStateOf(false)
        var showQualityMenu by mutableStateOf(false)

        val streams = listOf(
            VideoStreamSource("orig", "原画 4K HDR", 2160, 0L, "https://example.com/orig", false, true),
            VideoStreamSource("1080p", "超清 1080P", 1080, 0L, "https://example.com/1080.m3u8", true, false),
            VideoStreamSource("720p", "高清 720P", 720, 0L, "https://example.com/720.m3u8", true, false)
        )

        composeRule.setContent {
            Pan115Theme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF0A1424), Color(0xFF142844), Color(0xFF050811))
                            )
                        )
                ) {
                    PlayerHudOverlay(
                        title = "Blade.Runner.2049.2160p.UHD.BluRay.REMUX.TrueHD.7.1.mkv",
                        mediaSubtitle = "原画 4K HDR · 63.70 GB",
                        activeStreamLabel = "原画 4K",
                        isOriginalStream = true,
                        streams = streams,
                        activeStreamId = "orig",
                        previewMode = PreviewMode.KEYFRAME_RANGE,
                        isPreviewReady = true,
                        fallbackPreviewBitmap = previewFrame,
                        showControls = showControls,
                        isScreenLocked = isLocked,
                        showLockOrb = showLockOrb,
                        isPlaying = true,
                        isBuffering = false,
                        isLoadingStream = false,
                        displayError = null,
                        currentPosMs = 2_540_000L,
                        durationMs = 9_820_000L,
                        bufferedPosMs = 4_200_000L,
                        aspectMode = PlayerAspectMode.FIT,
                        playbackSpeed = 1.0f,
                        longPressBoostSpeed = 3.0f,
                        isLongPressBoosting = isBoosting,
                        activeBoostSpeed = 3.0f,
                        isLandscape = false,
                        isScrubbing = isScrubbing,
                        scrubTargetMs = 3_125_000L,
                        scrubOriginMs = 2_540_000L,
                        gestureFeedback = feedback,
                        coverToastMessage = null,
                        resumePromptMs = resumePromptMs,
                        showSpeedMenu = showSpeedMenu,
                        showQualityMenu = showQualityMenu,
                        onBack = {},
                        onToggleLock = {
                            isLocked = !isLocked
                            showLockOrb = isLocked
                        },
                        onCaptureCover = {},
                        onCycleAspectMode = {},
                        onToggleOrientation = {},
                        onTogglePlayPause = {},
                        onSeekByMs = {},
                        onScrubChange = {},
                        onScrubFinished = {},
                        onRestartFromBeginning = { resumePromptMs = null },
                        onOpenSpeedMenu = { showSpeedMenu = true },
                        onDismissSpeedMenu = { showSpeedMenu = false },
                        onSelectPlaybackSpeed = {},
                        onSelectLongPressBoostSpeed = {},
                        onOpenQualityMenu = { showQualityMenu = true },
                        onDismissQualityMenu = { showQualityMenu = false },
                        onSelectStream = {},
                        onRetryLoad = {},
                        onAttachPreviewTexture = {},
                        onDetachPreviewTexture = {}
                    )
                }
            }
        }

        // 1. Capture Normal HUD + Resume Banner
        composeRule.onNodeWithTag("resume_prompt_banner").assertIsDisplayed()
        saveDeviceScreenshot("05_player_hud_resume")

        // 2. Capture Optical Brightness Gauge + Long-Press Boost Pill
        resumePromptMs = null
        showControls = false
        isBoosting = true
        feedback = GestureHudFeedback.Brightness(0.72f)
        saveDeviceScreenshot("06_player_gestures_meter")

        // 2b. Capture Real-Time Frame Preview Lens during scrub
        isBoosting = false
        feedback = null
        isScrubbing = true
        composeRule.waitForIdle()
        saveDeviceScreenshot("06b_player_scrub_preview")

        // 3. Capture Speed & Gesture Guide Modal
        isScrubbing = false
        showControls = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_speed_selector").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("speed_picker_overlay").assertIsDisplayed()
        saveDeviceScreenshot("07_player_speed_guide")

        // 3b. Capture Quality Picker Modal
        showSpeedMenu = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_quality_selector").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quality_picker_overlay").assertIsDisplayed()
        saveDeviceScreenshot("07b_player_quality")

        // 4. Close quality menu, test Lock Screen mode
        showQualityMenu = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_lock_screen").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_unlock_screen").assertIsDisplayed()
        saveDeviceScreenshot("08_player_locked")
        previewFrame.recycle()
    }

    @Test
    fun updateDialogProbe_cleanedReleaseNotes() {
        val release = AppReleaseInfo(
            tagName = "v0.2.0",
            versionName = "0.2.0",
            title = "115s v0.2.0",
            releaseNotes = "## What's Changed\n- **液态玻璃** 触控与视觉全面升级\n- 新增文件库实时搜索与详情列表\n**Full Changelog**: https://github.com/hestudy/115s/compare/v0.1.0...v0.2.0",
            htmlUrl = "https://github.com/hestudy/115s/releases/tag/v0.2.0",
            publishedAt = "2026-12-28T09:00:00Z",
            apkName = "115s-v0.2.0-android.apk",
            apkDownloadUrl = "https://example.com/115s.apk",
            apkSizeBytes = 21_300_000L
        )
        composeRule.setContent {
            Pan115Theme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF050811))
                ) {
                    LiquidUpdateDialogOverlay(
                        uiState = UpdateUiState(
                            currentVersion = "0.1.0",
                            dialogState = UpdateDialogState.Available(release)
                        ),
                        onStartDownload = {},
                        onCancelDownload = {},
                        onDismiss = {},
                        onInstallPermissionRequired = {},
                        onInstallError = {}
                    )
                }
            }
        }
        composeRule.onNodeWithTag("update_dialog_card").assertIsDisplayed()
        saveDeviceScreenshot("09_update_dialog")
    }

    @Test
    fun browserAcceptance_recursiveVideoSearchScrollPagingAndAutoCoverSetting() {
        val poster = createPosterFile("accept_p1.jpg", 0xFF0F2942.toInt(), 0xFF050A14.toInt(), 0xFF38BDF8.toInt())
        val manyVideos = (1..14).map { idx ->
            CloudItem(
                id = "vid_$idx",
                parentId = "sub_$idx",
                name = "Nested.Movie.$idx.2160p.REMUX.mkv",
                isDirectory = false,
                sizeBytes = 18_000_000_000L,
                pickCode = "pc_$idx",
                sha1 = "sha_$idx",
                thumbUrl = "https://fake-cloud-thumb.invalid/$idx.jpg",
                localCoverPath = if (idx <= 3) poster else null,
                durationSeconds = 6400L,
                videoDefinition = 5,
                isVideo = true
            )
        }

        var loadMoreCalls = 0
        var submitSearchCalls = 0
        val reportedVisibleBatches = mutableListOf<List<String>>()
        var state by mutableStateOf(
            BrowserUiState(
                breadcrumbs = listOf(BreadcrumbEntry("0", "全部文件")),
                rawItems = manyVideos,
                displayItems = manyVideos,
                itemFilter = BrowserItemFilter.VIDEOS,
                isRecursiveVideoActive = true,
                isAutoExtractingCover = true,
                hasMore = true,
                totalCount = 40,
                settings = UserSettings(gridColumns = 2, autoExtractCovers = true)
            )
        )

        composeRule.setContent {
            Pan115Theme {
                BrowserScreenContent(
                    state = state,
                    credential = Pan115Credential(uid = "10086", userName = "CinemaVIP", isVip = true),
                    recentHistory = emptyList(),
                    onNavigateUp = {},
                    onNavigateBreadcrumb = {},
                    onOpenFolder = {},
                    onPlayVideo = {},
                    onPlayHistory = {},
                    onRemoveHistory = {},
                    onRefresh = {},
                    onLoadMore = {
                        loadMoreCalls++
                        state = state.copy(hasMore = false)
                    },
                    onSearchQueryChange = { q ->
                        state = state.copy(searchQuery = q, isRemoteSearchActive = q.isNotBlank())
                    },
                    onSubmitSearch = { submitSearchCalls++ },
                    onItemFilterChange = { f ->
                        state = state.copy(itemFilter = f, isRecursiveVideoActive = f == BrowserItemFilter.VIDEOS)
                    },
                    onVisibleItemIdsChanged = { ids ->
                        if (ids.isNotEmpty()) reportedVisibleBatches += ids
                    },
                    onPrefetchCovers = {},
                    onCycleViewMode = {},
                    onSetViewMode = {},
                    onToggleFilterNonVideo = {},
                    onSelectMinSizeMb = {},
                    onToggleAutoExtractCovers = { enabled ->
                        state = state.copy(settings = state.settings.copy(autoExtractCovers = enabled))
                    },
                    onTogglePreferOriginal = {},
                    onSelectLongPressSpeed = {},
                    onSelectSort = { _, _ -> },
                    onToggleSortDirection = {},
                    onCheckForUpdate = {},
                    onClearCoverCache = {},
                    onRefreshCacheStats = {},
                    onConsumeToast = {},
                    onDismissRiskControl = {},
                    onRetryRiskControl = {},
                    onLogout = {}
                )
            }
        }

        composeRule.waitForIdle()
        // 1. Subtitle reflects recursive video count + active cover extraction indicator
        composeRule.onNodeWithText("全部视频 14 / 共 40 个 · 提取封面中").assertIsDisplayed()
        assertTrue("Viewport visible item IDs must be reported for auto cover extraction", reportedVisibleBatches.isNotEmpty())
        saveDeviceScreenshot("10_accept_recursive_videos")

        // 2. Scrolling near bottom triggers infinite scroll loadMore automatically
        composeRule.onNodeWithTag("browser_grid").performScrollToIndex(12)
        composeRule.waitForIdle()
        assertTrue("Scrolling near bottom must auto-trigger onLoadMore", loadMoreCalls >= 1)

        // 3. Search bar shows recursive video placeholder and IME Search triggers immediate submit
        composeRule.onNodeWithTag("btn_browser_search").performClick()
        composeRule.onNodeWithText("搜索当前目录及子目录视频...").assertIsDisplayed()
        composeRule.onNodeWithTag("browser_search_input").performTextInput("REMUX")
        composeRule.onNodeWithTag("browser_search_input").performImeAction()
        composeRule.waitForIdle()
        assertEquals(1, submitSearchCalls)
        saveDeviceScreenshot("11_accept_remote_search")

        // 4. Settings sheet displays the new viewport auto-cover toggle (replacing folder poster toggle)
        composeRule.onNodeWithTag("btn_browser_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("自动提取可视区视频封面").assertIsDisplayed()
        saveDeviceScreenshot("12_accept_settings_autocover", captureDialog = true)
    }
}
