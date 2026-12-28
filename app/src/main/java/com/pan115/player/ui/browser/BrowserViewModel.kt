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
import com.pan115.player.data.repository.Pan115Repository
import com.pan115.player.domain.BtFolderProcessor
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

data class BreadcrumbEntry(
    val cid: String,
    val name: String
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
    val itemFilter: BrowserItemFilter = BrowserItemFilter.ALL,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isPrefetchingFolderCovers: Boolean = false,
    val folderCoverProgress: String? = null,
    val hasMore: Boolean = false,
    val totalCount: Int = 0,
    val errorMessage: String? = null,
    val toastMessage: String? = null,
    val coverCacheCount: Int = 0,
    val coverCacheBytes: Long = 0L,
    val riskControlUrl: String? = null,
    val authExpired: Boolean = false,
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
                    BrowserItemFilter.VIDEOS -> !item.isDirectory
                    BrowserItemFilter.FOLDERS -> item.isDirectory
                }
                val matchesQuery = q.isEmpty() || item.name.contains(q, ignoreCase = true)
                matchesType && matchesQuery
            }
        }
}

class BrowserViewModel(
    private val repository: Pan115Repository
) : ViewModel() {

    private val _uiState = MutableStateFlow(BrowserUiState())
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    val credential: StateFlow<Pan115Credential> = repository.cachedCredential

    val recentHistory: StateFlow<List<PlaybackHistoryEntity>> = repository.recentHistoryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var currentOffset = 0
    private var loadJob: Job? = null
    private var coverCacheJob: Job? = null
    private var folderCoverPrefetchJob: Job? = null
    private val coverDownloadSemaphore = Semaphore(2)

    init {
        refreshCoverCacheStats()
        viewModelScope.launch {
            repository.settingsFlow.collect { newSettings ->
                val prevOrder = _uiState.value.settings.sortOrder
                val prevAsc = _uiState.value.settings.sortAscending
                _uiState.update { state ->
                    state.copy(
                        settings = newSettings,
                        displayItems = BtFolderProcessor.processFolderItems(state.rawItems, newSettings)
                    )
                }
                if (prevOrder != newSettings.sortOrder || prevAsc != newSettings.sortAscending) {
                    refreshCurrentFolder()
                }
            }
        }
        loadFolder(cid = "0", forceRemote = false)
    }

    fun openFolder(folder: CloudItem) {
        if (!folder.isDirectory) return
        _uiState.update { state ->
            state.copy(
                breadcrumbs = state.breadcrumbs + BreadcrumbEntry(folder.id, folder.name),
                searchQuery = "",
                itemFilter = BrowserItemFilter.ALL
            )
        }
        loadFolder(cid = folder.id, forceRemote = false)
    }

    fun navigateToBreadcrumb(index: Int) {
        val current = _uiState.value.breadcrumbs
        if (index !in current.indices || index == current.lastIndex) return
        val trimmed = current.subList(0, index + 1)
        _uiState.update {
            it.copy(
                breadcrumbs = trimmed,
                searchQuery = "",
                itemFilter = BrowserItemFilter.ALL
            )
        }
        loadFolder(cid = trimmed.last().cid, forceRemote = false)
    }

    fun navigateUp(): Boolean {
        val current = _uiState.value.breadcrumbs
        if (current.size <= 1) return false
        navigateToBreadcrumb(current.lastIndex - 1)
        return true
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun updateItemFilter(filter: BrowserItemFilter) {
        _uiState.update { it.copy(itemFilter = filter) }
    }

    fun consumeToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun refreshCoverCacheStats() {
        val (count, bytes) = repository.getCoverCacheStats()
        _uiState.update { it.copy(coverCacheCount = count, coverCacheBytes = bytes) }
    }

    fun removeHistoryItem(pickCode: String) {
        viewModelScope.launch {
            repository.deletePlaybackHistory(pickCode)
            _uiState.update { it.copy(toastMessage = "已从继续观看移除") }
        }
    }

    fun refreshCurrentFolder() {
        loadFolder(cid = _uiState.value.currentCid, forceRemote = true)
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMore) return
        val cid = state.currentCid
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true, errorMessage = null) }
            try {
                val page = repository.fetchFolderPage(
                    cid = cid,
                    offset = currentOffset,
                    limit = 100,
                    order = state.settings.sortOrder,
                    asc = state.settings.sortAscending
                )
                currentOffset += page.items.size
                val mergedRaw = (_uiState.value.rawItems + page.items).distinctBy { it.id }
                _uiState.update { s ->
                    s.copy(
                        rawItems = mergedRaw,
                        displayItems = BtFolderProcessor.processFolderItems(mergedRaw, s.settings),
                        hasMore = page.hasMore,
                        totalCount = page.totalCount,
                        isLoadingMore = false
                    )
                }
                cacheVisibleCoversInBackground(page.items)
            } catch (e: Exception) {
                handleError(e, isLoadMore = true)
            }
        }
    }

    private fun loadFolder(cid: String, forceRemote: Boolean) {
        loadJob?.cancel()
        folderCoverPrefetchJob?.cancel()
        _uiState.update { it.copy(isPrefetchingFolderCovers = false, folderCoverProgress = null) }
        currentOffset = 0
        loadJob = viewModelScope.launch {
            val cached = repository.getCachedFolderItems(cid)
            if (cached.isNotEmpty()) {
                val settings = _uiState.value.settings
                _uiState.update {
                    it.copy(
                        rawItems = cached,
                        displayItems = BtFolderProcessor.processFolderItems(cached, settings),
                        isLoading = forceRemote,
                        errorMessage = null
                    )
                }
                resolveSubfolderSingleCovers(cached, settings)
            } else {
                _uiState.update {
                    it.copy(
                        rawItems = emptyList(),
                        displayItems = emptyList(),
                        isLoading = true,
                        errorMessage = null
                    )
                }
            }

            if (forceRemote || cached.isEmpty()) {
                fetchRemoteFirstPage(cid)
            }
        }
    }

    private suspend fun fetchRemoteFirstPage(cid: String) {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        try {
            val settings = _uiState.value.settings
            val page = repository.fetchFolderPage(
                cid = cid,
                offset = 0,
                limit = 100,
                order = settings.sortOrder,
                asc = settings.sortAscending
            )
            currentOffset = page.items.size
            _uiState.update { s ->
                s.copy(
                    rawItems = page.items,
                    displayItems = BtFolderProcessor.processFolderItems(page.items, s.settings),
                    totalCount = page.totalCount,
                    hasMore = page.hasMore,
                    isLoading = false,
                    errorMessage = null
                )
            }
            resolveSubfolderSingleCovers(page.items, settings)
            cacheVisibleCoversInBackground(page.items)
        } catch (e: Exception) {
            handleError(e, isLoadMore = false)
        }
    }

    /**
     * Checks local Room cache (zero extra 115 API calls!) to see if any subfolder contains
     * a single main BT video, surfacing its cover directly on the folder card.
     */
    private fun resolveSubfolderSingleCovers(items: List<CloudItem>, settings: UserSettings) {
        viewModelScope.launch {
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
            }
        }
    }

    /**
     * Downloads cloud thumbnails returned in the file list to permanent local disk cache
     * with low concurrency (2) so covers work offline even after 115 signed URLs expire.
     */
    private fun cacheVisibleCoversInBackground(items: List<CloudItem>) {
        coverCacheJob?.cancel()
        val toCache = items.filter { !it.isDirectory && it.localCoverPath.isNullOrBlank() && it.thumbUrl.isNotBlank() }
        if (toCache.isEmpty()) return
        coverCacheJob = viewModelScope.launch {
            toCache.forEach { item ->
                launch {
                    coverDownloadSemaphore.withPermit {
                        val savedPath = repository.cacheCoverFromUrl(item.coverCacheKey, item.thumbUrl)
                        if (savedPath != null) {
                            _uiState.update { state ->
                                val updatedRaw = state.rawItems.map { raw ->
                                    if (raw.id == item.id) raw.copy(localCoverPath = savedPath) else raw
                                }
                                state.copy(
                                    rawItems = updatedRaw,
                                    displayItems = BtFolderProcessor.processFolderItems(updatedRaw, state.settings)
                                )
                            }
                            refreshCoverCacheStats()
                        }
                    }
                }
            }
        }
    }

    /**
     * Gentle opt-in action: generates/caches real covers for uncached videos and single-video
     * BT subfolders in the current view (up to 8 at a time, strictly rate-limited, cancellable).
     */
    fun prefetchSubfolderCovers(maxItems: Int = 8) {
        if (_uiState.value.isPrefetchingFolderCovers) {
            folderCoverPrefetchJob?.cancel()
            _uiState.update {
                it.copy(
                    isPrefetchingFolderCovers = false,
                    folderCoverProgress = null,
                    toastMessage = "已停止封面生成"
                )
            }
            return
        }
        val state = _uiState.value
        val candidateVideos = state.displayItems
            .filter { !it.isDirectory && it.isVideo && it.localCoverPath.isNullOrBlank() }
            .take(maxItems)
        val remainingBudget = (maxItems - candidateVideos.size).coerceAtLeast(0)
        val candidateDirs = state.displayItems
            .filter { dir ->
                dir.isDirectory && (state.folderCoverMap[dir.id]?.localCoverPath.isNullOrBlank())
            }
            .take(remainingBudget)

        val totalWork = candidateVideos.size + candidateDirs.size
        if (totalWork == 0) {
            _uiState.update { it.copy(toastMessage = "当前列表已有封面缓存") }
            return
        }

        folderCoverPrefetchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isPrefetchingFolderCovers = true,
                    folderCoverProgress = "正在生成封面 0/$totalWork"
                )
            }
            var completed = 0

            for (video in candidateVideos) {
                try {
                    val savedPath = repository.generateVideoCover(video)
                    if (savedPath != null) {
                        _uiState.update { s ->
                            val updatedRaw = s.rawItems.map { raw ->
                                if (raw.id == video.id) raw.copy(localCoverPath = savedPath) else raw
                            }
                            s.copy(
                                rawItems = updatedRaw,
                                displayItems = BtFolderProcessor.processFolderItems(updatedRaw, s.settings)
                            )
                        }
                    }
                } catch (e: Pan115Exception.RiskControlRequired) {
                    handleError(e, isLoadMore = false)
                    break
                } catch (e: Pan115Exception.AuthExpired) {
                    handleError(e, isLoadMore = false)
                    break
                } catch (_: Exception) {
                }
                completed++
                _uiState.update { it.copy(folderCoverProgress = "正在生成封面 $completed/$totalWork") }
            }

            for (dir in candidateDirs) {
                try {
                    val cached = repository.getCachedFolderItems(dir.id)
                    val children = if (cached.isNotEmpty()) {
                        cached
                    } else {
                        repository.fetchFolderPage(cid = dir.id, offset = 0, limit = 30).items
                    }
                    val singleVideo = BtFolderProcessor.findSingleMainVideo(children, _uiState.value.settings)
                    if (singleVideo != null) {
                        val savedPath = repository.generateVideoCover(singleVideo)
                        val finalVideo: CloudItem = if (savedPath != null) {
                            singleVideo.copy(localCoverPath = savedPath)
                        } else {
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
                    }
                } catch (e: Pan115Exception.RiskControlRequired) {
                    handleError(e, isLoadMore = false)
                    break
                } catch (e: Pan115Exception.AuthExpired) {
                    handleError(e, isLoadMore = false)
                    break
                } catch (_: Exception) {
                }
                completed++
                _uiState.update { it.copy(folderCoverProgress = "正在生成封面 $completed/$totalWork") }
            }

            refreshCoverCacheStats()
            _uiState.update {
                it.copy(
                    isPrefetchingFolderCovers = false,
                    folderCoverProgress = null,
                    toastMessage = "封面处理完成（$completed 项）"
                )
            }
        }
    }

    fun reloadLocalStateAfterPlayback() {
        val cid = _uiState.value.currentCid
        refreshCoverCacheStats()
        viewModelScope.launch {
            val cached = repository.getCachedFolderItems(cid)
            if (cached.isNotEmpty()) {
                _uiState.update { state ->
                    state.copy(
                        rawItems = cached,
                        displayItems = BtFolderProcessor.processFolderItems(cached, state.settings)
                    )
                }
                resolveSubfolderSingleCovers(cached, _uiState.value.settings)
            }
        }
    }

    fun dismissRiskControl() {
        _uiState.update { it.copy(riskControlUrl = null) }
    }

    fun retryAfterRiskControl() {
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
        repository.clearCoverCache()
        refreshCoverCacheStats()
        _uiState.update { it.copy(toastMessage = "已清理本地封面缓存") }
        reloadLocalStateAfterPlayback()
    }

    fun logout(onDone: () -> Unit) {
        viewModelScope.launch {
            repository.logout()
            onDone()
        }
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

    class Factory(private val repository: Pan115Repository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            BrowserViewModel(repository) as T
    }
}
