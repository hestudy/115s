package com.pan115.player.ui.browser

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.pan115.player.data.local.PlaybackHistoryEntity
import com.pan115.player.data.model.CloudItem
import com.pan115.player.data.model.FileSortOrder
import com.pan115.player.data.model.LoginApp
import com.pan115.player.data.model.Pan115Credential
import com.pan115.player.data.model.UserSettings
import com.pan115.player.domain.BoostSpeedHelper
import com.pan115.player.domain.BtFolderProcessor
import com.pan115.player.ui.common.RiskControlWebDialog
import com.pan115.player.ui.theme.DangerRed
import com.pan115.player.ui.theme.EmeraldOk
import com.pan115.player.ui.theme.GlassFillDark
import com.pan115.player.ui.theme.GlassFillElevated
import com.pan115.player.ui.theme.GlassFillHud
import com.pan115.player.ui.theme.GlassFillSubtle
import com.pan115.player.ui.theme.IceCyan
import com.pan115.player.ui.theme.LiquidAuroraBackdrop
import com.pan115.player.ui.theme.LiquidGlassIconButton
import com.pan115.player.ui.theme.LiquidGlassPill
import com.pan115.player.ui.theme.LiquidGlassSurface
import com.pan115.player.ui.theme.LiquidGlassSwitch
import com.pan115.player.ui.theme.LiquidGlassToast
import com.pan115.player.ui.theme.MicroBadgeTextStyle
import com.pan115.player.ui.theme.SkyAccent
import com.pan115.player.ui.theme.TextPrimary
import com.pan115.player.ui.theme.TextSecondary
import com.pan115.player.ui.theme.TextTertiary
import com.pan115.player.ui.theme.VipAmber
import com.pan115.player.ui.update.UpdateUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import okhttp3.OkHttpClient
import java.io.File

