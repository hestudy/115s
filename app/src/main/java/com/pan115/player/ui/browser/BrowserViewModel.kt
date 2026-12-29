package com.pan115.player.ui.browser

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pan115.player.data.local.PlaybackHistoryEntity
import com.pan115.player.data.model.CloudItem
import com.pan115.player.data.model.FileSortOrder
import com.pan115.player.data.model.Pan115Credential
import com.pan115.player.data.model.Pan115Exception
import com.pan115.player.data.model.UserSettings
import com.pan115.player.data.model.VideoStreamSource
import com.pan115.player.data.repository.BrowserDataSource
import com.pan115.player.domain.BtFolderProcessor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class BreadcrumbEntry(
    val cid: String,
    val name: String
)

data class ScrollRestoreRequest(
    val id: Long,
    val index: Int = 0,
    val offset: Int = 0
)

data class CardPreviewState(
    val itemId: String,
    val video: CloudItem,
    val isLoading: Boolean = true,
    val hlsStream: VideoStreamSource? = null,
    val framePaths: List<String> = emptyList()
)

enum class BrowserItemFilter(val label: String) {
    ALL("全部"),
    VIDEOS("仅视频"),
    FOLDERS("文件夹")
}

data class BrowserUiState(
    val breadcrumbs: List<BreadcrumbEntry> = listOf(BreadcrumbEntry("0", "全部文件")),
    val rawItems: List<CloudItem> = emptyList(),
    val displayItems: List<CloudItem> = emptyList(),
    val folderCoverMap: Map<String, CloudItem> = emptyMap(),
    val searchQuery: String = "",
    val isRemoteSearchActive: Boolean = false,
    val isRecursiveVideoActive: Boolean = false,
    val itemFilter: BrowserItemFilter = BrowserItemFilter.ALL,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isPrefetchingFolderCovers: Boolean = false,
    val isAutoExtractingCover: Boolean = false,
    val folderCoverProgress: String? = null,
    val hasMore: Boolean = false,
    val totalCount: Int = 0,
    val errorMessage: String? = null,
    val toastMessage: String? = null,
    val coverCacheCount: Int = 0,
    val coverCacheBytes: Long = 0L,
    val riskControlUrl: String? = null,
    val authExpired: Boolean = false,
    val pendingScroll: ScrollRestoreRequest? = null,
    val cardPreview: CardPreviewState? = null,
    val settings: UserSettings = UserSettings()
) {
    val currentCid: String get() = breadcrumbs.last().cid
    val currentTitle: String get() = breadcrumbs.last().name
    val isAtRoot: Boolean get() = breadcrumbs.size <= 1

    val visibleItems: List<CloudItem>
        get() {
            val q = searchQuery.trim()
            return displayItems.filter { item ->
                val matchesType = when (itemFilter) {
                    BrowserItemFilter.ALL -> true
                    BrowserItemFilter.VIDEOS -> !item.isDirectory && item.isVideo
                    BrowserItemFilter.FOLDERS -> item.isDirectory
                }
                val matchesQuery = isRemoteSearchActive || q.isEmpty() || item.name.contains(q, ignoreCase = true)
                matchesType && matchesQuery
            }
        }
}

