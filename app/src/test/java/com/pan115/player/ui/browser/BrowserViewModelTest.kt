package com.pan115.player.ui.browser

import com.pan115.player.data.local.PlaybackHistoryEntity
import com.pan115.player.data.model.CloudItem
import com.pan115.player.data.model.FilePageResult
import com.pan115.player.data.model.FileSortOrder
import com.pan115.player.data.model.Pan115Credential
import com.pan115.player.data.model.Pan115Exception
import com.pan115.player.data.model.UserSettings
import com.pan115.player.data.repository.BrowserDataSource
import com.pan115.player.data.repository.CachedFolderSnapshot
import com.pan115.player.data.model.VideoStreamSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class BrowserViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun makeDir(id: String, name: String, parentId: String = "0") = CloudItem(
        id = id,
        parentId = parentId,
        name = name,
        isDirectory = true,
        sizeBytes = 0L,
        pickCode = "",
        sha1 = "",
        thumbUrl = ""
    )

    private fun makeVideo(
        id: String,
        name: String,
        parentId: String = "0",
        sizeMb: Long = 2_000L,
        localCoverPath: String? = null,
        updatedAt: Long = 1000L
    ) = CloudItem(
        id = id,
        parentId = parentId,
        name = name,
        isDirectory = false,
        sizeBytes = sizeMb * 1024L * 1024L,
        pickCode = "pc_$id",
        sha1 = "sha_$id",
        thumbUrl = "https://fake-cloud-thumb.115.com/$id.jpg",
        localCoverPath = localCoverPath,
        isVideo = true,
        updatedAtSeconds = updatedAt
    )

    private class FakeBrowserDataSource(
        initialSettings: UserSettings = UserSettings()
    ) : BrowserDataSource {

        override val cachedCredential: StateFlow<Pan115Credential> =
            MutableStateFlow(Pan115Credential(uid = "1001", cid = "c", seid = "s"))
        val settingsState = MutableStateFlow(initialSettings)
        override val settingsFlow: Flow<UserSettings> = settingsState
        override val recentHistoryFlow: Flow<List<PlaybackHistoryEntity>> = MutableStateFlow(emptyList())

        val folderCache = mutableMapOf<String, List<CloudItem>>()
        val folderSnapshots = mutableMapOf<String, CachedFolderSnapshot>()
        val localCovers = mutableMapOf<String, String>()
        val cachedPreviewFrames = mutableMapOf<String, List<String>>()
        var previewStreamHandler: suspend (String) -> VideoStreamSource? = { null }
        var originalPreviewStreamHandler: suspend (String) -> VideoStreamSource? = { null }
        var extractPreviewFramesHandler: suspend (CloudItem, VideoStreamSource, (List<String>) -> Unit) -> List<String> = { _, _, _ -> emptyList() }
        val previewStreamCalls = mutableListOf<String>()

        var folderFetchHandler: suspend (cid: String, offset: Int, limit: Int) -> FilePageResult = { cid, offset, _ ->
            FilePageResult(cid = cid, items = folderCache[cid].orEmpty(), totalCount = folderCache[cid].orEmpty().size, offset = offset, hasMore = false)
        }
        var recursiveVideoHandler: suspend (cid: String, offset: Int, limit: Int) -> FilePageResult = { cid, offset, _ ->
            FilePageResult(cid = cid, items = emptyList(), totalCount = 0, offset = offset, hasMore = false)
        }
        var searchHandler: suspend (cid: String, query: String, offset: Int, limit: Int, videosOnly: Boolean) -> FilePageResult = { cid, _, offset, _, _ ->
            FilePageResult(cid = cid, items = emptyList(), totalCount = 0, offset = offset, hasMore = false)
        }
        var coverGenerator: suspend (CloudItem) -> String? = { item ->
            val path = "/local/covers/${item.coverCacheKey}.jpg"
            localCovers[item.coverCacheKey] = path
            path
        }

        val folderFetchCalls = mutableListOf<Pair<String, Int>>()
        val recursiveFetchCalls = mutableListOf<Pair<String, Int>>()
        val searchCalls = mutableListOf<Triple<String, String, Boolean>>()
        val searchOffsets = mutableListOf<Int>()
        val extractedCoverIds = mutableListOf<String>()

        private val activeCoverOps = AtomicInteger(0)
        var maxConcurrentCoverOps = 0

        private fun attachLocalCovers(items: List<CloudItem>): List<CloudItem> =
            items.map { item ->
                if (item.isDirectory) item
                else item.copy(localCoverPath = localCovers[item.coverCacheKey] ?: item.localCoverPath)
            }

        override suspend fun getCachedFolderItems(cid: String): List<CloudItem> =
            attachLocalCovers(folderCache[cid].orEmpty())

        override suspend fun getCachedFolderSnapshot(cid: String): CachedFolderSnapshot? {
            folderSnapshots[cid]?.let { snap ->
                return snap.copy(items = attachLocalCovers(snap.items))
            }
            return super.getCachedFolderSnapshot(cid)
        }

        override suspend fun fetchFolderPage(
            cid: String,
            offset: Int,
            limit: Int,
            order: FileSortOrder,
            asc: Boolean
        ): FilePageResult {
            folderFetchCalls += cid to offset
            val page = folderFetchHandler(cid, offset, limit)
            if (offset == 0) {
                folderCache[cid] = page.items
            } else {
                folderCache[cid] = (folderCache[cid].orEmpty() + page.items).distinctBy { it.id }
            }
            return page.copy(items = attachLocalCovers(page.items))
        }

        override suspend fun fetchRecursiveVideoPage(
            cid: String,
            offset: Int,
            limit: Int,
            order: FileSortOrder,
            asc: Boolean
        ): FilePageResult {
            recursiveFetchCalls += cid to offset
            val page = recursiveVideoHandler(cid, offset, limit)
            return page.copy(items = attachLocalCovers(page.items))
        }

        override suspend fun searchCloudItems(
            cid: String,
            query: String,
            offset: Int,
            limit: Int,
            order: FileSortOrder,
            asc: Boolean,
            videosOnly: Boolean
        ): FilePageResult {
            searchCalls += Triple(cid, query, videosOnly)
            searchOffsets += offset
            val page = searchHandler(cid, query, offset, limit, videosOnly)
            return page.copy(items = attachLocalCovers(page.items))
        }

        override suspend fun generateVideoCover(item: CloudItem): String? {
            localCovers[item.coverCacheKey]?.let { return it }
            val concurrent = activeCoverOps.incrementAndGet()
            if (concurrent > maxConcurrentCoverOps) {
                maxConcurrentCoverOps = concurrent
            }
            return try {
                extractedCoverIds += item.id
                coverGenerator(item)
            } finally {
                activeCoverOps.decrementAndGet()
            }
        }

        override fun getLocalCoverPath(cacheKey: String): String? = localCovers[cacheKey]

        override fun getCachedPreviewFrames(cacheKey: String): List<String> =
            cachedPreviewFrames[cacheKey].orEmpty()

        override suspend fun resolveCardPreviewStream(pickCode: String): VideoStreamSource? {
            previewStreamCalls += pickCode
            return previewStreamHandler(pickCode)
        }

        override suspend fun resolveOriginalPreviewStream(pickCode: String): VideoStreamSource? =
            originalPreviewStreamHandler(pickCode)

        override suspend fun extractCardPreviewFrames(
            item: CloudItem,
            stream: VideoStreamSource,
            onFrameReady: (List<String>) -> Unit
        ): List<String> = extractPreviewFramesHandler(item, stream, onFrameReady)

        override fun getCoverCacheStats(): Pair<Int, Long> = localCovers.size to (localCovers.size * 24_000L)

        override fun clearCoverCache() {
            localCovers.clear()
        }

        var clearHistoryCalls = 0

        override suspend fun deletePlaybackHistory(pickCode: String) = Unit

        override suspend fun clearPlaybackHistory() {
            clearHistoryCalls++
        }

        override suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
            settingsState.value = transform(settingsState.value)
        }

        override suspend fun logout() {
            folderCache.clear()
        }
    }

    @Test
    fun recursiveVideoFilter_fetchesNestedVideosWithoutPollutingFolderCacheAndRestoresFolderOnSwitchBack() = runTest {
        val repo = FakeBrowserDataSource(UserSettings(autoExtractCovers = false, minVideoSizeMb = 50))
        val rootDir = makeDir("sub_1", "Movie Folder")
        val rootVideo = makeVideo("v_root", "Root.Movie.mkv", parentId = "0", updatedAt = 300)
        repo.folderFetchHandler = { cid, offset, _ ->
            FilePageResult(cid = cid, items = listOf(rootDir, rootVideo), totalCount = 2, offset = offset, hasMore = false)
        }

        val page0Items = listOf(
            makeVideo("v_sub_1", "Nested.Movie.A.mkv", parentId = "sub_1", sizeMb = 4_000, updatedAt = 500),
            makeVideo("v_tiny", "Tiny.Clip.mp4", parentId = "sub_2", sizeMb = 10, updatedAt = 400)
        )
        val page1Items = listOf(
            makeVideo("v_sub_2", "Nested.Movie.B.mkv", parentId = "sub_2", sizeMb = 8_000, updatedAt = 200)
        )
        repo.recursiveVideoHandler = { cid, offset, _ ->
            when (offset) {
                0 -> FilePageResult(cid = cid, items = page0Items, totalCount = 3, offset = 0, hasMore = true)
                2 -> FilePageResult(cid = cid, items = page1Items, totalCount = 3, offset = 2, hasMore = false)
                else -> FilePageResult(cid = cid, items = emptyList(), totalCount = 3, offset = offset, hasMore = false)
            }
        }

        val vm = BrowserViewModel(
            repository = repo,
            searchDebounceMs = 300L,
            autoCoverSettleDelayMs = 0L,
            autoCoverCooldownMs = 0L,
            manualCoverCooldownMs = 0L,
            pageSize = 2
        )
        advanceUntilIdle()

        assertEquals(1, repo.folderFetchCalls.size)
        assertEquals(listOf("sub_1", "v_root"), vm.uiState.value.visibleItems.map { it.id })

        // Switch to recursive VIDEOS filter
        vm.updateItemFilter(BrowserItemFilter.VIDEOS)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isRecursiveVideoActive)
        assertEquals(listOf("0" to 0), repo.recursiveFetchCalls)
        // Tiny clip filtered out by minVideoSizeMb=50, real nested movie shown
        assertEquals(listOf("v_sub_1"), vm.uiState.value.visibleItems.map { it.id })
        assertTrue(vm.uiState.value.hasMore)
        // Room folder cache must remain completely untouched
        assertEquals(listOf("sub_1", "v_root"), repo.folderCache["0"]?.map { it.id })

        // Load next page: offset must advance by raw count (2), not filtered count (1)
        vm.loadMore()
        advanceUntilIdle()

        assertEquals(listOf("0" to 0, "0" to 2), repo.recursiveFetchCalls)
        assertEquals(listOf("v_sub_1", "v_sub_2"), vm.uiState.value.visibleItems.map { it.id })
        assertFalse(vm.uiState.value.hasMore)

        // Switch back to ALL: restores cached folder with zero extra folder remote calls
        vm.updateItemFilter(BrowserItemFilter.ALL)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isRecursiveVideoActive)
        assertEquals(1, repo.folderFetchCalls.size)
        assertEquals(listOf("sub_1", "v_root"), vm.uiState.value.visibleItems.map { it.id })
    }

    @Test
    fun recursiveVideoFilter_autoFillsWhenFirstPageIsFilteredEmptyByBtRules() = runTest {
        val repo = FakeBrowserDataSource(UserSettings(autoExtractCovers = false, minVideoSizeMb = 50))
        repo.folderCache["0"] = listOf(makeDir("d1", "BT"))

        repo.recursiveVideoHandler = { cid, offset, _ ->
            when (offset) {
                0 -> FilePageResult(
                    cid = cid,
                    items = listOf(
                        makeVideo("tiny1", "ad.mp4", parentId = "d1", sizeMb = 5),
                        makeVideo("sample1", "movie.sample.mkv", parentId = "d1", sizeMb = 80)
                    ),
                    totalCount = 3,
                    offset = 0,
                    hasMore = true
                )
                2 -> FilePageResult(
                    cid = cid,
                    items = listOf(makeVideo("real1", "Feature.Film.4K.mkv", parentId = "d1", sizeMb = 15_000)),
                    totalCount = 3,
                    offset = 2,
                    hasMore = false
                )
                else -> FilePageResult(cid = cid, items = emptyList(), totalCount = 3, offset = offset, hasMore = false)
            }
        }

        val vm = BrowserViewModel(
            repository = repo,
            autoCoverSettleDelayMs = 0L,
            autoCoverCooldownMs = 0L,
            pageSize = 2
        )
        advanceUntilIdle()

        vm.updateItemFilter(BrowserItemFilter.VIDEOS)
        advanceUntilIdle()

        assertEquals(listOf("0" to 0, "0" to 2), repo.recursiveFetchCalls)
        assertEquals(listOf("real1"), vm.uiState.value.visibleItems.map { it.id })
        assertFalse(vm.uiState.value.hasMore)
    }

    @Test
    fun serverSearch_debouncesSupportsPaginationFilterSwitchAndClearRestore() = runTest {
        val repo = FakeBrowserDataSource(UserSettings(autoExtractCovers = false))
        val rootDir = makeDir("d_root", "Library")
        repo.folderCache["0"] = listOf(rootDir)

        val searchPage0 = listOf(
            makeDir("d_dune", "Dune Collection"),
            makeVideo("v_dune1", "Dune.Part.One.mkv", parentId = "d_dune", updatedAt = 500)
        )
        val searchPage1 = listOf(
            makeVideo("v_dune2", "Dune.Part.Two.mkv", parentId = "d_dune", updatedAt = 400)
        )
        repo.searchHandler = { cid, query, offset, _, videosOnly ->
            if (videosOnly) {
                FilePageResult(
                    cid = cid,
                    items = listOf(makeVideo("v_dune_only", "$query.Video.mkv", parentId = "d_dune")),
                    totalCount = 1,
                    offset = offset,
                    hasMore = false
                )
            } else {
                when (offset) {
                    0 -> FilePageResult(cid = cid, items = searchPage0, totalCount = 3, offset = 0, hasMore = true)
                    2 -> FilePageResult(cid = cid, items = searchPage1, totalCount = 3, offset = 2, hasMore = false)
                    else -> FilePageResult(cid = cid, items = emptyList(), totalCount = 3, offset = offset, hasMore = false)
                }
            }
        }

        val vm = BrowserViewModel(
            repository = repo,
            searchDebounceMs = 400L,
            autoCoverSettleDelayMs = 0L,
            autoCoverCooldownMs = 0L,
            pageSize = 2
        )
        advanceUntilIdle()

        // Rapid typing should debounce so only the final query hits the server
        vm.updateSearchQuery("du")
        advanceTimeBy(150L)
        vm.updateSearchQuery("dune")
        advanceTimeBy(200L)
        assertTrue(repo.searchCalls.isEmpty())

        advanceTimeBy(250L)
        advanceUntilIdle()

        assertEquals(listOf(Triple("0", "dune", false)), repo.searchCalls)
        assertTrue(vm.uiState.value.isRemoteSearchActive)
        assertEquals(listOf("d_dune", "v_dune1"), vm.uiState.value.visibleItems.map { it.id })
        assertTrue(vm.uiState.value.hasMore)

        // Scroll pagination loads page 2 seamlessly
        vm.loadMore()
        advanceUntilIdle()

        assertEquals(listOf(0, 2), repo.searchOffsets)
        assertEquals(listOf("d_dune", "v_dune1", "v_dune2"), vm.uiState.value.visibleItems.map { it.id })
        assertFalse(vm.uiState.value.hasMore)

        // Switching to VIDEOS while searching re-queries with videosOnly=true
        vm.updateItemFilter(BrowserItemFilter.VIDEOS)
        advanceUntilIdle()

        assertEquals(Triple("0", "dune", true), repo.searchCalls.last())
        assertEquals(listOf("v_dune_only"), vm.uiState.value.visibleItems.map { it.id })

        // Clearing search exits search mode and switches to active non-search mode (recursive videos)
        vm.updateItemFilter(BrowserItemFilter.ALL)
        advanceUntilIdle()
        vm.updateSearchQuery("")
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isRemoteSearchActive)
        assertEquals(listOf("d_root"), vm.uiState.value.visibleItems.map { it.id })
    }

    @Test
    fun serverSearch_submitSearchRunsImmediatelyWithoutDebounceWait() = runTest {
        val repo = FakeBrowserDataSource(UserSettings(autoExtractCovers = false))
        repo.folderCache["0"] = listOf(makeDir("d0", "Root"))
        repo.searchHandler = { cid, _, offset, _, _ ->
            FilePageResult(
                cid = cid,
                items = listOf(makeVideo("v_hit", "Hit.4K.mkv", parentId = "d0")),
                totalCount = 1,
                offset = offset,
                hasMore = false
            )
        }

        val vm = BrowserViewModel(
            repository = repo,
            searchDebounceMs = 10_000L,
            autoCoverSettleDelayMs = 0L,
            autoCoverCooldownMs = 0L
        )
        advanceUntilIdle()

        vm.updateSearchQuery("Hit")
        vm.submitSearch()
        advanceUntilIdle()

        assertEquals(listOf(Triple("0", "Hit", false)), repo.searchCalls)
        assertEquals(listOf("v_hit"), vm.uiState.value.visibleItems.map { it.id })
    }

    @Test
    fun autoCoverExtraction_extractsOnlyVisibleItemsSeriallyAndReusesAcrossViews() = runTest {
        val repo = FakeBrowserDataSource(UserSettings(autoExtractCovers = true))
        val v1 = makeVideo("v1", "Movie.1.mkv", updatedAt = 400)
        val v2 = makeVideo("v2", "Movie.2.mkv", updatedAt = 300)
        val v3 = makeVideo("v3", "Movie.3.mkv", updatedAt = 200)
        val v4 = makeVideo("v4", "Movie.4.mkv", updatedAt = 100)
        repo.folderCache["0"] = listOf(v1, v2, v3, v4)
        repo.recursiveVideoHandler = { cid, offset, _ ->
            FilePageResult(cid = cid, items = listOf(v1, v2, v3, v4), totalCount = 4, offset = offset, hasMore = false)
        }
        repo.coverGenerator = { item ->
            delay(50L)
            val path = "/local/frames/${item.coverCacheKey}.jpg"
            repo.localCovers[item.coverCacheKey] = path
            path
        }

        val vm = BrowserViewModel(
            repository = repo,
            autoCoverSettleDelayMs = 200L,
            autoCoverCooldownMs = 1_500L
        )
        // Supply viewport before settle completes so only v2 & v3 are visible
        vm.updateVisibleItemIds(listOf("v2", "v3"))
        advanceUntilIdle()

        assertEquals(listOf("v2", "v3"), repo.extractedCoverIds)
        assertEquals(1, repo.maxConcurrentCoverOps)
        val mapById = vm.uiState.value.displayItems.associateBy { it.id }
        assertNull(mapById["v1"]?.localCoverPath)
        assertEquals("/local/frames/sha_v2.jpg", mapById["v2"]?.localCoverPath)
        assertEquals("/local/frames/sha_v3.jpg", mapById["v3"]?.localCoverPath)
        assertNull(mapById["v4"]?.localCoverPath)

        // Switching to recursive VIDEOS reuses the same local covers without re-extracting
        vm.updateVisibleItemIds(listOf("v2", "v3"))
        vm.updateItemFilter(BrowserItemFilter.VIDEOS)
        advanceUntilIdle()

        assertEquals(listOf("v2", "v3"), repo.extractedCoverIds)
        val recursiveById = vm.uiState.value.displayItems.associateBy { it.id }
        assertEquals("/local/frames/sha_v2.jpg", recursiveById["v2"]?.localCoverPath)
        assertEquals("/local/frames/sha_v3.jpg", recursiveById["v3"]?.localCoverPath)

        // Disabling autoExtractCovers stops extracting newly scrolled items
        vm.updateAutoExtractCovers(false)
        advanceUntilIdle()
        vm.updateVisibleItemIds(listOf("v4"))
        advanceUntilIdle()

        assertEquals(listOf("v2", "v3"), repo.extractedCoverIds)
    }

    @Test
    fun autoCoverExtraction_tripsCircuitBreakerOnRiskControl911AndResumesAfterVerify() = runTest {
        val repo = FakeBrowserDataSource(UserSettings(autoExtractCovers = true))
        val v1 = makeVideo("v1", "Movie.1.mkv", updatedAt = 300)
        val v2 = makeVideo("v2", "Movie.2.mkv", updatedAt = 200)
        repo.folderCache["0"] = listOf(v1, v2)

        var shouldTriggerRisk = true
        repo.coverGenerator = { item ->
            if (shouldTriggerRisk) {
                throw Pan115Exception.RiskControlRequired()
            }
            val path = "/local/frames/${item.coverCacheKey}.jpg"
            repo.localCovers[item.coverCacheKey] = path
            path
        }

        val vm = BrowserViewModel(
            repository = repo,
            autoCoverSettleDelayMs = 50L,
            autoCoverCooldownMs = 100L
        )
        vm.updateVisibleItemIds(listOf("v1", "v2"))
        advanceUntilIdle()

        // Must stop immediately after v1 triggers 911 and NOT touch v2
        assertEquals(listOf("v1"), repo.extractedCoverIds)
        assertNotNull(vm.uiState.value.riskControlUrl)
        assertFalse(vm.uiState.value.isAutoExtractingCover)

        // Updating viewport again while circuit breaker is open must NOT fire requests
        vm.updateVisibleItemIds(listOf("v2"))
        advanceUntilIdle()
        assertEquals(listOf("v1"), repo.extractedCoverIds)

        // Once user completes risk verification, circuit breaker resets and extraction resumes
        shouldTriggerRisk = false
        vm.updateVisibleItemIds(listOf("v1", "v2"))
        vm.retryAfterRiskControl()
        advanceUntilIdle()

        assertNull(vm.uiState.value.riskControlUrl)
        assertEquals(listOf("v1", "v1", "v2"), repo.extractedCoverIds)
        assertEquals("/local/frames/sha_v2.jpg", vm.uiState.value.displayItems.first { it.id == "v2" }.localCoverPath)
    }

    @Test
    fun manualBatchCoverExtraction_processesMoreThanEightVideosAndSupportsStop() = runTest {
        val repo = FakeBrowserDataSource(UserSettings(autoExtractCovers = false))
        val twelveVideos = (1..12).map { i ->
            makeVideo("v$i", "Episode.$i.mkv", updatedAt = (100 - i).toLong())
        }
        repo.folderCache["0"] = twelveVideos

        val vm = BrowserViewModel(
            repository = repo,
            manualCoverCooldownMs = 100L
        )
        advanceUntilIdle()

        // Run full manual extraction: must cover all 12 videos (no 8-item ceiling)
        vm.prefetchSubfolderCovers()
        advanceUntilIdle()

        assertEquals(12, repo.extractedCoverIds.size)
        assertTrue(vm.uiState.value.displayItems.all { !it.localCoverPath.isNullOrBlank() })
        assertFalse(vm.uiState.value.isPrefetchingFolderCovers)

        // Clear cache and verify clicking stop mid-run cancels promptly
        vm.clearCoverCache()
        advanceUntilIdle()
        repo.extractedCoverIds.clear()
        repo.coverGenerator = { item ->
            delay(500L)
            val path = "/local/frames/${item.coverCacheKey}.jpg"
            repo.localCovers[item.coverCacheKey] = path
            path
        }

        vm.prefetchSubfolderCovers()
        runCurrent()
        assertTrue(vm.uiState.value.isPrefetchingFolderCovers)

        vm.prefetchSubfolderCovers() // toggle stop
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isPrefetchingFolderCovers)
        assertEquals("已停止封面提取", vm.uiState.value.toastMessage)
        assertTrue(repo.extractedCoverIds.size < 12)
    }

    @Test
    fun reloadLocalStateAfterPlayback_keepsRecursiveVideoModeAndRefreshesNewCover() = runTest {
        val repo = FakeBrowserDataSource(UserSettings(autoExtractCovers = false))
        repo.folderCache["0"] = listOf(makeDir("d1", "Folder"))
        val nested = makeVideo("v_nested", "Deep.Movie.mkv", parentId = "d1")
        repo.recursiveVideoHandler = { cid, offset, _ ->
            FilePageResult(cid = cid, items = listOf(nested), totalCount = 1, offset = offset, hasMore = false)
        }

        val vm = BrowserViewModel(repository = repo)
        advanceUntilIdle()

        vm.updateItemFilter(BrowserItemFilter.VIDEOS)
        advanceUntilIdle()
        vm.uiState.value.pendingScroll?.let { vm.consumePendingScroll(it.id) }
        assertNull(vm.uiState.value.displayItems.first().localCoverPath)

        // Simulate PlayerViewModel saving a frame capture during playback
        repo.localCovers[nested.coverCacheKey] = "/local/frames/captured_during_play.jpg"
        vm.reloadLocalStateAfterPlayback()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isRecursiveVideoActive)
        assertEquals(listOf("v_nested"), vm.uiState.value.visibleItems.map { it.id })
        assertEquals(
            "/local/frames/captured_during_play.jpg",
            vm.uiState.value.displayItems.first().localCoverPath
        )
        assertNull(vm.uiState.value.pendingScroll)
    }

    @Test
    fun reloadLocalStateAfterPlayback_preservesPaginatedItemsAndDoesNotResetScroll() = runTest {
        val repo = FakeBrowserDataSource(UserSettings(autoExtractCovers = false))
        val page0 = listOf(
            makeVideo("v1", "Movie.1.mkv", updatedAt = 400),
            makeVideo("v2", "Movie.2.mkv", updatedAt = 300)
        )
        val page1 = listOf(
            makeVideo("v3", "Movie.3.mkv", updatedAt = 200),
            makeVideo("v4", "Movie.4.mkv", updatedAt = 100)
        )
        repo.folderFetchHandler = { cid, offset, _ ->
            when (offset) {
                0 -> FilePageResult(cid = cid, items = page0, totalCount = 4, offset = 0, hasMore = true)
                2 -> FilePageResult(cid = cid, items = page1, totalCount = 4, offset = 2, hasMore = false)
                else -> FilePageResult(cid = cid, items = emptyList(), totalCount = 4, offset = offset, hasMore = false)
            }
        }

        val vm = BrowserViewModel(repository = repo, pageSize = 2)
        advanceUntilIdle()

        vm.loadMore()
        advanceUntilIdle()
        assertEquals(listOf("v1", "v2", "v3", "v4"), vm.uiState.value.visibleItems.map { it.id })

        vm.updateScrollPosition(index = 3, offset = 120)
        repo.localCovers["sha_v4"] = "/local/frames/v4_new.jpg"
        vm.reloadLocalStateAfterPlayback()
        advanceUntilIdle()

        assertEquals(listOf("v1", "v2", "v3", "v4"), vm.uiState.value.visibleItems.map { it.id })
        assertEquals("/local/frames/v4_new.jpg", vm.uiState.value.displayItems.first { it.id == "v4" }.localCoverPath)
        assertNull("Returning from playback must not trigger a scroll reset", vm.uiState.value.pendingScroll)
    }

    @Test
    fun folderNavigation_scrollsToTopOnEnterAndRestoresSavedPositionOnNavigateUp() = runTest {
        val repo = FakeBrowserDataSource(UserSettings(autoExtractCovers = false))
        val subDir = makeDir("sub_1", "Movies")
        val rootVideo = makeVideo("v_root", "Root.mkv")
        val subVideo = makeVideo("v_sub", "Sub.mkv", parentId = "sub_1")
        repo.folderCache["0"] = listOf(subDir, rootVideo)
        repo.folderCache["sub_1"] = listOf(subVideo)

        val vm = BrowserViewModel(repository = repo)
        advanceUntilIdle()

        // Record scroll position in root before entering subfolder
        vm.updateScrollPosition(index = 18, offset = 240)

        vm.openFolder(subDir)
        advanceUntilIdle()
        val enterScroll = vm.uiState.value.pendingScroll
        assertNotNull(enterScroll)
        assertEquals(0, enterScroll!!.index)
        assertEquals(0, enterScroll.offset)
        vm.consumePendingScroll(enterScroll.id)
        assertNull(vm.uiState.value.pendingScroll)

        // Navigate back up to root -> should restore saved (18, 240)
        assertTrue(vm.navigateUp())
        advanceUntilIdle()
        val restoredScroll = vm.uiState.value.pendingScroll
        assertNotNull(restoredScroll)
        assertEquals(18, restoredScroll!!.index)
        assertEquals(240, restoredScroll.offset)
    }

    @Test
    fun clearPlaybackHistory_clearsProgressBadgesAndCallsRepository() = runTest {
        val repo = FakeBrowserDataSource(UserSettings(autoExtractCovers = false))
        val watchedVideo = makeVideo("v1", "Watched.Movie.mkv").copy(
            lastPlayedPositionMs = 1_200_000L,
            lastPlayedDurationMs = 3_600_000L
        )
        repo.folderCache["0"] = listOf(watchedVideo)

        val vm = BrowserViewModel(repository = repo)
        advanceUntilIdle()
        assertEquals(1_200_000L, vm.uiState.value.displayItems.first().lastPlayedPositionMs)

        vm.clearPlaybackHistory()
        advanceUntilIdle()

        assertEquals(1, repo.clearHistoryCalls)
        assertEquals(0L, vm.uiState.value.displayItems.first().lastPlayedPositionMs)
        assertEquals(0L, vm.uiState.value.displayItems.first().lastPlayedDurationMs)
        assertEquals("已清空观看记录", vm.uiState.value.toastMessage)
    }

    @Test
    fun pauseBackgroundWorkForPlayback_stopsRunningAutoCoverExtraction() = runTest {
        val repo = FakeBrowserDataSource(UserSettings(autoExtractCovers = true))
        repo.folderCache["0"] = listOf(
            makeVideo("v1", "Movie.1.mkv", updatedAt = 300),
            makeVideo("v2", "Movie.2.mkv", updatedAt = 200)
        )
        repo.coverGenerator = { item ->
            delay(500L)
            "/local/frames/${item.coverCacheKey}.jpg"
        }

        val vm = BrowserViewModel(
            repository = repo,
            autoCoverSettleDelayMs = 0L,
            autoCoverCooldownMs = 500L
        )
        vm.updateVisibleItemIds(listOf("v1", "v2"))
        runCurrent()
        assertTrue(vm.uiState.value.isAutoExtractingCover)

        vm.pauseBackgroundWorkForPlayback()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isAutoExtractingCover)
        assertEquals(listOf("v1"), repo.extractedCoverIds)

        // Changing a playback setting (e.g. boost speed) while in Player must NOT resume cover extraction
        vm.updateLongPressBoostSpeed(3.0f)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isAutoExtractingCover)
        assertEquals(listOf("v1"), repo.extractedCoverIds)
    }

    @Test
    fun clearCoverCache_doesNotImmediatelyReExtractCoversWhenAutoExtractEnabled() = runTest {
        val repo = FakeBrowserDataSource(UserSettings(autoExtractCovers = true))
        repo.localCovers["sha_v1"] = "/local/frames/sha_v1.jpg"
        repo.folderCache["0"] = listOf(makeVideo("v1", "Movie.1.mkv", localCoverPath = "/local/frames/sha_v1.jpg"))

        val vm = BrowserViewModel(
            repository = repo,
            autoCoverSettleDelayMs = 0L,
            autoCoverCooldownMs = 0L
        )
        advanceUntilIdle()
        assertTrue(repo.extractedCoverIds.isEmpty())

        vm.clearCoverCache()
        advanceUntilIdle()

        assertNull(vm.uiState.value.displayItems.first().localCoverPath)
        assertTrue("Clearing cover cache should not immediately re-extract", repo.extractedCoverIds.isEmpty())
    }

    @Test
    fun removeHistoryItem_clearsItemProgressBadgeAndResetSearchAndFilterAvoidsWastedRecursiveFetch() = runTest {
        val repo = FakeBrowserDataSource(UserSettings(autoExtractCovers = false))
        val v1 = makeVideo("v1", "Movie.1.mkv").copy(
            lastPlayedPositionMs = 600_000L,
            lastPlayedDurationMs = 1_200_000L
        )
        repo.folderCache["0"] = listOf(v1)
        repo.searchHandler = { cid, _, offset, _, _ ->
            FilePageResult(cid = cid, items = emptyList(), totalCount = 0, offset = offset, hasMore = false)
        }

        val vm = BrowserViewModel(repository = repo, searchDebounceMs = 0L)
        advanceUntilIdle()

        vm.removeHistoryItem(v1.pickCode)
        advanceUntilIdle()
        assertEquals(0L, vm.uiState.value.displayItems.first().lastPlayedPositionMs)

        // Enter VIDEOS + search with 0 hits, then atomically reset search & filter
        vm.updateItemFilter(BrowserItemFilter.VIDEOS)
        advanceUntilIdle()
        val recursiveCallsBeforeReset = repo.recursiveFetchCalls.size
        vm.updateSearchQuery("nomatch")
        advanceUntilIdle()

        vm.resetSearchAndFilter()
        advanceUntilIdle()

        assertEquals(BrowserItemFilter.ALL, vm.uiState.value.itemFilter)
        assertEquals("", vm.uiState.value.searchQuery)
        assertFalse(vm.uiState.value.isRemoteSearchActive)
        assertFalse(vm.uiState.value.isRecursiveVideoActive)
        assertEquals(
            "Atomic resetSearchAndFilter must not trigger an extra recursive video fetch",
            recursiveCallsBeforeReset,
            repo.recursiveFetchCalls.size
        )
    }

    @Test
    fun cardLongPressPreview_usesDiskCacheInstantlyAndSupportsHlsAndRangeFallback() = runTest {
        val repo = FakeBrowserDataSource(UserSettings(autoExtractCovers = false))
        val vCached = makeVideo("v_cached", "Cached.Movie.mkv")
        val vHls = makeVideo("v_hls", "Hls.Movie.mkv")
        val vCold = makeVideo("v_cold", "Cold.BT.REMUX.mkv")
        repo.folderCache["0"] = listOf(vCached, vHls, vCold)
        repo.cachedPreviewFrames[vCached.coverCacheKey] = listOf(
            "/cache/p0.jpg",
            "/cache/p1.jpg",
            "/cache/p2.jpg"
        )
        val hlsStream = VideoStreamSource(
            id = "hls_480",
            label = "480P",
            resolutionHeight = 480,
            bandwidth = 800_000L,
            url = "https://115.com/preview.m3u8",
            isHls = true,
            isOriginal = false
        )
        val origStream = VideoStreamSource(
            id = "orig",
            label = "原画直链",
            resolutionHeight = 2160,
            bandwidth = Long.MAX_VALUE,
            url = "https://cdn.115.com/cold.mkv",
            isHls = false,
            isOriginal = true
        )
        repo.previewStreamHandler = { pc ->
            when (pc) {
                vHls.pickCode -> hlsStream
                vCold.pickCode -> origStream
                else -> null
            }
        }
        repo.extractPreviewFramesHandler = { _, _, onFrameReady ->
            val paths = listOf("/cache/cold_0.jpg", "/cache/cold_1.jpg", "/cache/cold_2.jpg")
            onFrameReady(paths.take(1))
            onFrameReady(paths)
            paths
        }

        val vm = BrowserViewModel(repository = repo)
        advanceUntilIdle()

        // 1. Cached preview frames hit disk in 0ms with zero network requests
        vm.startCardPreview(vCached.id, vCached)
        assertEquals(vCached.id, vm.uiState.value.cardPreview?.itemId)
        assertFalse(vm.uiState.value.cardPreview!!.isLoading)
        assertEquals(3, vm.uiState.value.cardPreview!!.framePaths.size)
        assertTrue(repo.previewStreamCalls.isEmpty())

        // 2. Long-pressing the same card again toggles preview off
        vm.startCardPreview(vCached.id, vCached)
        assertNull(vm.uiState.value.cardPreview)

        // 3. HLS-transcoded video resolves low-bitrate HLS preview stream
        vm.startCardPreview(vHls.id, vHls)
        advanceUntilIdle()
        assertEquals(hlsStream, vm.uiState.value.cardPreview?.hlsStream)

        // 4. Cold untranscoded BT video extracts and streams keyframes via HTTP Range
        vm.startCardPreview(vCold.id, vCold)
        advanceUntilIdle()
        assertEquals(vCold.id, vm.uiState.value.cardPreview?.itemId)
        assertFalse(vm.uiState.value.cardPreview!!.isLoading)
        assertEquals(3, vm.uiState.value.cardPreview!!.framePaths.size)

        vm.stopCardPreview()
        assertNull(vm.uiState.value.cardPreview)
    }

    @Test
    fun cardLongPressPreview_hlsFailureFallsBackToRangeKeyframesAndAppliesCover() = runTest {
        val repo = FakeBrowserDataSource(UserSettings(autoExtractCovers = false))
        val video = makeVideo("v_fb", "Fallback.Movie.mkv")
        repo.folderCache["0"] = listOf(video)

        val hlsStream = VideoStreamSource(
            id = "hls_480",
            label = "480P",
            resolutionHeight = 480,
            bandwidth = 500_000L,
            url = "https://115.com/broken.m3u8",
            isHls = true,
            isOriginal = false
        )
        val origStream = VideoStreamSource(
            id = "orig",
            label = "原画直链",
            resolutionHeight = 2160,
            bandwidth = Long.MAX_VALUE,
            url = "https://cdn.115.com/orig.mkv",
            isHls = false,
            isOriginal = true
        )
        repo.previewStreamHandler = { hlsStream }
        repo.originalPreviewStreamHandler = { origStream }
        repo.extractPreviewFramesHandler = { item, _, onFrameReady ->
            repo.localCovers[item.coverCacheKey] = "/cache/cover_from_preview.jpg"
            val paths = listOf("/cache/f0.jpg", "/cache/f1.jpg")
            onFrameReady(paths)
            paths
        }

        val vm = BrowserViewModel(repository = repo)
        advanceUntilIdle()

        vm.startCardPreview(video.id, video)
        advanceUntilIdle()
        assertEquals(hlsStream, vm.uiState.value.cardPreview?.hlsStream)

        // Simulate ExoPlayer HLS error triggering fallback to Range keyframes
        vm.fallbackCardPreviewToKeyframes()
        advanceUntilIdle()

        assertNull(vm.uiState.value.cardPreview?.hlsStream)
        assertEquals(listOf("/cache/f0.jpg", "/cache/f1.jpg"), vm.uiState.value.cardPreview?.framePaths)
        assertEquals(
            "/cache/cover_from_preview.jpg",
            vm.uiState.value.displayItems.first { it.id == video.id }.localCoverPath
        )
    }

    @Test
    fun cardLongPressPreview_pausesAutoCoverAndHandles911RiskControl() = runTest {
        val repo = FakeBrowserDataSource(UserSettings(autoExtractCovers = true))
        val v1 = makeVideo("v1", "Movie.1.mkv", updatedAt = 300)
        val v2 = makeVideo("v2", "Movie.2.mkv", updatedAt = 200)
        repo.folderCache["0"] = listOf(v1, v2)
        repo.coverGenerator = { item ->
            delay(400L)
            "/local/frames/${item.coverCacheKey}.jpg"
        }
        repo.previewStreamHandler = { throw Pan115Exception.RiskControlRequired() }

        val vm = BrowserViewModel(
            repository = repo,
            autoCoverSettleDelayMs = 0L,
            autoCoverCooldownMs = 500L
        )
        vm.updateVisibleItemIds(listOf("v1", "v2"))
        runCurrent()
        assertTrue(vm.uiState.value.isAutoExtractingCover)

        // Starting preview pauses auto cover; 911 stops preview and surfaces risk dialog
        vm.startCardPreview(v2.id, v2)
        advanceUntilIdle()

        assertNull(vm.uiState.value.cardPreview)
        assertNotNull(vm.uiState.value.riskControlUrl)
        assertFalse(vm.uiState.value.isAutoExtractingCover)
    }

    @Test
    fun folderSnapshot_preservesPaginationAcrossSubfolderAndRefreshesOnSortMismatch() = runTest {
        val repo = FakeBrowserDataSource(
            UserSettings(
                autoExtractCovers = false,
                sortOrder = FileSortOrder.USER_PTIME,
                sortAscending = false
            )
        )
        val subDir = makeDir("sub_1", "Sub")
        val v1 = makeVideo("v1", "Root.1.mkv", updatedAt = 500)
        val vSub = makeVideo("v_sub", "Sub.1.mkv", parentId = "sub_1", updatedAt = 300)
        repo.folderCache["0"] = listOf(subDir, v1)
        repo.folderSnapshots["0"] = CachedFolderSnapshot(
            items = listOf(subDir, v1),
            totalCount = 250,
            fetchedOffset = 100,
            hasMore = true,
            sortOrder = FileSortOrder.USER_PTIME,
            sortAscending = false
        )
        repo.folderCache["sub_1"] = listOf(vSub)

        val vm = BrowserViewModel(repository = repo)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.hasMore)
        assertEquals(250, vm.uiState.value.totalCount)

        // Enter subfolder then navigate back -> cached pagination metadata must remain intact
        vm.openFolder(subDir)
        advanceUntilIdle()
        assertTrue(vm.navigateUp())
        advanceUntilIdle()

        assertTrue("Returning from subfolder must preserve persisted hasMore=true", vm.uiState.value.hasMore)
        assertEquals(250, vm.uiState.value.totalCount)
        assertTrue("Matching cached sort must not fire unnecessary remote fetch", repo.folderFetchCalls.isEmpty())

        // Changing sort order in subfolder then returning to root with mismatched cached sort must refresh remotely
        vm.openFolder(subDir)
        advanceUntilIdle()
        repo.folderFetchCalls.clear()
        vm.updateSort(FileSortOrder.FILE_NAME, true)
        advanceUntilIdle()
        assertTrue(vm.navigateUp())
        advanceUntilIdle()

        assertTrue(
            "Sort mismatch against cached folder snapshot must trigger remote refresh",
            repo.folderFetchCalls.any { it.first == "0" && it.second == 0 }
        )
    }
}