@Composable
fun BrowserScreen(
    viewModel: BrowserViewModel,
    updateState: UpdateUiState = UpdateUiState(),
    gridState: LazyGridState = rememberLazyGridState(),
    mediaOkHttpClient: OkHttpClient? = null,
    onCheckForUpdate: () -> Unit = {},
    onPlayVideo: (CloudItem, List<CloudItem>) -> Unit,
    onPlayHistory: (PlaybackHistoryEntity) -> Unit,
    onRequireLogin: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val credential by viewModel.credential.collectAsState()
    val recentHistory by viewModel.recentHistory.collectAsState()

    LaunchedEffect(state.authExpired) {
        if (state.authExpired) {
            onRequireLogin()
        }
    }

    BrowserScreenContent(
        state = state,
        credential = credential,
        recentHistory = recentHistory,
        updateState = updateState,
        gridState = gridState,
        mediaOkHttpClient = mediaOkHttpClient,
        onNavigateUp = { viewModel.navigateUp() },
        onNavigateBreadcrumb = viewModel::navigateToBreadcrumb,
        onOpenFolder = viewModel::openFolder,
        onPlayVideo = { item ->
            viewModel.stopCardPreview(resumeAutoCover = false)
            val playablePlaylist = state.visibleItems.filter { !it.isDirectory && it.isVideo && it.pickCode.isNotBlank() }
            onPlayVideo(item, playablePlaylist)
        },
        onPlayHistory = { hist ->
            viewModel.stopCardPreview(resumeAutoCover = false)
            onPlayHistory(hist)
        },
        onStartCardPreview = viewModel::startCardPreview,
        onStopCardPreview = { viewModel.stopCardPreview() },
        onFallbackCardPreviewToKeyframes = viewModel::fallbackCardPreviewToKeyframes,
        onRemoveHistory = viewModel::removeHistoryItem,
        onClearPlaybackHistory = viewModel::clearPlaybackHistory,
        onRefresh = viewModel::refreshCurrentFolder,
        onLoadMore = viewModel::loadMore,
        onSearchQueryChange = viewModel::updateSearchQuery,
        onSubmitSearch = viewModel::submitSearch,
        onItemFilterChange = viewModel::updateItemFilter,
        onResetSearchAndFilter = viewModel::resetSearchAndFilter,
        onVisibleItemIdsChanged = viewModel::updateVisibleItemIds,
        onScrollPositionChanged = viewModel::updateScrollPosition,
        onConsumePendingScroll = viewModel::consumePendingScroll,
        onPrefetchCovers = { viewModel.prefetchSubfolderCovers() },
        onCycleViewMode = viewModel::cycleGridColumns,
        onSetViewMode = viewModel::setGridColumns,
        onToggleFilterNonVideo = viewModel::updateFilterNonVideo,
        onSelectMinSizeMb = viewModel::updateMinVideoSizeMb,
        onToggleAutoExtractCovers = viewModel::updateAutoExtractCovers,
        onTogglePreferOriginal = viewModel::updatePreferOriginal,
        onSelectLongPressSpeed = viewModel::updateLongPressBoostSpeed,
        onSelectSort = viewModel::updateSort,
        onToggleSortDirection = viewModel::toggleSortDirection,
        onCheckForUpdate = onCheckForUpdate,
        onClearCoverCache = viewModel::clearCoverCache,
        onRefreshCacheStats = viewModel::refreshCoverCacheStats,
        onConsumeToast = viewModel::consumeToast,
        onDismissRiskControl = viewModel::dismissRiskControl,
        onRetryRiskControl = viewModel::retryAfterRiskControl,
        onLogout = { viewModel.logout(onRequireLogin) }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreenContent(
    state: BrowserUiState,
    credential: Pan115Credential,
    recentHistory: List<PlaybackHistoryEntity>,
    updateState: UpdateUiState = UpdateUiState(),
    initialShowSettings: Boolean = false,
    gridState: LazyGridState = rememberLazyGridState(),
    mediaOkHttpClient: OkHttpClient? = null,
    onNavigateUp: () -> Unit,
    onNavigateBreadcrumb: (Int) -> Unit,
    onOpenFolder: (CloudItem) -> Unit,
    onPlayVideo: (CloudItem) -> Unit,
    onPlayHistory: (PlaybackHistoryEntity) -> Unit,
    onStartCardPreview: (String, CloudItem) -> Unit = { _, _ -> },
    onStopCardPreview: () -> Unit = {},
    onFallbackCardPreviewToKeyframes: () -> Unit = {},
    onRemoveHistory: (String) -> Unit,
    onClearPlaybackHistory: () -> Unit = {},
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit = {},
    onItemFilterChange: (BrowserItemFilter) -> Unit,
    onResetSearchAndFilter: (() -> Unit)? = null,
    onVisibleItemIdsChanged: (List<String>) -> Unit = {},
    onScrollPositionChanged: (Int, Int) -> Unit = { _, _ -> },
    onConsumePendingScroll: (Long) -> Unit = {},
    onPrefetchCovers: () -> Unit,
    onCycleViewMode: () -> Unit,
    onSetViewMode: (Int) -> Unit,
    onToggleFilterNonVideo: (Boolean) -> Unit,
    onSelectMinSizeMb: (Int) -> Unit,
    onToggleFolderImageCover: (Boolean) -> Unit = {},
    onToggleAutoExtractCovers: (Boolean) -> Unit = {},
    onTogglePreferOriginal: (Boolean) -> Unit,
    onSelectLongPressSpeed: (Float) -> Unit,
    onSelectSort: (FileSortOrder, Boolean) -> Unit,
    onToggleSortDirection: () -> Unit,
    onCheckForUpdate: () -> Unit,
    onClearCoverCache: () -> Unit,
    onRefreshCacheStats: () -> Unit,
    onConsumeToast: () -> Unit,
    onDismissRiskControl: () -> Unit,
    onRetryRiskControl: () -> Unit,
    onLogout: () -> Unit
) {
    var showSettingsSheet by remember { mutableStateOf(initialShowSettings) }
    var isSearchExpanded by remember {
        mutableStateOf(state.searchQuery.isNotEmpty() || state.isRemoteSearchActive)
    }
    var searchFocusRequestToken by remember { mutableStateOf(0) }
    var exitArmed by remember { mutableStateOf(false) }
    var localToastMessage by remember { mutableStateOf<String?>(null) }
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(searchFocusRequestToken) {
        if (searchFocusRequestToken > 0 && isSearchExpanded) {
            delay(80L)
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(updateState.dialogState) {
        if (updateState.dialogState != com.pan115.player.ui.update.UpdateDialogState.Hidden) {
            showSettingsSheet = false
        }
    }

    LaunchedEffect(state.toastMessage) {
        if (state.toastMessage != null) {
            delay(2200L)
            onConsumeToast()
        }
    }

    LaunchedEffect(localToastMessage) {
        if (localToastMessage != null) {
            delay(2000L)
            localToastMessage = null
        }
    }

    LaunchedEffect(exitArmed) {
        if (exitArmed) {
            delay(2000L)
            exitArmed = false
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val hasInAppBackAction = state.cardPreview != null ||
        isSearchExpanded ||
        state.searchQuery.isNotBlank() ||
        state.isRemoteSearchActive ||
        state.itemFilter != BrowserItemFilter.ALL ||
        !state.isAtRoot

    LaunchedEffect(hasInAppBackAction) {
        if (hasInAppBackAction) {
            exitArmed = false
        }
    }

    val latestOnStopCardPreview by rememberUpdatedState(onStopCardPreview)
    val latestHasCardPreview by rememberUpdatedState(state.cardPreview != null)

    // Stop active card preview automatically when scrolling or app goes to background
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (scrolling && latestHasCardPreview) {
                    latestOnStopCardPreview()
                }
            }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                latestOnStopCardPreview()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = hasInAppBackAction || !exitArmed) {
        when {
            state.cardPreview != null -> {
                onStopCardPreview()
            }
            isSearchExpanded || state.searchQuery.isNotBlank() || state.isRemoteSearchActive -> {
                isSearchExpanded = false
                onSearchQueryChange("")
            }
            state.itemFilter != BrowserItemFilter.ALL -> {
                onItemFilterChange(BrowserItemFilter.ALL)
            }
            !state.isAtRoot -> {
                onNavigateUp()
            }
            else -> {
                exitArmed = true
                localToastMessage = "再按一次返回退出应用"
            }
        }
    }

    val visibleItems = state.visibleItems
    val gridCols = state.settings.gridColumns.coerceIn(1, 3)
    val pullRefreshState = rememberPullToRefreshState()
    val isGridVisible = !(state.isLoading && state.displayItems.isEmpty()) &&
        !(state.errorMessage != null && state.displayItems.isEmpty())

    val latestState by rememberUpdatedState(state)
    val latestVisibleItems by rememberUpdatedState(visibleItems)
    val latestOnLoadMore by rememberUpdatedState(onLoadMore)
    val latestOnVisibleItemIdsChanged by rememberUpdatedState(onVisibleItemIdsChanged)
    val latestOnScrollPositionChanged by rememberUpdatedState(onScrollPositionChanged)
    val latestOnConsumePendingScroll by rememberUpdatedState(onConsumePendingScroll)

    LaunchedEffect(state.pendingScroll?.id, isGridVisible) {
        val request = state.pendingScroll ?: return@LaunchedEffect
        if (!isGridVisible) return@LaunchedEffect
        gridState.scrollToItem(request.index, request.offset)
        latestOnConsumePendingScroll(request.id)
    }

    LaunchedEffect(gridState, isGridVisible) {
        if (!isGridVisible) return@LaunchedEffect
        snapshotFlow {
            gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
        }
            .distinctUntilChanged()
            .collect { (index, offset) ->
                latestOnScrollPositionChanged(index, offset)
            }
    }

    LaunchedEffect(gridState) {
        snapshotFlow {
            val validKeys = latestVisibleItems.mapTo(HashSet()) { it.id }
            gridState.layoutInfo.visibleItemsInfo.mapNotNull { info ->
                (info.key as? String)?.takeIf { it in validKeys }
            }
        }
            .distinctUntilChanged()
            .collect { ids ->
                latestOnVisibleItemIdsChanged(ids)
            }
    }

    LaunchedEffect(gridState) {
        snapshotFlow {
            val layout = gridState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total = layout.totalItemsCount
            val s = latestState
            val nearBottom = total > 0 && lastVisible >= (total - 6).coerceAtLeast(0)
            nearBottom && s.hasMore && !s.isLoading && !s.isLoadingMore && s.errorMessage == null
        }
            .distinctUntilChanged()
            .collect { shouldLoadMore ->
                if (shouldLoadMore) {
                    latestOnLoadMore()
                }
            }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LiquidAuroraBackdrop(intensity = 0.88f, animate = !showSettingsSheet)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Floating Liquid Glass Top Bar Capsule
            LiquidGlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(24.dp),
                tintColor = GlassFillElevated,
                highlightIntensity = 1.15f
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!state.isAtRoot) {
                        LiquidGlassIconButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回上一级",
                            onClick = onNavigateUp,
                            size = 38.dp,
                            touchTargetSize = 42.dp,
                            iconSize = 19.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = if (state.isAtRoot) 8.dp else 0.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = state.currentTitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (state.isAtRoot && credential.isVip) {
                                Spacer(modifier = Modifier.width(7.dp))
                                Text(
                                    text = "VIP",
                                    style = MicroBadgeTextStyle,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1F1200),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            Brush.horizontalGradient(listOf(VipAmber, Color(0xFFF59E0B)))
                                        )
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        val subtitle = buildString {
                            val base = when {
                                state.isRemoteSearchActive ->
                                    if (state.totalCount > 0) "搜索结果 ${visibleItems.size} / 共 ${state.totalCount} 项"
                                    else "搜索结果 ${visibleItems.size} 项"
                                state.isRecursiveVideoActive ->
                                    if (state.totalCount > 0) "全部视频 ${visibleItems.size} / 共 ${state.totalCount} 个"
                                    else "全部视频 ${visibleItems.size} 个"
                                state.searchQuery.isNotBlank() || state.itemFilter != BrowserItemFilter.ALL ->
                                    "筛选 ${visibleItems.size} / ${state.displayItems.size} 项"
                                state.totalCount > 0 ->
                                    "显示 ${state.displayItems.size} / 共 ${state.totalCount} 项"
                                state.displayItems.isNotEmpty() ->
                                    "共 ${state.displayItems.size} 项"
                                else -> ""
                            }
                            append(base)
                            if (state.isAutoExtractingCover) {
                                if (isNotEmpty()) append(" · ")
                                append("提取封面中")
                            }
                        }
                        if (subtitle.isNotEmpty()) {
                            Text(
                                text = subtitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall.merge(
                                    TextStyle(fontFeatureSettings = "tnum")
                                ),
                                color = TextSecondary
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (!isSearchExpanded) {
                            LiquidGlassIconButton(
                                icon = Icons.Default.Search,
                                contentDescription = "搜索当前目录",
                                onClick = {
                                    isSearchExpanded = true
                                    searchFocusRequestToken++
                                },
                                active = state.searchQuery.isNotBlank(),
                                size = 36.dp,
                                touchTargetSize = 44.dp,
                                iconSize = 18.dp,
                                modifier = Modifier.testTag("btn_browser_search")
                            )
                        }

                        val hasCoverTargets = state.displayItems.any { it.isDirectory || it.isVideo }
                        if (hasCoverTargets) {
                            LiquidGlassIconButton(
                                icon = Icons.Default.PhotoLibrary,
                                contentDescription = "批量提取视频封面",
                                onClick = onPrefetchCovers,
                                active = state.isPrefetchingFolderCovers,
                                size = 36.dp,
                                touchTargetSize = 44.dp,
                                iconSize = 18.dp,
                                modifier = Modifier.testTag("btn_load_folder_covers")
                            )
                        }

                        LiquidGlassIconButton(
                            icon = when (gridCols) {
                                1 -> Icons.AutoMirrored.Filled.ViewList
                                2 -> Icons.Default.GridView
                                else -> Icons.Default.ViewModule
                            },
                            contentDescription = "切换视图模式",
                            onClick = onCycleViewMode,
                            size = 36.dp,
                            touchTargetSize = 44.dp,
                            iconSize = 18.dp,
                            modifier = Modifier.testTag("btn_toggle_view_mode")
                        )

                        LiquidGlassIconButton(
                            icon = Icons.Default.Tune,
                            contentDescription = "BT 过滤与设置",
                            onClick = {
                                onRefreshCacheStats()
                                showSettingsSheet = true
                            },
                            badgeDot = updateState.latestRelease != null,
                            badgeColor = SkyAccent,
                            size = 36.dp,
                            touchTargetSize = 44.dp,
                            iconSize = 18.dp,
                            modifier = Modifier.testTag("btn_browser_settings")
                        )
                    }
                }
            }

            // Collapsible Inline Liquid Glass Search Capsule (clear inside + clean "取消" exit)
            AnimatedVisibility(
                visible = isSearchExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LiquidGlassSurface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(18.dp),
                        tintColor = GlassFillDark,
                        accentTint = IceCyan
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .padding(start = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = IceCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (state.searchQuery.isEmpty()) {
                                    Text(
                                        text = if (state.itemFilter == BrowserItemFilter.VIDEOS) {
                                            "搜索当前目录及子目录视频..."
                                        } else {
                                            "搜索当前目录及子目录..."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextTertiary
                                    )
                                }
                                BasicTextField(
                                    value = state.searchQuery,
                                    onValueChange = onSearchQueryChange,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                                    cursorBrush = SolidColor(SkyAccent),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(searchFocusRequester)
                                        .testTag("browser_search_input")
                                )
                            }
                            if (state.searchQuery.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clickable { onSearchQueryChange("") },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "清除搜索词",
                                            tint = TextPrimary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    LiquidGlassPill(
                        label = "取消",
                        selected = false,
                        minHeight = 36.dp,
                        horizontalPadding = 12.dp,
                        onClick = {
                            isSearchExpanded = false
                            onSearchQueryChange("")
                        },
                        modifier = Modifier.testTag("btn_cancel_search")
                    )
                }
            }

            // Auto-scrolling Breadcrumb Ribbon
            AnimatedVisibility(
                visible = state.breadcrumbs.size > 1,
                enter = slideInVertically { -it / 2 } + fadeIn(),
                exit = slideOutVertically { -it / 2 } + fadeOut()
            ) {
                BreadcrumbBar(
                    breadcrumbs = state.breadcrumbs,
                    onClick = onNavigateBreadcrumb
                )
            }

            // Quick Filter + Sort Direction Ribbon (always stay reachable once filtering/searching)
            if (state.displayItems.isNotEmpty() ||
                state.itemFilter != BrowserItemFilter.ALL ||
                state.searchQuery.isNotBlank() ||
                state.isRemoteSearchActive ||
                state.isRecursiveVideoActive
            ) {
                QuickFilterSortBar(
                    activeFilter = state.itemFilter,
                    sortOrder = state.settings.sortOrder,
                    sortAscending = state.settings.sortAscending,
                    filterNonVideoActive = state.settings.filterNonVideoFiles,
                    minVideoSizeMb = state.settings.minVideoSizeMb,
                    onSelectFilter = onItemFilterChange,
                    onToggleSortDirection = onToggleSortDirection,
                    onOpenSettings = {
                        onRefreshCacheStats()
                        showSettingsSheet = true
                    }
                )
            }

            if (state.isLoading && state.displayItems.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    LiquidGlassSurface(
                        shape = RoundedCornerShape(24.dp),
                        tintColor = GlassFillElevated
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp)
                        ) {
                            CircularProgressIndicator(color = SkyAccent, strokeWidth = 3.dp)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = when {
                                    state.isRemoteSearchActive -> "正在搜索 115 云盘..."
                                    state.isRecursiveVideoActive -> "正在扫描子目录视频..."
                                    else -> "正在加载 115 目录..."
                                },
                                color = TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            } else if (state.errorMessage != null && state.displayItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LiquidGlassSurface(
                        shape = RoundedCornerShape(22.dp),
                        tintColor = GlassFillElevated
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(22.dp)
                        ) {
                            Text(
                                text = state.errorMessage.orEmpty(),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            LiquidGlassPill(
                                label = "重试加载",
                                selected = true,
                                icon = Icons.Default.Refresh,
                                onClick = onRefresh
                            )
                        }
                    }
                }
            } else {
                val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                PullToRefreshBox(
                    isRefreshing = state.isLoading && state.displayItems.isNotEmpty(),
                    onRefresh = onRefresh,
                    state = pullRefreshState,
                    indicator = {
                        PullToRefreshDefaults.Indicator(
                            state = pullRefreshState,
                            isRefreshing = state.isLoading && state.displayItems.isNotEmpty(),
                            containerColor = Color(0xFF101C30),
                            color = SkyAccent,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(gridCols),
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = 4.dp,
                            bottom = navBottomPadding + 28.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("browser_grid")
                    ) {
                        if (state.isPrefetchingFolderCovers) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                LiquidGlassSurface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    tintColor = GlassFillElevated,
                                    accentTint = IceCyan
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = state.folderCoverProgress ?: "正在抽取视频关键帧封面...",
                                                style = MaterialTheme.typography.labelMedium.merge(
                                                    TextStyle(fontFeatureSettings = "tnum")
                                                ),
                                                color = IceCyan
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            LinearProgressIndicator(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(3.dp)
                                                    .clip(RoundedCornerShape(2.dp)),
                                                color = SkyAccent,
                                                trackColor = Color.White.copy(alpha = 0.14f)
                                            )
                                        }
                                        LiquidGlassPill(
                                            label = "停止",
                                            selected = false,
                                            destructive = true,
                                            icon = Icons.Default.Stop,
                                            minHeight = 32.dp,
                                            onClick = onPrefetchCovers
                                        )
                                    }
                                }
                            }
                        }

                        if (state.isAtRoot &&
                            recentHistory.isNotEmpty() &&
                            state.searchQuery.isBlank() &&
                            state.itemFilter == BrowserItemFilter.ALL
                        ) {
                            item(key = "recent_history_section", span = { GridItemSpan(maxLineSpan) }) {
                                RecentHistorySection(
                                    history = recentHistory,
                                    onPlayHistory = onPlayHistory,
                                    onRemoveHistory = onRemoveHistory,
                                    onClearHistory = onClearPlaybackHistory
                                )
                            }
                            item(key = "cloud_dirs_header", span = { GridItemSpan(maxLineSpan) }) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Folder,
                                        contentDescription = null,
                                        tint = VipAmber,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "云端目录",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary
                                    )
                                }
                            }
                        }

                        if (!state.errorMessage.isNullOrBlank()) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                LiquidGlassSurface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    tintColor = GlassFillElevated
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = state.errorMessage.orEmpty(),
                                            color = MaterialTheme.colorScheme.error,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        LiquidGlassPill(
                                            label = "重试",
                                            selected = true,
                                            onClick = onRefresh
                                        )
                                    }
                                }
                            }
                        }

                        if (visibleItems.isEmpty() && !state.isLoading) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                EmptyFolderCard(
                                    hasSearchOrTypeFilter = state.searchQuery.isNotBlank() || state.itemFilter != BrowserItemFilter.ALL,
                                    rawItemCount = state.rawItems.size,
                                    btFilterActive = state.settings.filterNonVideoFiles,
                                    onResetSearchAndFilter = {
                                        isSearchExpanded = false
                                        if (onResetSearchAndFilter != null) {
                                            onResetSearchAndFilter()
                                        } else {
                                            onSearchQueryChange("")
                                            onItemFilterChange(BrowserItemFilter.ALL)
                                        }
                                    },
                                    onDisableBtFilter = { onToggleFilterNonVideo(false) }
                                )
                            }
                        } else {
                            items(visibleItems, key = { it.id }) { item ->
                                val activePreview = state.cardPreview?.takeIf { it.itemId == item.id }
                                if (gridCols == 1) {
                                    if (item.isDirectory) {
                                        val singleVideo = state.folderCoverMap[item.id]
                                        FolderListRow(
                                            folder = item,
                                            singleMainVideo = singleVideo,
                                            activePreview = activePreview,
                                            mediaOkHttpClient = mediaOkHttpClient,
                                            onOpenFolder = { onOpenFolder(item) },
                                            onQuickPlayVideo = onPlayVideo,
                                            onLongPressPreview = singleVideo?.takeIf { it.pickCode.isNotBlank() }?.let { v ->
                                                {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    onStartCardPreview(item.id, v)
                                                }
                                            },
                                            onStopPreview = onStopCardPreview,
                                            onHlsFallback = onFallbackCardPreviewToKeyframes,
                                            modifier = Modifier.animateItem()
                                        )
                                    } else {
                                        VideoListRow(
                                            item = item,
                                            activePreview = activePreview,
                                            mediaOkHttpClient = mediaOkHttpClient,
                                            onClick = { onPlayVideo(item) },
                                            onLongPressPreview = if (item.isVideo && item.pickCode.isNotBlank()) {
                                                {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    onStartCardPreview(item.id, item)
                                                }
                                            } else null,
                                            onStopPreview = onStopCardPreview,
                                            onHlsFallback = onFallbackCardPreviewToKeyframes,
                                            modifier = Modifier.animateItem()
                                        )
                                    }
                                } else {
                                    if (item.isDirectory) {
                                        val singleVideo = state.folderCoverMap[item.id]
                                        FolderCard(
                                            folder = item,
                                            singleMainVideo = singleVideo,
                                            activePreview = activePreview,
                                            mediaOkHttpClient = mediaOkHttpClient,
                                            compact = gridCols == 3,
                                            onOpenFolder = { onOpenFolder(item) },
                                            onQuickPlayVideo = onPlayVideo,
                                            onLongPressPreview = singleVideo?.takeIf { it.pickCode.isNotBlank() }?.let { v ->
                                                {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    onStartCardPreview(item.id, v)
                                                }
                                            },
                                            onStopPreview = onStopCardPreview,
                                            onHlsFallback = onFallbackCardPreviewToKeyframes,
                                            modifier = Modifier.animateItem()
                                        )
                                    } else {
                                        VideoCoverCard(
                                            item = item,
                                            activePreview = activePreview,
                                            mediaOkHttpClient = mediaOkHttpClient,
                                            compact = gridCols == 3,
                                            onClick = { onPlayVideo(item) },
                                            onLongPressPreview = if (item.isVideo && item.pickCode.isNotBlank()) {
                                                {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    onStartCardPreview(item.id, item)
                                                }
                                            } else null,
                                            onStopPreview = onStopCardPreview,
                                            onHlsFallback = onFallbackCardPreviewToKeyframes,
                                            modifier = Modifier.animateItem()
                                        )
                                    }
                                }
                            }
                        }

                        if (state.hasMore) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (state.isLoadingMore) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = SkyAccent, strokeWidth = 2.5.dp)
                                            Text(
                                                text = "正在加载更多...",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = TextSecondary
                                            )
                                        }
                                    } else {
                                        LiquidGlassPill(
                                            label = if (state.errorMessage != null) "重试加载更多" else "加载更多",
                                            selected = false,
                                            minHeight = 40.dp,
                                            onClick = onLoadMore
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val activeToastMessage = state.toastMessage ?: localToastMessage
        AnimatedVisibility(
            visible = activeToastMessage != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 22.dp)
        ) {
            LiquidGlassToast(
                message = activeToastMessage.orEmpty(),
                icon = Icons.Default.CheckCircle,
                accentColor = EmeraldOk
            )
        }
    }

    if (showSettingsSheet) {
        BrowserSettingsSheet(
            credential = credential,
            settings = state.settings,
            updateState = updateState,
            coverCacheCount = state.coverCacheCount,
            coverCacheBytes = state.coverCacheBytes,
            historyCount = recentHistory.size,
            onDismiss = { showSettingsSheet = false },
            onToggleFilterNonVideo = onToggleFilterNonVideo,
            onSelectMinSizeMb = onSelectMinSizeMb,
            onToggleAutoExtractCovers = onToggleAutoExtractCovers,
            onTogglePreferOriginal = onTogglePreferOriginal,
            onSelectLongPressSpeed = onSelectLongPressSpeed,
            onSelectViewMode = onSetViewMode,
            onSelectSort = onSelectSort,
            onCheckForUpdate = {
                if (updateState.latestRelease != null) {
                    showSettingsSheet = false
                }
                onCheckForUpdate()
            },
            onClearCoverCache = {
                onClearCoverCache()
                showSettingsSheet = false
            },
            onClearPlaybackHistory = {
                onClearPlaybackHistory()
                showSettingsSheet = false
            },
            onLogout = {
                showSettingsSheet = false
                onLogout()
            }
        )
    }

    state.riskControlUrl?.let { url ->
        RiskControlWebDialog(
            verifyUrl = url,
            credential = credential,
            onDismiss = onDismissRiskControl,
            onVerifiedRetry = onRetryRiskControl
        )
    }
}

