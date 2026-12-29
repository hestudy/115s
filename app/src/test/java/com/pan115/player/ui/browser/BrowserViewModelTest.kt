package com.pan115.player.ui.browser

import com.pan115.player.data.local.PlaybackHistoryEntity
import com.pan115.player.data.model.CloudItem
import com.pan115.player.data.model.FilePageResult
import com.pan115.player.data.model.FileSortOrder
import com.pan115.player.data.model.Pan115Credential
import com.pan115.player.data.model.Pan115Exception
import com.pan115.player.data.model.UserSettings
import com.pan115.player.data.repository.BrowserDataSource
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
        val localCovers = mutableMapOf<String, String>()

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

        override fun getCoverCacheStats(): Pair<Int, Long> = localCovers.size to (localCovers.size * 24_000L)

        override fun clearCoverCache() {
            localCovers.clear()
        }

        override suspend fun deletePlaybackHistory(pickCode: String) = Unit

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
    }
}