class BrowserViewModel(
    private val repository: BrowserDataSource,
    private val searchDebounceMs: Long = DEFAULT_SEARCH_DEBOUNCE_MS,
    private val autoCoverSettleDelayMs: Long = DEFAULT_AUTO_COVER_SETTLE_MS,
    private val autoCoverCooldownMs: Long = DEFAULT_AUTO_COVER_COOLDOWN_MS,
    private val manualCoverCooldownMs: Long = DEFAULT_MANUAL_COVER_COOLDOWN_MS,
    private val pageSize: Int = DEFAULT_PAGE_SIZE
) : ViewModel() {

    private data class SavedFolderPaging(
        val cid: String,
        val offset: Int,
        val totalCount: Int,
        val hasMore: Boolean
    )

    private val _uiState = MutableStateFlow(BrowserUiState())
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    val credential: StateFlow<Pan115Credential> = repository.cachedCredential

    val recentHistory: StateFlow<List<PlaybackHistoryEntity>> = repository.recentHistoryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var currentOffset = 0
    private var savedFolderPaging: SavedFolderPaging? = null
    private var loadJob: Job? = null
    private var loadMoreJob: Job? = null
    private var searchDebounceJob: Job? = null
    private var folderCoverPrefetchJob: Job? = null
    private var autoCoverJob: Job? = null
    private var resolveFolderCoversJob: Job? = null
    private var cardPreviewJob: Job? = null

    private var latestVisibleIds: List<String> = emptyList()
    private val failedCoverKeys = mutableSetOf<String>()
    private val savedFolderScrolls = mutableMapOf<String, Pair<Int, Int>>()
    private var nextScrollRequestId = 1L
    private var autoCoverPausedByRiskControl = false
    private var isPausedForPlayback = false
    private var isPausedForPreview = false
    private var lastSearchVideosOnly: Boolean? = null

    private fun createScrollRequest(index: Int = 0, offset: Int = 0): ScrollRestoreRequest =
        ScrollRestoreRequest(id = nextScrollRequestId++, index = index.coerceAtLeast(0), offset = offset.coerceAtLeast(0))

    init {
        refreshCoverCacheStats()
        viewModelScope.launch {
            var initializedSettings = false
            repository.settingsFlow.collect { newSettings ->
                val prev = _uiState.value.settings
                _uiState.update { state ->
                    state.copy(
                        settings = newSettings,
                        displayItems = processItemsForCurrentMode(
                            rawItems = state.rawItems,
                            settings = newSettings,
                            isRecursiveVideo = state.isRecursiveVideoActive
                        )
                    )
                }
                if (initializedSettings &&
                    (prev.sortOrder != newSettings.sortOrder || prev.sortAscending != newSettings.sortAscending)
                ) {
                    savedFolderScrolls.remove(_uiState.value.currentCid)
                    refreshCurrentFolder(scrollToTop = true)
                }
                if (!newSettings.autoExtractCovers) {
                    stopAutoCoverExtraction()
                } else {
                    scheduleAutoCoverExtraction()
                }
                initializedSettings = true
            }
        }
        viewModelScope.launch {
            var sawNonEmptyHistory = false
            repository.recentHistoryFlow.collect { historyList ->
                if (historyList.isEmpty() && !sawNonEmptyHistory) return@collect
                if (historyList.isNotEmpty()) sawNonEmptyHistory = true
                val historyByPickCode = historyList.associateBy { it.pickCode }
                _uiState.update { s ->
                    var changed = false
                    val updatedRaw = s.rawItems.map { item ->
                        if (item.isDirectory || item.pickCode.isBlank()) {
                            item
                        } else {
                            val hist = historyByPickCode[item.pickCode]
                            if (hist == null) {
                                if (historyList.isEmpty() &&
                                    (item.lastPlayedPositionMs != 0L || item.lastPlayedDurationMs != 0L)
                                ) {
                                    changed = true
                                    item.copy(lastPlayedPositionMs = 0L, lastPlayedDurationMs = 0L)
                                } else {
                                    item
                                }
                            } else {
                                val newCover = hist.localCoverPath.takeIf { it.isNotBlank() }
                                    ?: repository.getLocalCoverPath(item.coverCacheKey)
                                    ?: item.localCoverPath
                                if (hist.positionMs != item.lastPlayedPositionMs ||
                                    hist.durationMs != item.lastPlayedDurationMs ||
                                    newCover != item.localCoverPath
                                ) {
                                    changed = true
                                    item.copy(
                                        lastPlayedPositionMs = hist.positionMs,
                                        lastPlayedDurationMs = hist.durationMs,
                                        localCoverPath = newCover
                                    )
                                } else {
                                    item
                                }
                            }
                        }
                    }
                    if (!changed) {
                        s
                    } else {
                        s.copy(
                            rawItems = updatedRaw,
                            displayItems = processItemsForCurrentMode(updatedRaw, s.settings, s.isRecursiveVideoActive)
                        )
                    }
                }
            }
        }
        loadFolder(cid = "0", forceRemote = false)
    }

    fun updateScrollPosition(index: Int, offset: Int) {
        val state = _uiState.value
        if (state.pendingScroll != null || state.isLoading) return
        if (!state.isRemoteSearchActive &&
            !state.isRecursiveVideoActive &&
            state.itemFilter == BrowserItemFilter.ALL
        ) {
            savedFolderScrolls[state.currentCid] = index.coerceAtLeast(0) to offset.coerceAtLeast(0)
        }
    }

    fun consumePendingScroll(requestId: Long) {
        _uiState.update { state ->
            if (state.pendingScroll?.id == requestId) state.copy(pendingScroll = null) else state
        }
    }

    fun openFolder(folder: CloudItem) {
        if (!folder.isDirectory) return
        cancelTransientJobs()
        savedFolderPaging = null
        latestVisibleIds = emptyList()
        _uiState.update { state ->
            state.copy(
                breadcrumbs = state.breadcrumbs + BreadcrumbEntry(folder.id, folder.name),
                searchQuery = "",
                isRemoteSearchActive = false,
                isRecursiveVideoActive = false,
                itemFilter = BrowserItemFilter.ALL,
                isLoading = true,
                pendingScroll = null
            )
        }
        loadFolder(cid = folder.id, forceRemote = false, targetScroll = 0 to 0)
    }

    fun navigateToBreadcrumb(index: Int) {
        val current = _uiState.value.breadcrumbs
        if (index !in current.indices || index == current.lastIndex) return
        val trimmed = current.subList(0, index + 1)
        val targetCid = trimmed.last().cid
        val restoredScroll = savedFolderScrolls[targetCid] ?: (0 to 0)
        cancelTransientJobs()
        savedFolderPaging = null
        latestVisibleIds = emptyList()
        _uiState.update {
            it.copy(
                breadcrumbs = trimmed,
                searchQuery = "",
                isRemoteSearchActive = false,
                isRecursiveVideoActive = false,
                itemFilter = BrowserItemFilter.ALL,
                isLoading = true,
                pendingScroll = null
            )
        }
        loadFolder(cid = targetCid, forceRemote = false, targetScroll = restoredScroll)
    }

    fun navigateUp(): Boolean {
        val current = _uiState.value.breadcrumbs
        if (current.size <= 1) return false
        navigateToBreadcrumb(current.lastIndex - 1)
        return true
    }

    fun updateSearchQuery(query: String) {
        val prevTrimmed = _uiState.value.searchQuery.trim()
        val nextTrimmed = query.trim()
        _uiState.update { it.copy(searchQuery = query) }
        searchDebounceJob?.cancel()

        if (nextTrimmed.isEmpty()) {
            if (_uiState.value.isRemoteSearchActive || prevTrimmed.isNotEmpty()) {
                lastSearchVideosOnly = null
                _uiState.update { it.copy(isRemoteSearchActive = false) }
                restoreActiveNonSearchMode()
            }
            return
        }

        searchDebounceJob = viewModelScope.launch {
            if (searchDebounceMs > 0L) {
                delay(searchDebounceMs)
            }
            executeRemoteSearch(query = nextTrimmed)
        }
    }

    fun submitSearch() {
        searchDebounceJob?.cancel()
        val trimmed = _uiState.value.searchQuery.trim()
        if (trimmed.isEmpty()) {
            if (_uiState.value.isRemoteSearchActive) {
                lastSearchVideosOnly = null
                _uiState.update { it.copy(isRemoteSearchActive = false) }
                restoreActiveNonSearchMode()
            }
            return
        }
        executeRemoteSearch(query = trimmed)
    }

    fun updateItemFilter(filter: BrowserItemFilter) {
        val state = _uiState.value
        if (state.itemFilter == filter) return

        val trimmedQuery = state.searchQuery.trim()
        _uiState.update { it.copy(itemFilter = filter) }

        if (trimmedQuery.isNotEmpty()) {
            val needVideosOnly = filter == BrowserItemFilter.VIDEOS
            if (!state.isRemoteSearchActive || lastSearchVideosOnly != needVideosOnly) {
                searchDebounceJob?.cancel()
                executeRemoteSearch(query = trimmedQuery)
            } else {
                _uiState.update { it.copy(pendingScroll = createScrollRequest(0, 0)) }
                scheduleAutoCoverExtraction()
            }
            return
        }

        if (filter == BrowserItemFilter.VIDEOS) {
            if (!state.isRecursiveVideoActive) {
                savedFolderPaging = SavedFolderPaging(
                    cid = state.currentCid,
                    offset = currentOffset,
                    totalCount = state.totalCount,
                    hasMore = state.hasMore
                )
            }
            loadRecursiveVideos(cid = state.currentCid)
        } else if (state.isRecursiveVideoActive) {
            val targetScroll = if (filter == BrowserItemFilter.ALL) {
                savedFolderScrolls[state.currentCid] ?: (0 to 0)
            } else {
                0 to 0
            }
            _uiState.update { it.copy(isRecursiveVideoActive = false, pendingScroll = null) }
            loadFolder(cid = state.currentCid, forceRemote = false, targetScroll = targetScroll)
        } else {
            val targetScroll = if (filter == BrowserItemFilter.ALL) {
                savedFolderScrolls[state.currentCid] ?: (0 to 0)
            } else {
                0 to 0
            }
            _uiState.update {
                it.copy(pendingScroll = createScrollRequest(targetScroll.first, targetScroll.second))
            }
            scheduleAutoCoverExtraction()
        }
    }

    fun updateVisibleItemIds(ids: List<String>) {
        if (ids == latestVisibleIds) return
        latestVisibleIds = ids
        scheduleAutoCoverExtraction()
    }

    fun consumeToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun refreshCoverCacheStats() {
        val (count, bytes) = repository.getCoverCacheStats()
        _uiState.update { it.copy(coverCacheCount = count, coverCacheBytes = bytes) }
    }

    fun resetSearchAndFilter() {
        searchDebounceJob?.cancel()
        lastSearchVideosOnly = null
        val state = _uiState.value
        val needsReload = state.isRemoteSearchActive || state.isRecursiveVideoActive
        val targetScroll = savedFolderScrolls[state.currentCid] ?: (0 to 0)
        _uiState.update {
            it.copy(
                searchQuery = "",
                isRemoteSearchActive = false,
                isRecursiveVideoActive = false,
                itemFilter = BrowserItemFilter.ALL,
                pendingScroll = if (!needsReload) createScrollRequest(targetScroll.first, targetScroll.second) else null
            )
        }
        if (needsReload) {
            loadFolder(cid = state.currentCid, forceRemote = false, targetScroll = targetScroll)
        } else {
            scheduleAutoCoverExtraction()
        }
    }

    fun removeHistoryItem(pickCode: String) {
        viewModelScope.launch {
            repository.deletePlaybackHistory(pickCode)
            _uiState.update { state ->
                val updatedRaw = state.rawItems.map { item ->
                    if (!item.isDirectory && item.pickCode == pickCode) {
                        item.copy(lastPlayedPositionMs = 0L, lastPlayedDurationMs = 0L)
                    } else {
                        item
                    }
                }
                state.copy(
                    rawItems = updatedRaw,
                    displayItems = processItemsForCurrentMode(updatedRaw, state.settings, state.isRecursiveVideoActive),
                    toastMessage = "已从继续观看移除"
                )
            }
        }
    }

    fun clearPlaybackHistory() {
        viewModelScope.launch {
            repository.clearPlaybackHistory()
            _uiState.update { state ->
                val clearedRaw = state.rawItems.map { item ->
                    if (item.isDirectory) item
                    else item.copy(lastPlayedPositionMs = 0L, lastPlayedDurationMs = 0L)
                }
                state.copy(
                    rawItems = clearedRaw,
                    displayItems = processItemsForCurrentMode(clearedRaw, state.settings, state.isRecursiveVideoActive),
                    toastMessage = "已清空观看记录"
                )
            }
        }
    }

    fun pauseBackgroundWorkForPlayback() {
        isPausedForPlayback = true
        stopCardPreview(resumeAutoCover = false)
        resolveFolderCoversJob?.cancel()
        stopCoverJobs()
    }

    /**
     * Starts an inline card video preview on long-press:
     * 1. Instant 0ms playback if storyboard frames are already cached on local disk.
     * 2. Otherwise resolves the lowest-bitrate 115 HLS m3u8 stream for smooth muted highlight playback.
     * 3. Falls back to streaming 5 HTTP Range keyframes (cached permanently) for untranscoded BT MKVs.
     */
    fun startCardPreview(cardItemId: String, video: CloudItem) {
        if (video.isDirectory || video.pickCode.isBlank()) return
        if (_uiState.value.cardPreview?.itemId == cardItemId) {
            stopCardPreview()
            return
        }

        cardPreviewJob?.cancel()
        isPausedForPreview = true
        stopAutoCoverExtraction()

        val cachedFrames = repository.getCachedPreviewFrames(video.coverCacheKey)
        if (cachedFrames.size >= 3) {
            _uiState.update {
                it.copy(
                    cardPreview = CardPreviewState(
                        itemId = cardItemId,
                        video = video,
                        isLoading = false,
                        framePaths = cachedFrames
                    )
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                cardPreview = CardPreviewState(
                    itemId = cardItemId,
                    video = video,
                    isLoading = true,
                    framePaths = cachedFrames
                )
            )
        }

        cardPreviewJob = viewModelScope.launch {
            try {
                val stream = repository.resolveCardPreviewStream(video.pickCode)
                if (stream == null) {
                    if (cachedFrames.isEmpty()) {
                        stopCardPreview()
                        _uiState.update { it.copy(toastMessage = "暂无法获取该视频预览帧") }
                    } else {
                        _uiState.update { s ->
                            s.copy(cardPreview = s.cardPreview?.takeIf { it.itemId == cardItemId }?.copy(isLoading = false))
                        }
                    }
                    return@launch
                }

                if (stream.isHls) {
                    _uiState.update { s ->
                        if (s.cardPreview?.itemId != cardItemId) s
                        else s.copy(
                            cardPreview = s.cardPreview.copy(
                                isLoading = true,
                                hlsStream = stream
                            )
                        )
                    }
                    return@launch
                }

                extractRangePreviewFrames(cardItemId = cardItemId, video = video, stream = stream)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Pan115Exception.RiskControlRequired) {
                autoCoverPausedByRiskControl = true
                stopCardPreview(resumeAutoCover = false)
                handleError(e, isLoadMore = false)
            } catch (e: Pan115Exception.AuthExpired) {
                autoCoverPausedByRiskControl = true
                stopCardPreview(resumeAutoCover = false)
                handleError(e, isLoadMore = false)
            } catch (_: Exception) {
                if (cachedFrames.isEmpty()) {
                    stopCardPreview()
                    _uiState.update { it.copy(toastMessage = "预览帧加载失败") }
                }
            }
        }
    }

    /**
     * Called if HLS inline preview playback errors out on a card; cleanly falls back to
     * HTTP Range keyframe storyboard extraction or stops preview if unavailable.
     */
    fun fallbackCardPreviewToKeyframes() {
        val current = _uiState.value.cardPreview ?: return
        if (current.framePaths.isNotEmpty()) {
            _uiState.update { s ->
                s.copy(cardPreview = s.cardPreview?.copy(hlsStream = null, isLoading = false))
            }
            return
        }
        val cardItemId = current.itemId
        val video = current.video
        cardPreviewJob?.cancel()
        cardPreviewJob = viewModelScope.launch {
            _uiState.update { s ->
                if (s.cardPreview?.itemId != cardItemId) s
                else s.copy(cardPreview = s.cardPreview.copy(hlsStream = null, isLoading = true))
            }
            try {
                val stream = repository.resolveOriginalPreviewStream(video.pickCode)
                if (stream == null) {
                    stopCardPreview()
                    _uiState.update { it.copy(toastMessage = "该视频暂不支持实时预览") }
                    return@launch
                }
                extractRangePreviewFrames(cardItemId = cardItemId, video = video, stream = stream)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Pan115Exception.RiskControlRequired) {
                autoCoverPausedByRiskControl = true
                stopCardPreview(resumeAutoCover = false)
                handleError(e, isLoadMore = false)
            } catch (e: Pan115Exception.AuthExpired) {
                autoCoverPausedByRiskControl = true
                stopCardPreview(resumeAutoCover = false)
                handleError(e, isLoadMore = false)
            } catch (_: Exception) {
                stopCardPreview()
            }
        }
    }

    private suspend fun extractRangePreviewFrames(
        cardItemId: String,
        video: CloudItem,
        stream: VideoStreamSource
    ) {
        val frames = repository.extractCardPreviewFrames(video, stream) { partialFrames ->
            _uiState.update { s ->
                if (s.cardPreview?.itemId != cardItemId) s
                else s.copy(
                    cardPreview = s.cardPreview.copy(
                        isLoading = false,
                        hlsStream = null,
                        framePaths = partialFrames
                    )
                )
            }
        }
        repository.getLocalCoverPath(video.coverCacheKey)?.let { savedCover ->
            val folderId = cardItemId.takeIf { it != video.id }
            applyExtractedCover(video = video, savedPath = savedCover, folderId = folderId)
            refreshCoverCacheStats()
        }
        if (frames.isEmpty()) {
            stopCardPreview()
            _uiState.update { it.copy(toastMessage = "暂无法提取该视频预览帧") }
        } else {
            _uiState.update { s ->
                if (s.cardPreview?.itemId != cardItemId) s
                else s.copy(
                    cardPreview = s.cardPreview.copy(
                        isLoading = false,
                        framePaths = frames
                    )
                )
            }
        }
    }

    fun stopCardPreview(resumeAutoCover: Boolean = true) {
        cardPreviewJob?.cancel()
        cardPreviewJob = null
        isPausedForPreview = false
        if (_uiState.value.cardPreview != null) {
            _uiState.update { it.copy(cardPreview = null) }
        }
        if (resumeAutoCover) {
            scheduleAutoCoverExtraction()
        }
    }

    fun refreshCurrentFolder(scrollToTop: Boolean = false) {
        val state = _uiState.value
        val trimmedQuery = state.searchQuery.trim()
        when {
            trimmedQuery.isNotEmpty() -> {
                searchDebounceJob?.cancel()
                executeRemoteSearch(query = trimmedQuery)
            }
            state.itemFilter == BrowserItemFilter.VIDEOS -> {
                loadRecursiveVideos(cid = state.currentCid)
            }
            else -> {
                loadFolder(
                    cid = state.currentCid,
                    forceRemote = true,
                    targetScroll = if (scrollToTop) 0 to 0 else null
                )
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMore) return

        val cid = state.currentCid
        val trimmedQuery = state.searchQuery.trim()
        val isSearch = state.isRemoteSearchActive && trimmedQuery.isNotEmpty()
        val isRecursiveVideo = !isSearch && state.isRecursiveVideoActive
        val videosOnlySearch = state.itemFilter == BrowserItemFilter.VIDEOS

        loadMoreJob?.cancel()
        loadMoreJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true, errorMessage = null) }
            try {
                var mergedRaw = _uiState.value.rawItems
                val initialVisibleCount = _uiState.value.visibleItems.size
                var hasMore = _uiState.value.hasMore
                var totalCount = _uiState.value.totalCount
                var extraAutoFills = 0

                while (hasMore) {
                    val page = when {
                        isSearch -> repository.searchCloudItems(
                            cid = cid,
                            query = trimmedQuery,
                            offset = currentOffset,
                            limit = pageSize,
                            order = state.settings.sortOrder,
                            asc = state.settings.sortAscending,
                            videosOnly = videosOnlySearch
                        )
                        isRecursiveVideo -> repository.fetchRecursiveVideoPage(
                            cid = cid,
                            offset = currentOffset,
                            limit = pageSize,
                            order = state.settings.sortOrder,
                            asc = state.settings.sortAscending
                        )
                        else -> repository.fetchFolderPage(
                            cid = cid,
                            offset = currentOffset,
                            limit = pageSize,
                            order = state.settings.sortOrder,
                            asc = state.settings.sortAscending
                        )
                    }
                    currentOffset += page.items.size
                    mergedRaw = (mergedRaw + page.items).distinctBy { it.id }
                    hasMore = page.hasMore && page.items.isNotEmpty()
                    totalCount = page.totalCount

                    val processed = processItemsForCurrentMode(
                        rawItems = mergedRaw,
                        settings = _uiState.value.settings,
                        isRecursiveVideo = isRecursiveVideo
                    )
                    val newVisibleCount = _uiState.value.copy(
                        rawItems = mergedRaw,
                        displayItems = processed
                    ).visibleItems.size

                    _uiState.update { s ->
                        s.copy(
                            rawItems = mergedRaw,
                            displayItems = processed,
                            hasMore = hasMore,
                            totalCount = totalCount
                        )
                    }

                    if (!isSearch && !isRecursiveVideo) {
                        savedFolderPaging = SavedFolderPaging(cid, currentOffset, totalCount, hasMore)
                    }

                    // If BT filtering removed every item from this recursive/search page,
                    // auto-fill up to MAX_EMPTY_PAGE_FILLS additional pages so scroll never stalls.
                    val addedVisible = newVisibleCount - initialVisibleCount
                    if ((isSearch || isRecursiveVideo) &&
                        addedVisible == 0 &&
                        hasMore &&
                        extraAutoFills < MAX_EMPTY_PAGE_FILLS
                    ) {
                        extraAutoFills++
                        continue
                    }
                    break
                }

                _uiState.update { it.copy(isLoadingMore = false) }
                scheduleAutoCoverExtraction()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleError(e, isLoadMore = true)
            }
        }
    }

    private fun restoreActiveNonSearchMode() {
        val state = _uiState.value
        if (state.itemFilter == BrowserItemFilter.VIDEOS) {
            loadRecursiveVideos(cid = state.currentCid)
        } else {
            val targetScroll = if (state.itemFilter == BrowserItemFilter.ALL) {
                savedFolderScrolls[state.currentCid] ?: (0 to 0)
            } else {
                0 to 0
            }
            loadFolder(cid = state.currentCid, forceRemote = false, targetScroll = targetScroll)
        }
    }

    private fun loadFolder(
        cid: String,
        forceRemote: Boolean,
        targetScroll: Pair<Int, Int>? = null
    ) {
        loadJob?.cancel()
        loadMoreJob?.cancel()
        stopCoverJobs()
        val restoredPaging = savedFolderPaging?.takeIf { !forceRemote && it.cid == cid }
        currentOffset = restoredPaging?.offset ?: 0

        loadJob = viewModelScope.launch {
            val snapshot = repository.getCachedFolderSnapshot(cid)
            val cached = snapshot?.items.orEmpty()
            val settings = _uiState.value.settings
            val sortMismatch = snapshot != null && (
                (snapshot.sortOrder != null && snapshot.sortOrder != settings.sortOrder) ||
                    (snapshot.sortAscending != null && snapshot.sortAscending != settings.sortAscending)
                )
            val shouldFetchRemote = forceRemote || cached.isEmpty() || sortMismatch

            if (cached.isNotEmpty()) {
                val processed = processItemsForCurrentMode(cached, settings, isRecursiveVideo = false)
                val effectiveOffset = restoredPaging?.offset ?: snapshot?.fetchedOffset ?: cached.size
                val effectiveTotal = restoredPaging?.totalCount ?: snapshot?.totalCount ?: cached.size
                val effectiveHasMore = restoredPaging?.hasMore ?: snapshot?.hasMore ?: false
                currentOffset = effectiveOffset
                if (!sortMismatch) {
                    savedFolderPaging = SavedFolderPaging(cid, effectiveOffset, effectiveTotal, effectiveHasMore)
                }
                _uiState.update {
                    it.copy(
                        rawItems = cached,
                        displayItems = processed,
                        isRemoteSearchActive = false,
                        isRecursiveVideoActive = false,
                        totalCount = effectiveTotal,
                        hasMore = effectiveHasMore,
                        isLoading = shouldFetchRemote,
                        isLoadingMore = false,
                        errorMessage = null,
                        pendingScroll = if (!shouldFetchRemote && targetScroll != null) {
                            createScrollRequest(targetScroll.first, targetScroll.second)
                        } else {
                            it.pendingScroll
                        }
                    )
                }
                resolveSubfolderSingleCovers(cached, settings)
                if (!shouldFetchRemote) {
                    scheduleAutoCoverExtraction()
                }
            } else {
                _uiState.update {
                    it.copy(
                        rawItems = emptyList(),
                        displayItems = emptyList(),
                        isRemoteSearchActive = false,
                        isRecursiveVideoActive = false,
                        totalCount = 0,
                        hasMore = false,
                        isLoading = true,
                        isLoadingMore = false,
                        errorMessage = null
                    )
                }
            }

            if (shouldFetchRemote) {
                fetchRemoteFirstPage(cid, targetScroll = if (sortMismatch) 0 to 0 else targetScroll)
            }
        }
    }

    private suspend fun fetchRemoteFirstPage(
        cid: String,
        targetScroll: Pair<Int, Int>? = null
    ) {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        try {
            val settings = _uiState.value.settings
            val page = repository.fetchFolderPage(
                cid = cid,
                offset = 0,
                limit = pageSize,
                order = settings.sortOrder,
                asc = settings.sortAscending
            )
            currentOffset = page.items.size
            savedFolderPaging = SavedFolderPaging(cid, currentOffset, page.totalCount, page.hasMore)
            _uiState.update { s ->
                s.copy(
                    rawItems = page.items,
                    displayItems = processItemsForCurrentMode(page.items, s.settings, isRecursiveVideo = false),
                    isRemoteSearchActive = false,
                    isRecursiveVideoActive = false,
                    totalCount = page.totalCount,
                    hasMore = page.hasMore,
                    isLoading = false,
                    errorMessage = null,
                    pendingScroll = targetScroll?.let { createScrollRequest(it.first, it.second) } ?: s.pendingScroll
                )
            }
            resolveSubfolderSingleCovers(page.items, settings)
            scheduleAutoCoverExtraction()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleError(e, isLoadMore = false)
        }
    }

    private fun loadRecursiveVideos(cid: String) {
        loadJob?.cancel()
        loadMoreJob?.cancel()
        stopCoverJobs()
        currentOffset = 0

        loadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    rawItems = emptyList(),
                    displayItems = emptyList(),
                    isRemoteSearchActive = false,
                    isRecursiveVideoActive = true,
                    totalCount = 0,
                    hasMore = false,
                    isLoading = true,
                    isLoadingMore = false,
                    errorMessage = null
                )
            }
            try {
                val settings = _uiState.value.settings
                var accumulated = emptyList<CloudItem>()
                var hasMore = true
                var totalCount = 0
                var extraFills = 0

                while (hasMore) {
                    val page = repository.fetchRecursiveVideoPage(
                        cid = cid,
                        offset = currentOffset,
                        limit = pageSize,
                        order = settings.sortOrder,
                        asc = settings.sortAscending
                    )
                    currentOffset += page.items.size
                    accumulated = (accumulated + page.items).distinctBy { it.id }
                    hasMore = page.hasMore && page.items.isNotEmpty()
                    totalCount = page.totalCount

                    val processed = processItemsForCurrentMode(accumulated, _uiState.value.settings, isRecursiveVideo = true)
                    if (processed.isNotEmpty() || !hasMore || extraFills >= MAX_EMPTY_PAGE_FILLS) {
                        _uiState.update { s ->
                            s.copy(
                                rawItems = accumulated,
                                displayItems = processed,
                                isRemoteSearchActive = false,
                                isRecursiveVideoActive = true,
                                totalCount = totalCount,
                                hasMore = hasMore,
                                isLoading = false,
                                errorMessage = null,
                                pendingScroll = createScrollRequest(0, 0)
                            )
                        }
                        break
                    }
                    extraFills++
                }
                scheduleAutoCoverExtraction()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleError(e, isLoadMore = false)
            }
        }
    }

    private fun executeRemoteSearch(query: String) {
        loadJob?.cancel()
        loadMoreJob?.cancel()
        stopCoverJobs()
        currentOffset = 0

        val cid = _uiState.value.currentCid
        val videosOnly = _uiState.value.itemFilter == BrowserItemFilter.VIDEOS
        lastSearchVideosOnly = videosOnly

        loadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    rawItems = emptyList(),
                    displayItems = emptyList(),
                    isRemoteSearchActive = true,
                    isRecursiveVideoActive = false,
                    totalCount = 0,
                    hasMore = false,
                    isLoading = true,
                    isLoadingMore = false,
                    errorMessage = null
                )
            }
            try {
                val settings = _uiState.value.settings
                var accumulated = emptyList<CloudItem>()
                var hasMore = true
                var totalCount = 0
                var extraFills = 0

                while (hasMore) {
                    val page = repository.searchCloudItems(
                        cid = cid,
                        query = query,
                        offset = currentOffset,
                        limit = pageSize,
                        order = settings.sortOrder,
                        asc = settings.sortAscending,
                        videosOnly = videosOnly
                    )
                    currentOffset += page.items.size
                    accumulated = (accumulated + page.items).distinctBy { it.id }
                    hasMore = page.hasMore && page.items.isNotEmpty()
                    totalCount = page.totalCount

                    val processed = processItemsForCurrentMode(
                        rawItems = accumulated,
                        settings = _uiState.value.settings,
                        isRecursiveVideo = videosOnly
                    )
                    val visibleCount = _uiState.value.copy(
                        rawItems = accumulated,
                        displayItems = processed,
                        isRemoteSearchActive = true
                    ).visibleItems.size

                    if (visibleCount > 0 || !hasMore || extraFills >= MAX_EMPTY_PAGE_FILLS) {
                        _uiState.update { s ->
                            s.copy(
                                rawItems = accumulated,
                                displayItems = processed,
                                isRemoteSearchActive = true,
                                isRecursiveVideoActive = false,
                                totalCount = totalCount,
                                hasMore = hasMore,
                                isLoading = false,
                                errorMessage = null,
                                pendingScroll = createScrollRequest(0, 0)
                            )
                        }
                        break
                    }
                    extraFills++
                }
                scheduleAutoCoverExtraction()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleError(e, isLoadMore = false)
            }
        }
    }

    /**
     * Checks local Room cache (zero extra 115 API calls!) to see if any subfolder contains
     * a single main BT video, surfacing its local cover directly on the folder card.
     */
    private fun resolveSubfolderSingleCovers(items: List<CloudItem>, settings: UserSettings) {
        resolveFolderCoversJob?.cancel()
        resolveFolderCoversJob = viewModelScope.launch {
            val dirs = items.filter { it.isDirectory }
            val coverMap = mutableMapOf<String, CloudItem>()
            for (dir in dirs) {
                val children = repository.getCachedFolderItems(dir.id)
                if (children.isNotEmpty()) {
                    BtFolderProcessor.findSingleMainVideo(children, settings)?.let { singleVideo ->
                        coverMap[dir.id] = singleVideo
                    }
                }
            }
            if (coverMap.isNotEmpty()) {
                _uiState.update { it.copy(folderCoverMap = it.folderCoverMap + coverMap) }
                scheduleAutoCoverExtraction()
            }
        }
    }

    /**
     * Viewport-priority, strictly serial, rate-limited automatic local video frame extractor.
     * - Only targets videos currently visible on screen (or known single-video folders already cached)
     * - Waits for scroll to settle so flings don't waste downurl requests
     * - Sleeps [autoCoverCooldownMs] between extractions to avoid 115 rate limiting
     * - Trips a circuit breaker immediately on RiskControlRequired (911) or AuthExpired
     */
    private fun scheduleAutoCoverExtraction() {
        val state = _uiState.value
        if (isPausedForPlayback ||
            isPausedForPreview ||
            !state.settings.autoExtractCovers ||
            state.isPrefetchingFolderCovers ||
            autoCoverPausedByRiskControl
        ) {
            return
        }
        if (autoCoverJob?.isActive == true) return
        if (findNextAutoCoverTarget() == null) return

        autoCoverJob = viewModelScope.launch {
            try {
                if (autoCoverSettleDelayMs > 0L) {
                    delay(autoCoverSettleDelayMs)
                }
                while (isActive) {
                    val current = _uiState.value
                    if (isPausedForPlayback ||
                        isPausedForPreview ||
                        !current.settings.autoExtractCovers ||
                        current.isPrefetchingFolderCovers ||
                        autoCoverPausedByRiskControl
                    ) {
                        break
                    }
                    val target = findNextAutoCoverTarget() ?: break
                    _uiState.update { it.copy(isAutoExtractingCover = true) }

                    val hadLocalBefore = repository.getLocalCoverPath(target.video.coverCacheKey) != null
                    val savedPath = try {
                        repository.generateVideoCover(target.video)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Pan115Exception.RiskControlRequired) {
                        autoCoverPausedByRiskControl = true
                        handleError(e, isLoadMore = false)
                        break
                    } catch (e: Pan115Exception.AuthExpired) {
                        autoCoverPausedByRiskControl = true
                        handleError(e, isLoadMore = false)
                        break
                    } catch (_: Exception) {
                        null
                    }

                    if (savedPath != null) {
                        applyExtractedCover(
                            video = target.video,
                            savedPath = savedPath,
                            folderId = target.folderId
                        )
                        refreshCoverCacheStats()
                    } else {
                        failedCoverKeys += target.video.coverCacheKey
                    }

                    if (!hadLocalBefore && autoCoverCooldownMs > 0L && findNextAutoCoverTarget() != null) {
                        delay(autoCoverCooldownMs)
                    }
                }
            } finally {
                _uiState.update { it.copy(isAutoExtractingCover = false) }
            }
        }
    }

    private data class CoverExtractionTarget(
        val video: CloudItem,
        val folderId: String? = null
    )

    private fun findNextAutoCoverTarget(): CoverExtractionTarget? {
        val state = _uiState.value
        val byId = state.displayItems.associateBy { it.id }
        val candidateIds = if (latestVisibleIds.isNotEmpty()) {
            latestVisibleIds
        } else {
            state.visibleItems.take(DEFAULT_INITIAL_VIEWPORT_FALLBACK).map { it.id }
        }

        for (id in candidateIds) {
            val item = byId[id] ?: continue
            if (!item.isDirectory &&
                item.isVideo &&
                item.pickCode.isNotBlank() &&
                item.localCoverPath.isNullOrBlank() &&
                item.coverCacheKey !in failedCoverKeys
            ) {
                return CoverExtractionTarget(video = item)
            }
            if (item.isDirectory) {
                val singleVideo = state.folderCoverMap[item.id]
                if (singleVideo != null &&
                    singleVideo.pickCode.isNotBlank() &&
                    singleVideo.localCoverPath.isNullOrBlank() &&
                    singleVideo.coverCacheKey !in failedCoverKeys
                ) {
                    return CoverExtractionTarget(video = singleVideo, folderId = item.id)
                }
            }
        }
        return null
    }

    private fun applyExtractedCover(video: CloudItem, savedPath: String, folderId: String? = null) {
        _uiState.update { s ->
            val updatedRaw = s.rawItems.map { raw ->
                if (raw.id == video.id || raw.coverCacheKey == video.coverCacheKey) {
                    raw.copy(localCoverPath = savedPath)
                } else {
                    raw
                }
            }
            val updatedFolderMap = buildMap {
                s.folderCoverMap.forEach { (dirId, mappedVideo) ->
                    if (dirId == folderId || mappedVideo.coverCacheKey == video.coverCacheKey) {
                        put(dirId, mappedVideo.copy(localCoverPath = savedPath))
                    } else {
                        put(dirId, mappedVideo)
                    }
                }
                if (folderId != null && !containsKey(folderId)) {
                    put(folderId, video.copy(localCoverPath = savedPath))
                }
            }
            s.copy(
                rawItems = updatedRaw,
                displayItems = processItemsForCurrentMode(updatedRaw, s.settings, s.isRecursiveVideoActive),
                folderCoverMap = updatedFolderMap
            )
        }
    }

    /**
     * Manual batch action: extracts local keyframe covers for all uncached videos and
     * single-video BT subfolders in the current view (strictly serial, rate-limited, cancellable,
     * no hard 8-item ceiling).
     */
    fun prefetchSubfolderCovers(maxItems: Int = Int.MAX_VALUE) {
        if (_uiState.value.isPrefetchingFolderCovers) {
            folderCoverPrefetchJob?.cancel()
            _uiState.update {
                it.copy(
                    isPrefetchingFolderCovers = false,
                    folderCoverProgress = null,
                    toastMessage = "已停止封面提取"
                )
            }
            scheduleAutoCoverExtraction()
            return
        }

        stopAutoCoverExtraction()
        autoCoverPausedByRiskControl = false
        failedCoverKeys.clear()

        val state = _uiState.value
        val candidateVideos = state.visibleItems
            .filter { !it.isDirectory && it.isVideo && it.pickCode.isNotBlank() && it.localCoverPath.isNullOrBlank() }
            .take(maxItems)
        val remainingBudget = (maxItems - candidateVideos.size).coerceAtLeast(0)
        val candidateDirs = state.visibleItems
            .filter { dir ->
                dir.isDirectory && (state.folderCoverMap[dir.id]?.localCoverPath.isNullOrBlank())
            }
            .take(remainingBudget)

        val totalWork = candidateVideos.size + candidateDirs.size
        if (totalWork == 0) {
            _uiState.update { it.copy(toastMessage = "当前列表已有本地封面缓存") }
            return
        }

        folderCoverPrefetchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isPrefetchingFolderCovers = true,
                    folderCoverProgress = "正在提取视频封面 0/$totalWork"
                )
            }
            var completed = 0
            var abortedByError = false

            for ((index, video) in candidateVideos.withIndex()) {
                val hadLocalBefore = repository.getLocalCoverPath(video.coverCacheKey) != null
                try {
                    val savedPath = repository.generateVideoCover(video)
                    if (savedPath != null) {
                        applyExtractedCover(video = video, savedPath = savedPath)
                    } else {
                        failedCoverKeys += video.coverCacheKey
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Pan115Exception.RiskControlRequired) {
                    autoCoverPausedByRiskControl = true
                    abortedByError = true
                    handleError(e, isLoadMore = false)
                    break
                } catch (e: Pan115Exception.AuthExpired) {
                    autoCoverPausedByRiskControl = true
                    abortedByError = true
                    handleError(e, isLoadMore = false)
                    break
                } catch (_: Exception) {
                    failedCoverKeys += video.coverCacheKey
                }
                completed++
                _uiState.update { it.copy(folderCoverProgress = "正在提取视频封面 $completed/$totalWork") }
                if (!hadLocalBefore && manualCoverCooldownMs > 0L && (index < candidateVideos.lastIndex || candidateDirs.isNotEmpty())) {
                    delay(manualCoverCooldownMs)
                }
            }

            if (!abortedByError) {
                for ((index, dir) in candidateDirs.withIndex()) {
                    try {
                        val cached = repository.getCachedFolderItems(dir.id)
                        val children = if (cached.isNotEmpty()) {
                            cached
                        } else {
                            repository.fetchFolderPage(cid = dir.id, offset = 0, limit = 30).items
                        }
                        val singleVideo = BtFolderProcessor.findSingleMainVideo(children, _uiState.value.settings)
                        if (singleVideo != null) {
                            val hadLocalBefore = repository.getLocalCoverPath(singleVideo.coverCacheKey) != null
                            val savedPath = repository.generateVideoCover(singleVideo)
                            val finalVideo: CloudItem = if (savedPath != null) {
                                singleVideo.copy(localCoverPath = savedPath)
                            } else {
                                failedCoverKeys += singleVideo.coverCacheKey
                                singleVideo
                            }
                            _uiState.update { s ->
                                s.copy(
                                    folderCoverMap = buildMap {
                                        putAll(s.folderCoverMap)
                                        put(dir.id, finalVideo)
                                    }
                                )
                            }
                            if (!hadLocalBefore && manualCoverCooldownMs > 0L && index < candidateDirs.lastIndex) {
                                delay(manualCoverCooldownMs)
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Pan115Exception.RiskControlRequired) {
                        autoCoverPausedByRiskControl = true
                        abortedByError = true
                        handleError(e, isLoadMore = false)
                        break
                    } catch (e: Pan115Exception.AuthExpired) {
                        autoCoverPausedByRiskControl = true
                        abortedByError = true
                        handleError(e, isLoadMore = false)
                        break
                    } catch (_: Exception) {
                    }
                    completed++
                    _uiState.update { it.copy(folderCoverProgress = "正在提取视频封面 $completed/$totalWork") }
                }
            }

            refreshCoverCacheStats()
            _uiState.update {
                it.copy(
                    isPrefetchingFolderCovers = false,
                    folderCoverProgress = null,
                    toastMessage = if (abortedByError) it.toastMessage else "封面提取完成（$completed 项）"
                )
            }
            if (!abortedByError) {
                scheduleAutoCoverExtraction()
            }
        }
    }

    fun reloadLocalStateAfterPlayback() {
        isPausedForPlayback = false
        val state = _uiState.value
        val cid = state.currentCid
        refreshCoverCacheStats()
        viewModelScope.launch {
            if (state.rawItems.isNotEmpty()) {
                val refreshedRaw = repository.refreshItemsLocalState(state.rawItems)
                val refreshedFolderCovers = if (state.folderCoverMap.isNotEmpty()) {
                    val refreshedValues = repository.refreshItemsLocalState(state.folderCoverMap.values.toList())
                        .associateBy { it.id }
                    state.folderCoverMap.mapValues { (_, video) ->
                        refreshedValues[video.id] ?: video
                    }
                } else {
                    state.folderCoverMap
                }
                _uiState.update { s ->
                    if (s.currentCid != cid ||
                        s.isRemoteSearchActive != state.isRemoteSearchActive ||
                        s.isRecursiveVideoActive != state.isRecursiveVideoActive
                    ) {
                        s
                    } else {
                        s.copy(
                            rawItems = refreshedRaw,
                            displayItems = processItemsForCurrentMode(refreshedRaw, s.settings, s.isRecursiveVideoActive),
                            folderCoverMap = refreshedFolderCovers
                        )
                    }
                }
                if (!state.isRemoteSearchActive && !state.isRecursiveVideoActive) {
                    resolveSubfolderSingleCovers(refreshedRaw, _uiState.value.settings)
                }
                scheduleAutoCoverExtraction()
                return@launch
            }
            if (!state.isRemoteSearchActive && !state.isRecursiveVideoActive) {
                val cached = repository.getCachedFolderItems(cid)
                if (cached.isNotEmpty()) {
                    _uiState.update { s ->
                        s.copy(
                            rawItems = cached,
                            displayItems = processItemsForCurrentMode(cached, s.settings, isRecursiveVideo = false)
                        )
                    }
                    resolveSubfolderSingleCovers(cached, _uiState.value.settings)
                    scheduleAutoCoverExtraction()
                }
            }
        }
    }

    fun dismissRiskControl() {
        _uiState.update { it.copy(riskControlUrl = null) }
    }

    fun retryAfterRiskControl() {
        autoCoverPausedByRiskControl = false
        _uiState.update { it.copy(riskControlUrl = null) }
        refreshCurrentFolder()
    }

    /**
     * Cycles layout view modes: 2-column grid -> 3-column compact -> 1-column detail list -> 2-column grid.
     */
    fun cycleGridColumns() {
        viewModelScope.launch {
            repository.updateSettings { s ->
                val next = when (s.gridColumns) {
                    2 -> 3
                    3 -> 1
                    else -> 2
                }
                s.copy(gridColumns = next)
            }
        }
    }

    fun setGridColumns(columns: Int) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(gridColumns = columns.coerceIn(1, 3)) }
        }
    }

    fun updateFilterNonVideo(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(filterNonVideoFiles = enabled) }
        }
    }

    fun updateMinVideoSizeMb(mb: Int) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(minVideoSizeMb = mb) }
        }
    }

    fun updateUseFolderImageCover(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(useFolderImageAsCover = enabled) }
        }
    }

    fun updateAutoExtractCovers(enabled: Boolean) {
        if (enabled) {
            autoCoverPausedByRiskControl = false
        }
        viewModelScope.launch {
            repository.updateSettings { it.copy(autoExtractCovers = enabled) }
        }
    }

    fun updatePreferOriginal(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(preferOriginalQuality = enabled) }
        }
    }

    fun updateLongPressBoostSpeed(speed: Float) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(longPressBoostSpeed = speed) }
        }
    }

    fun updateSort(order: FileSortOrder, ascending: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(sortOrder = order, sortAscending = ascending) }
        }
    }

    fun toggleSortDirection() {
        val s = _uiState.value.settings
        updateSort(s.sortOrder, !s.sortAscending)
    }

    fun clearCoverCache() {
        stopCardPreview(resumeAutoCover = false)
        stopCoverJobs()
        failedCoverKeys.clear()
        repository.clearCoverCache()
        refreshCoverCacheStats()
        _uiState.update { state ->
            val clearedRaw = state.rawItems.map { item ->
                if (item.isDirectory) item else item.copy(localCoverPath = null)
            }
            val clearedFolderMap = state.folderCoverMap.mapValues { (_, video) ->
                video.copy(localCoverPath = null)
            }
            state.copy(
                rawItems = clearedRaw,
                displayItems = processItemsForCurrentMode(clearedRaw, state.settings, state.isRecursiveVideoActive),
                folderCoverMap = clearedFolderMap,
                toastMessage = "已清理本地封面缓存"
            )
        }
    }

    fun logout(onDone: () -> Unit) {
        cancelTransientJobs()
        viewModelScope.launch {
            repository.logout()
            onDone()
        }
    }

    private fun processItemsForCurrentMode(
        rawItems: List<CloudItem>,
        settings: UserSettings,
        isRecursiveVideo: Boolean
    ): List<CloudItem> {
        val effectiveSettings = if (isRecursiveVideo) {
            settings.copy(filterNonVideoFiles = true)
        } else {
            settings
        }
        return BtFolderProcessor.processFolderItems(rawItems, effectiveSettings)
    }

    private fun cancelTransientJobs() {
        stopCardPreview(resumeAutoCover = false)
        searchDebounceJob?.cancel()
        loadJob?.cancel()
        loadMoreJob?.cancel()
        resolveFolderCoversJob?.cancel()
        stopCoverJobs()
    }

    private fun stopCoverJobs() {
        folderCoverPrefetchJob?.cancel()
        stopAutoCoverExtraction()
        _uiState.update {
            it.copy(
                isPrefetchingFolderCovers = false,
                folderCoverProgress = null
            )
        }
    }

    private fun stopAutoCoverExtraction() {
        autoCoverJob?.cancel()
        autoCoverJob = null
        _uiState.update { it.copy(isAutoExtractingCover = false) }
    }

    private fun handleError(e: Throwable, isLoadMore: Boolean) {
        when (e) {
            is Pan115Exception.AuthExpired -> {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        authExpired = true,
                        errorMessage = e.message
                    )
                }
            }
            is Pan115Exception.RiskControlRequired -> {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        riskControlUrl = e.verifyUrl,
                        errorMessage = e.message
                    )
                }
            }
            else -> {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = if (isLoadMore) "加载更多失败：${e.message}" else (e.message ?: "加载失败")
                    )
                }
            }
        }
    }

    class Factory(private val repository: BrowserDataSource) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            BrowserViewModel(repository) as T
    }

    companion object {
        const val DEFAULT_PAGE_SIZE = 100
        const val DEFAULT_SEARCH_DEBOUNCE_MS = 450L
        const val DEFAULT_AUTO_COVER_SETTLE_MS = 350L
        const val DEFAULT_AUTO_COVER_COOLDOWN_MS = 1600L
        const val DEFAULT_MANUAL_COVER_COOLDOWN_MS = 1200L
        const val MAX_EMPTY_PAGE_FILLS = 2
        const val DEFAULT_INITIAL_VIEWPORT_FALLBACK = 6
    }
}