@Composable
private fun QuickFilterSortBar(
    activeFilter: BrowserItemFilter,
    sortOrder: FileSortOrder,
    sortAscending: Boolean,
    filterNonVideoActive: Boolean,
    minVideoSizeMb: Int,
    onSelectFilter: (BrowserItemFilter) -> Unit,
    onToggleSortDirection: () -> Unit,
    onOpenSettings: () -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(BrowserItemFilter.entries) { filter ->
            LiquidGlassPill(
                label = filter.label,
                selected = activeFilter == filter,
                minHeight = 32.dp,
                onClick = { onSelectFilter(filter) },
                modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}")
            )
        }

        item {
            LiquidGlassPill(
                label = sortOrder.label,
                selected = false,
                trailingIcon = if (sortAscending) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                minHeight = 32.dp,
                onClick = onToggleSortDirection,
                modifier = Modifier.testTag("btn_quick_sort_dir")
            )
        }

        if (filterNonVideoActive && minVideoSizeMb > 0) {
            item {
                LiquidGlassPill(
                    label = "过滤 ≥${minVideoSizeMb}MB",
                    selected = false,
                    icon = Icons.Default.Tune,
                    accentColor = VipAmber,
                    minHeight = 32.dp,
                    onClick = onOpenSettings
                )
            }
        }
    }
}

@Composable
private fun EmptyFolderCard(
    hasSearchOrTypeFilter: Boolean,
    rawItemCount: Int,
    btFilterActive: Boolean,
    onResetSearchAndFilter: () -> Unit,
    onDisableBtFilter: () -> Unit
) {
    LiquidGlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 20.dp),
        shape = RoundedCornerShape(22.dp),
        tintColor = GlassFillDark
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 32.dp, horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = if (hasSearchOrTypeFilter) Icons.Default.Search else Icons.Default.Movie,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(42.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = when {
                    hasSearchOrTypeFilter -> "当前筛选条件下没有匹配内容"
                    rawItemCount > 0 -> "当前目录有 $rawItemCount 项已被 BT 过滤规则隐藏"
                    else -> "此文件夹为空"
                },
                color = TextSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
            if (hasSearchOrTypeFilter) {
                Spacer(modifier = Modifier.height(12.dp))
                LiquidGlassPill(
                    label = "清除筛选条件",
                    selected = true,
                    onClick = onResetSearchAndFilter
                )
            } else if (rawItemCount > 0 && btFilterActive) {
                Spacer(modifier = Modifier.height(12.dp))
                LiquidGlassPill(
                    label = "显示全部文件",
                    selected = true,
                    onClick = onDisableBtFilter
                )
            }
        }
    }
}

@Composable
private fun BreadcrumbBar(
    breadcrumbs: List<BreadcrumbEntry>,
    onClick: (Int) -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(breadcrumbs.size) {
        if (breadcrumbs.isNotEmpty()) {
            listState.animateScrollToItem(breadcrumbs.lastIndex)
        }
    }

    LazyRow(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        itemsIndexed(breadcrumbs) { idx, entry ->
            val isLast = idx == breadcrumbs.lastIndex
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 42.dp)
                        .clickable(enabled = !isLast) { onClick(idx) },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 180.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (isLast) SkyAccent.copy(alpha = 0.22f) else GlassFillSubtle)
                            .border(
                                width = 1.dp,
                                color = if (isLast) SkyAccent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(50)
                            )
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = entry.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isLast) IceCyan else TextSecondary,
                            fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
                if (!isLast) {
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = TextSecondary.copy(alpha = 0.6f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentHistorySection(
    history: List<PlaybackHistoryEntity>,
    onPlayHistory: (PlaybackHistoryEntity) -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit = {}
) {
    var confirmClearPending by remember { mutableStateOf(false) }
    LaunchedEffect(confirmClearPending) {
        if (confirmClearPending) {
            delay(3000L)
            confirmClearPending = false
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 2.dp, bottom = 8.dp, top = 2.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = null,
                    tint = IceCyan,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "继续观看",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
            }
            LiquidGlassPill(
                label = if (confirmClearPending) "确认清空" else "清空",
                selected = confirmClearPending,
                destructive = confirmClearPending,
                minHeight = 28.dp,
                horizontalPadding = 10.dp,
                onClick = {
                    if (confirmClearPending) {
                        confirmClearPending = false
                        onClearHistory()
                    } else {
                        confirmClearPending = true
                    }
                },
                modifier = Modifier.testTag("btn_clear_recent_history")
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(history.take(10), key = { it.pickCode }) { entry ->
                val progress = if (entry.durationMs > 0L) {
                    (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
                } else 0f
                val pct = (progress * 100).toInt()

                LiquidGlassSurface(
                    modifier = Modifier.width(228.dp),
                    shape = RoundedCornerShape(18.dp),
                    tintColor = GlassFillDark,
                    onClick = { onPlayHistory(entry) }
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                                .background(Color(0xFF0A0F1A))
                        ) {
                            val coverFile = entry.localCoverPath.takeIf { it.isNotBlank() }?.let { File(it) }
                            if (coverFile != null && coverFile.exists()) {
                                AsyncImage(
                                    model = coverFile,
                                    contentDescription = entry.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Movie,
                                    contentDescription = null,
                                    tint = TextSecondary.copy(alpha = 0.45f),
                                    modifier = Modifier
                                        .size(32.dp)
                                        .align(Alignment.Center)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .align(Alignment.BottomCenter)
                                    .background(
                                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.80f)))
                                    )
                            )

                            // Comfortable thumb-sized remove target top-right
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(40.dp)
                                    .clickable { onRemoveHistory(entry.pickCode) },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(GlassFillHud)
                                        .border(0.75.dp, Color.White.copy(alpha = 0.24f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "移除观看记录",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }

                            // Resume percentage bottom-left
                            Text(
                                text = if (pct > 0) "已看 $pct%" else "续播",
                                color = IceCyan,
                                style = MicroBadgeTextStyle,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(start = 8.dp, bottom = 8.dp)
                            )

                            // Explicit resume position pill bottom-right (distinct from total duration below)
                            Text(
                                text = "续播 ${BtFolderProcessor.formatTimeMs(entry.positionMs)}",
                                color = Color.White,
                                style = MicroBadgeTextStyle,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 8.dp, bottom = 7.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(GlassFillHud)
                                    .border(0.75.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                            if (entry.durationMs > 0L) {
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .align(Alignment.BottomCenter),
                                    color = SkyAccent,
                                    trackColor = Color.White.copy(alpha = 0.2f),
                                    gapSize = 0.dp,
                                    drawStopIndicator = {}
                                )
                            }
                        }
                        Text(
                            text = entry.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun FolderCard(
    folder: CloudItem,
    singleMainVideo: CloudItem?,
    activePreview: CardPreviewState?,
    mediaOkHttpClient: OkHttpClient?,
    compact: Boolean,
    onOpenFolder: () -> Unit,
    onQuickPlayVideo: (CloudItem) -> Unit,
    onLongPressPreview: (() -> Unit)?,
    onStopPreview: () -> Unit,
    onHlsFallback: () -> Unit,
    modifier: Modifier = Modifier
) {
    LiquidGlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        tintColor = GlassFillDark,
        accentTint = if (activePreview != null) IceCyan else SkyAccent,
        highlightIntensity = if (activePreview != null) 1.4f else 1.0f,
        onClick = onOpenFolder,
        onLongClick = onLongPressPreview
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .background(Color(0x28050A14)),
                contentAlignment = Alignment.Center
            ) {
                val coverModel: Any? = singleMainVideo?.localCoverPath?.let { File(it) }
                if (coverModel != null) {
                    AsyncImage(
                        model = coverModel,
                        contentDescription = folder.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (activePreview == null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Black.copy(alpha = 0.12f), Color.Black.copy(alpha = 0.62f))
                                    )
                                )
                        )
                        LiquidGlassIconButton(
                            icon = Icons.Default.PlayArrow,
                            contentDescription = "一键播放",
                            onClick = { onQuickPlayVideo(singleMainVideo) },
                            size = if (compact) 32.dp else 36.dp,
                            touchTargetSize = 40.dp,
                            iconSize = if (compact) 17.dp else 20.dp,
                            tint = Color.White,
                            active = true,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(6.dp)
                        )
                        Text(
                            text = "BT 目录",
                            color = Color.White,
                            style = MicroBadgeTextStyle,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(GlassFillHud)
                                .border(0.75.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(if (compact) 42.dp else 50.dp)
                            .clip(CircleShape)
                            .background(VipAmber.copy(alpha = 0.14f))
                            .border(1.dp, VipAmber.copy(alpha = 0.35f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = null,
                            tint = VipAmber,
                            modifier = Modifier.size(if (compact) 24.dp else 28.dp)
                        )
                    }
                }

                if (activePreview != null) {
                    CardVideoPreviewLayer(
                        preview = activePreview,
                        mediaOkHttpClient = mediaOkHttpClient,
                        compact = compact,
                        onStop = onStopPreview,
                        onHlsFallbackRequested = onHlsFallback
                    )
                }
            }
            Column(
                modifier = Modifier.padding(
                    horizontal = if (compact) 8.dp else 10.dp,
                    vertical = if (compact) 7.dp else 9.dp
                )
            ) {
                Text(
                    text = BtFolderProcessor.formatDisplayTitle(folder.name),
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = if (compact) 11.sp else 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                    lineHeight = if (compact) 15.sp else 16.sp
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = singleMainVideo?.let {
                        "单影片 · ${BtFolderProcessor.formatFileSize(it.sizeBytes)}"
                    } ?: "文件夹",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                    fontSize = 10.sp,
                    color = if (singleMainVideo != null) IceCyan else TextTertiary
                )
            }
        }
    }
}

@Composable
private fun VideoCoverCard(
    item: CloudItem,
    activePreview: CardPreviewState?,
    mediaOkHttpClient: OkHttpClient?,
    compact: Boolean,
    onClick: () -> Unit,
    onLongPressPreview: (() -> Unit)?,
    onStopPreview: () -> Unit,
    onHlsFallback: () -> Unit,
    modifier: Modifier = Modifier
) {
    LiquidGlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("video_card_${item.id}"),
        shape = RoundedCornerShape(16.dp),
        tintColor = GlassFillDark,
        accentTint = if (activePreview != null) IceCyan else SkyAccent,
        highlightIntensity = if (activePreview != null) 1.4f else 1.0f,
        onClick = onClick,
        onLongClick = onLongPressPreview
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .background(Color(0xFF0A101B))
            ) {
                val coverModel: Any? = item.localCoverPath?.let { File(it) }

                if (coverModel != null) {
                    AsyncImage(
                        model = coverModel,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Movie,
                        contentDescription = null,
                        tint = TextSecondary.copy(alpha = 0.45f),
                        modifier = Modifier
                            .size(if (compact) 28.dp else 34.dp)
                            .align(Alignment.Center)
                    )
                }

                if (activePreview != null) {
                    CardVideoPreviewLayer(
                        preview = activePreview,
                        mediaOkHttpClient = mediaOkHttpClient,
                        compact = compact,
                        onStop = onStopPreview,
                        onHlsFallbackRequested = onHlsFallback
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.80f)))
                            )
                    )

                    // Top-left definition glass badge
                    item.definitionBadge?.let { badge ->
                        val isPremium = badge == "4K" || badge == "原画"
                        Text(
                            text = badge,
                            color = if (isPremium) Color(0xFF1F1200) else Color.White,
                            style = MicroBadgeTextStyle,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isPremium) VipAmber else GlassFillHud)
                                .border(
                                    0.75.dp,
                                    if (isPremium) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.25f),
                                    RoundedCornerShape(6.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }

                    // Bottom-right duration glass pill (tabular)
                    val durationLabel = BtFolderProcessor.formatDurationSeconds(item.durationSeconds)
                    if (durationLabel.isNotBlank()) {
                        Text(
                            text = durationLabel,
                            color = Color.White,
                            fontWeight = FontWeight.Medium,
                            style = MicroBadgeTextStyle,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(GlassFillHud)
                                .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }

                    val progress = item.playbackProgressFraction
                    if (progress > 0.01f) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .align(Alignment.BottomCenter),
                            color = SkyAccent,
                            trackColor = Color.White.copy(alpha = 0.22f),
                            gapSize = 0.dp,
                            drawStopIndicator = {}
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(
                    horizontal = if (compact) 8.dp else 10.dp,
                    vertical = if (compact) 7.dp else 9.dp
                )
            ) {
                Text(
                    text = BtFolderProcessor.formatDisplayTitle(item.name),
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = if (compact) 11.sp else 12.sp,
                    color = TextPrimary,
                    lineHeight = if (compact) 15.sp else 16.sp
                )
                Spacer(modifier = Modifier.height(3.dp))
                val sizeLabel = BtFolderProcessor.formatFileSize(item.sizeBytes)
                val watchedPct = (item.playbackProgressFraction * 100).toInt()
                val metaLine = buildList {
                    if (sizeLabel.isNotBlank()) add(sizeLabel)
                    if (watchedPct >= 95) add("已看完")
                    else if (watchedPct >= 2) add("已看 $watchedPct%")
                }.joinToString(" · ").ifBlank { "视频" }
                Text(
                    text = metaLine,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                    fontSize = 10.sp,
                    color = if (watchedPct >= 2) IceCyan else TextSecondary
                )
            }
        }
    }
}

/**
 * Rich 1-column detail cinema row for BT folders — keeps long release titles readable.
 */
@Composable
private fun FolderListRow(
    folder: CloudItem,
    singleMainVideo: CloudItem?,
    activePreview: CardPreviewState?,
    mediaOkHttpClient: OkHttpClient?,
    onOpenFolder: () -> Unit,
    onQuickPlayVideo: (CloudItem) -> Unit,
    onLongPressPreview: (() -> Unit)?,
    onStopPreview: () -> Unit,
    onHlsFallback: () -> Unit,
    modifier: Modifier = Modifier
) {
    LiquidGlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        tintColor = GlassFillDark,
        accentTint = if (activePreview != null) IceCyan else SkyAccent,
        highlightIntensity = if (activePreview != null) 1.4f else 1.0f,
        onClick = onOpenFolder,
        onLongClick = onLongPressPreview
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(124.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Color(0x33050A14)),
                contentAlignment = Alignment.Center
            ) {
                val coverModel: Any? = singleMainVideo?.localCoverPath?.let { File(it) }
                if (coverModel != null) {
                    AsyncImage(
                        model = coverModel,
                        contentDescription = folder.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(VipAmber.copy(alpha = 0.14f))
                            .border(1.dp, VipAmber.copy(alpha = 0.35f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = null,
                            tint = VipAmber,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                if (activePreview != null) {
                    CardVideoPreviewLayer(
                        preview = activePreview,
                        mediaOkHttpClient = mediaOkHttpClient,
                        compact = true,
                        onStop = onStopPreview,
                        onHlsFallbackRequested = onHlsFallback
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = BtFolderProcessor.formatDisplayTitle(folder.name),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                    lineHeight = 19.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = singleMainVideo?.let {
                        "单视频 BT 目录 · ${BtFolderProcessor.formatFileSize(it.sizeBytes)}"
                    } ?: "云端文件夹",
                    style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                    color = if (singleMainVideo != null) IceCyan else TextSecondary
                )
            }
            if (singleMainVideo != null) {
                Spacer(modifier = Modifier.width(8.dp))
                LiquidGlassIconButton(
                    icon = Icons.Default.PlayArrow,
                    contentDescription = "一键播放",
                    onClick = { onQuickPlayVideo(singleMainVideo) },
                    active = true,
                    size = 38.dp,
                    touchTargetSize = 44.dp,
                    iconSize = 20.dp
                )
            } else {
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = TextTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Rich 1-column detail cinema row for long BT video filenames, showing full metadata cleanly.
 */
@Composable
private fun VideoListRow(
    item: CloudItem,
    activePreview: CardPreviewState?,
    mediaOkHttpClient: OkHttpClient?,
    onClick: () -> Unit,
    onLongPressPreview: (() -> Unit)?,
    onStopPreview: () -> Unit,
    onHlsFallback: () -> Unit,
    modifier: Modifier = Modifier
) {
    LiquidGlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("video_row_${item.id}"),
        shape = RoundedCornerShape(16.dp),
        tintColor = GlassFillDark,
        accentTint = if (activePreview != null) IceCyan else SkyAccent,
        highlightIntensity = if (activePreview != null) 1.4f else 1.0f,
        onClick = onClick,
        onLongClick = onLongPressPreview
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(124.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Color(0xFF0A101B))
            ) {
                val coverModel: Any? = item.localCoverPath?.let { File(it) }

                if (coverModel != null) {
                    AsyncImage(
                        model = coverModel,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Movie,
                        contentDescription = null,
                        tint = TextSecondary.copy(alpha = 0.45f),
                        modifier = Modifier
                            .size(28.dp)
                            .align(Alignment.Center)
                    )
                }

                if (activePreview != null) {
                    CardVideoPreviewLayer(
                        preview = activePreview,
                        mediaOkHttpClient = mediaOkHttpClient,
                        compact = true,
                        onStop = onStopPreview,
                        onHlsFallbackRequested = onHlsFallback
                    )
                } else {
                    val durationLabel = BtFolderProcessor.formatDurationSeconds(item.durationSeconds)
                    if (durationLabel.isNotBlank()) {
                        Text(
                            text = durationLabel,
                            color = Color.White,
                            style = MicroBadgeTextStyle,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(5.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(GlassFillHud)
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }

                    val progress = item.playbackProgressFraction
                    if (progress > 0.01f) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .align(Alignment.BottomCenter),
                            color = SkyAccent,
                            trackColor = Color.White.copy(alpha = 0.22f),
                            gapSize = 0.dp,
                            drawStopIndicator = {}
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = BtFolderProcessor.formatDisplayTitle(item.name),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                    lineHeight = 17.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item.definitionBadge?.let { badge ->
                        val isPremium = badge == "4K" || badge == "原画"
                        Text(
                            text = badge,
                            color = if (isPremium) Color(0xFF1F1200) else Color.White,
                            style = MicroBadgeTextStyle,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (isPremium) VipAmber else GlassFillSubtle)
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                    val sizeLabel = BtFolderProcessor.formatFileSize(item.sizeBytes)
                    if (sizeLabel.isNotBlank()) {
                        Text(
                            text = sizeLabel,
                            style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                            color = TextSecondary
                        )
                    }
                    val watchedPct = (item.playbackProgressFraction * 100).toInt()
                    if (watchedPct >= 2) {
                        Text(
                            text = if (watchedPct >= 95) "· 已看完" else "· 已看 $watchedPct%",
                            style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                            color = IceCyan
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BrowserSettingsSheet(
    credential: Pan115Credential,
    settings: UserSettings,
    updateState: UpdateUiState,
    coverCacheCount: Int,
    coverCacheBytes: Long,
    historyCount: Int = 0,
    onDismiss: () -> Unit,
    onToggleFilterNonVideo: (Boolean) -> Unit,
    onSelectMinSizeMb: (Int) -> Unit,
    onToggleAutoExtractCovers: (Boolean) -> Unit,
    onTogglePreferOriginal: (Boolean) -> Unit,
    onSelectLongPressSpeed: (Float) -> Unit,
    onSelectViewMode: (Int) -> Unit,
    onSelectSort: (FileSortOrder, Boolean) -> Unit,
    onCheckForUpdate: () -> Unit,
    onClearCoverCache: () -> Unit,
    onClearPlaybackHistory: () -> Unit = {},
    onLogout: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmLogoutPending by remember { mutableStateOf(false) }
    var confirmClearHistoryPending by remember { mutableStateOf(false) }

    LaunchedEffect(confirmLogoutPending) {
        if (confirmLogoutPending) {
            delay(4000L)
            confirmLogoutPending = false
        }
    }

    LaunchedEffect(confirmClearHistoryPending) {
        if (confirmClearHistoryPending) {
            delay(3500L)
            confirmClearHistoryPending = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0A1221),
        scrimColor = Color.Black.copy(alpha = 0.70f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.08f), Color.Transparent)
                        )
                    )
                    .padding(top = 12.dp, bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.28f))
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            // 1. Account Card
            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                tintColor = GlassFillElevated,
                highlightIntensity = 1.0f
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val displayName = credential.userName.ifBlank { credential.uid.substringBefore('_').ifBlank { "115 用户" } }
                    val slotDisplayName = LoginApp.fromApiValue(credential.loginApp).displayName
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(SkyAccent.copy(alpha = 0.35f), VipAmber.copy(alpha = 0.25f))
                                )
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = displayName.take(1).uppercase(),
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (credential.isVip) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "115 会员",
                                    style = MicroBadgeTextStyle,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1F1200),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(VipAmber)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "终端槽位：$slotDisplayName · 低频保活/自动续签",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            // 2. BT Filter Section Card
            SettingsSectionCard(title = "BT 智能过滤与封面") {
                SettingSwitchRow(
                    title = "过滤 BT 杂文件与 Sample 小片",
                    subtitle = "隐藏 .txt/.nfo/图片 及小于阈值的宣传片段",
                    checked = settings.filterNonVideoFiles,
                    onCheckedChange = onToggleFilterNonVideo
                )

                AnimatedVisibility(
                    visible = settings.filterNonVideoFiles,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(modifier = Modifier.padding(top = 6.dp, bottom = 8.dp)) {
                        Text(
                            text = "最小视频体积阈值",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0, 20, 50, 100, 200).forEach { mb ->
                                LiquidGlassPill(
                                    label = if (mb == 0) "不限" else "${mb}MB",
                                    selected = settings.minVideoSizeMb == mb,
                                    minHeight = 34.dp,
                                    horizontalPadding = 6.dp,
                                    onClick = { onSelectMinSizeMb(mb) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                SettingSwitchRow(
                    title = "自动提取可视区视频封面",
                    subtitle = "浏览时按低频串行本地抽帧，遇风控自动暂停",
                    checked = settings.autoExtractCovers,
                    onCheckedChange = onToggleAutoExtractCovers
                )
            }

            // 3. Playback & Display Section Card
            SettingsSectionCard(title = "播放与视图偏好") {
                SettingSwitchRow(
                    title = "默认优先原画直链播放",
                    subtitle = "关闭则优先播放 115 云端转码 m3u8（更省流量）",
                    checked = settings.preferOriginalQuality,
                    onCheckedChange = onTogglePreferOriginal
                )

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "列表视图模式",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        1 to "详情列表",
                        2 to "双列网格",
                        3 to "三列紧凑"
                    ).forEach { (cols, label) ->
                        LiquidGlassPill(
                            label = label,
                            selected = settings.gridColumns == cols,
                            minHeight = 36.dp,
                            onClick = { onSelectViewMode(cols) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "长按画面加速默认倍速",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(2.0f, 3.0f, 4.0f).forEach { spd ->
                        LiquidGlassPill(
                            label = BoostSpeedHelper.formatSpeed(spd),
                            selected = settings.longPressBoostSpeed == spd,
                            accentColor = VipAmber,
                            minHeight = 36.dp,
                            onClick = { onSelectLongPressSpeed(spd) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "目录排序方式",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    LiquidGlassPill(
                        label = if (settings.sortAscending) "升序" else "降序",
                        selected = true,
                        trailingIcon = if (settings.sortAscending) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                        minHeight = 30.dp,
                        onClick = { onSelectSort(settings.sortOrder, !settings.sortAscending) },
                        modifier = Modifier.testTag("btn_settings_sort_dir")
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FileSortOrder.entries.forEach { order ->
                        LiquidGlassPill(
                            label = order.label,
                            selected = settings.sortOrder == order,
                            minHeight = 36.dp,
                            onClick = { onSelectSort(order, settings.sortAscending) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 4. Storage & App Update Section Card
            SettingsSectionCard(title = "缓存与版本") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        Text(
                            text = "应用版本 v${updateState.currentVersion}",
                            style = MaterialTheme.typography.bodyMedium.merge(TextStyle(fontFeatureSettings = "tnum")),
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        )
                        Text(
                            text = updateState.statusSummary ?: "点击检查 GitHub 最新 Release",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (updateState.latestRelease != null) IceCyan else TextSecondary,
                            modifier = Modifier.testTag("update_status_summary")
                        )
                    }
                    LiquidGlassPill(
                        label = when {
                            updateState.isChecking -> "检查中..."
                            updateState.latestRelease != null -> "更新 ${updateState.latestRelease.tagName}"
                            else -> "检查更新"
                        },
                        selected = updateState.latestRelease != null,
                        icon = Icons.Default.SystemUpdate,
                        minHeight = 38.dp,
                        onClick = onCheckForUpdate,
                        modifier = Modifier.testTag("btn_check_update")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Spacer(modifier = Modifier.height(10.dp))

                val cacheSizeText = if (coverCacheCount > 0) {
                    val sizeFmt = BtFolderProcessor.formatFileSize(coverCacheBytes).ifBlank { "<1 MB" }
                    "本地已缓存 $coverCacheCount 张封面（$sizeFmt）"
                } else {
                    "当前暂无本地封面缓存"
                }
                Text(
                    text = cacheSizeText,
                    style = MaterialTheme.typography.bodySmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                    color = TextSecondary
                )
                if (historyCount > 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "本地观看记录：$historyCount 条",
                            style = MaterialTheme.typography.bodySmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                            color = TextSecondary
                        )
                        LiquidGlassPill(
                            label = if (confirmClearHistoryPending) "确认清空记录" else "清空观看记录",
                            selected = confirmClearHistoryPending,
                            destructive = confirmClearHistoryPending,
                            icon = Icons.Default.History,
                            minHeight = 34.dp,
                            onClick = {
                                if (confirmClearHistoryPending) {
                                    confirmClearHistoryPending = false
                                    onClearPlaybackHistory()
                                } else {
                                    confirmClearHistoryPending = true
                                }
                            },
                            modifier = Modifier.testTag("btn_settings_clear_history")
                        )
                    }
                }
            }

            // Footer Actions with 2-step Logout Confirmation
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LiquidGlassPill(
                    label = "清理封面缓存",
                    selected = false,
                    icon = Icons.Default.DeleteSweep,
                    minHeight = 44.dp,
                    onClick = onClearCoverCache,
                    modifier = Modifier.weight(1f)
                )
                LiquidGlassPill(
                    label = if (confirmLogoutPending) "再次点击确认退出" else "退出登录",
                    selected = confirmLogoutPending,
                    destructive = true,
                    icon = Icons.AutoMirrored.Filled.Logout,
                    minHeight = 44.dp,
                    onClick = {
                        if (confirmLogoutPending) {
                            onLogout()
                        } else {
                            confirmLogoutPending = true
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_settings_logout")
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    LiquidGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        tintColor = GlassFillDark,
        highlightIntensity = 0.85f
    ) {
        Column(modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = IceCyan,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            content()
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                role = Role.Switch,
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        LiquidGlassSwitch(
            checked = checked,
            onCheckedChange = null
        )
    }
}
