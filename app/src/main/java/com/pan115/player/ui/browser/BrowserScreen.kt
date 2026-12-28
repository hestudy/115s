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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.pan115.player.data.local.PlaybackHistoryEntity
import com.pan115.player.data.model.CloudItem
import com.pan115.player.data.model.FileSortOrder
import com.pan115.player.data.model.Pan115Credential
import com.pan115.player.data.model.UserSettings
import com.pan115.player.domain.BoostSpeedHelper
import com.pan115.player.domain.BtFolderProcessor
import com.pan115.player.ui.common.RiskControlWebDialog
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
import com.pan115.player.ui.theme.MicroBadgeTextStyle
import com.pan115.player.ui.theme.SkyAccent
import com.pan115.player.ui.theme.TextPrimary
import com.pan115.player.ui.theme.TextSecondary
import com.pan115.player.ui.theme.VipAmber
import com.pan115.player.ui.update.UpdateUiState
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    viewModel: BrowserViewModel,
    updateState: UpdateUiState = UpdateUiState(),
    onCheckForUpdate: () -> Unit = {},
    onPlayVideo: (CloudItem) -> Unit,
    onPlayHistory: (PlaybackHistoryEntity) -> Unit,
    onRequireLogin: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val credential by viewModel.credential.collectAsState()
    val recentHistory by viewModel.recentHistory.collectAsState()
    var showSettingsSheet by remember { mutableStateOf(false) }

    LaunchedEffect(state.authExpired) {
        if (state.authExpired) {
            onRequireLogin()
        }
    }

    LaunchedEffect(updateState.dialogState) {
        if (updateState.dialogState != com.pan115.player.ui.update.UpdateDialogState.Hidden) {
            showSettingsSheet = false
        }
    }

    BackHandler(enabled = !state.isAtRoot) {
        viewModel.navigateUp()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LiquidAuroraBackdrop(intensity = 0.9f, animate = !showSettingsSheet)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Floating Liquid Glass Top Bar Capsule
            LiquidGlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                shape = RoundedCornerShape(24.dp),
                tintColor = GlassFillElevated,
                highlightIntensity = 1.15f
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!state.isAtRoot) {
                        LiquidGlassIconButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回上一级",
                            onClick = { viewModel.navigateUp() },
                            size = 38.dp,
                            iconSize = 19.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = if (state.isAtRoot) 6.dp else 0.dp)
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
                        if (state.totalCount > 0) {
                            Text(
                                text = "显示 ${state.displayItems.size} / 共 ${state.totalCount} 项",
                                style = MaterialTheme.typography.labelSmall.merge(
                                    TextStyle(fontFeatureSettings = "tnum")
                                ),
                                color = TextSecondary
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val hasCoverTargets = state.displayItems.any { it.isDirectory || it.isVideo }
                        if (hasCoverTargets) {
                            LiquidGlassIconButton(
                                icon = Icons.Default.PhotoLibrary,
                                contentDescription = "加载封面",
                                onClick = { viewModel.prefetchSubfolderCovers() },
                                active = state.isPrefetchingFolderCovers,
                                size = 38.dp,
                                iconSize = 18.dp,
                                modifier = Modifier.testTag("btn_load_folder_covers")
                            )
                        }
                        LiquidGlassIconButton(
                            icon = if (state.settings.gridColumns == 2) Icons.Default.ViewModule else Icons.Default.GridView,
                            contentDescription = "切换网格列数",
                            onClick = { viewModel.toggleGridColumns() },
                            size = 38.dp,
                            iconSize = 18.dp
                        )
                        LiquidGlassIconButton(
                            icon = Icons.Default.Refresh,
                            contentDescription = "刷新目录",
                            onClick = { viewModel.refreshCurrentFolder() },
                            size = 38.dp,
                            iconSize = 18.dp
                        )
                        LiquidGlassIconButton(
                            icon = Icons.Default.Tune,
                            contentDescription = "BT 过滤与设置",
                            onClick = { showSettingsSheet = true },
                            size = 38.dp,
                            iconSize = 18.dp,
                            modifier = Modifier.testTag("btn_browser_settings")
                        )
                    }
                }
            }

            // Floating Breadcrumb Ribbon
            AnimatedVisibility(
                visible = state.breadcrumbs.size > 1,
                enter = slideInVertically { -it / 2 } + fadeIn(),
                exit = slideOutVertically { -it / 2 } + fadeOut()
            ) {
                BreadcrumbBar(
                    breadcrumbs = state.breadcrumbs,
                    onClick = viewModel::navigateToBreadcrumb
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
                            Text("正在加载 115 目录...", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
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
                                onClick = { viewModel.refreshCurrentFolder() }
                            )
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(state.settings.gridColumns.coerceIn(2, 3)),
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = 6.dp,
                        bottom = 28.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .testTag("browser_grid")
                ) {
                    if (state.isLoading || state.isPrefetchingFolderCovers) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            LiquidGlassSurface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                tintColor = GlassFillDark
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp)
                                            .clip(RoundedCornerShape(2.dp)),
                                        color = SkyAccent,
                                        trackColor = Color.White.copy(alpha = 0.12f)
                                    )
                                    state.folderCoverProgress?.let { msg ->
                                        Text(
                                            text = msg,
                                            style = MaterialTheme.typography.labelSmall.merge(
                                                TextStyle(fontFeatureSettings = "tnum")
                                            ),
                                            color = IceCyan,
                                            modifier = Modifier.padding(top = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (state.isAtRoot && recentHistory.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            RecentHistorySection(
                                history = recentHistory,
                                onPlayHistory = onPlayHistory
                            )
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) {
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
                                    LiquidGlassPill(
                                        label = "重试",
                                        selected = true,
                                        onClick = { viewModel.refreshCurrentFolder() }
                                    )
                                }
                            }
                        }
                    }

                    if (state.displayItems.isEmpty() && !state.isLoading) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            LiquidGlassSurface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                shape = RoundedCornerShape(22.dp),
                                tintColor = GlassFillDark
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 36.dp, horizontal = 20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Movie,
                                        contentDescription = null,
                                        tint = TextSecondary,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = if (state.rawItems.isNotEmpty()) {
                                            "当前文件夹文件已被 BT 过滤规则隐藏（原 ${state.rawItems.size} 项）"
                                        } else {
                                            "空文件夹"
                                        },
                                        color = TextSecondary,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    if (state.rawItems.isNotEmpty() && state.settings.filterNonVideoFiles) {
                                        Spacer(modifier = Modifier.height(12.dp))
                                        LiquidGlassPill(
                                            label = "显示全部文件",
                                            selected = true,
                                            onClick = { viewModel.updateFilterNonVideo(false) }
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        items(state.displayItems, key = { it.id }) { item ->
                            if (item.isDirectory) {
                                FolderCard(
                                    folder = item,
                                    singleMainVideo = state.folderCoverMap[item.id],
                                    onOpenFolder = { viewModel.openFolder(item) },
                                    onQuickPlayVideo = onPlayVideo,
                                    modifier = Modifier.animateItem()
                                )
                            } else {
                                VideoCoverCard(
                                    item = item,
                                    onClick = { onPlayVideo(item) },
                                    modifier = Modifier.animateItem()
                                )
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
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp), color = SkyAccent)
                                } else {
                                    LiquidGlassPill(
                                        label = "加载更多",
                                        selected = false,
                                        onClick = { viewModel.loadMore() }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSettingsSheet) {
        BrowserSettingsSheet(
            credential = credential,
            settings = state.settings,
            updateState = updateState,
            onDismiss = { showSettingsSheet = false },
            onToggleFilterNonVideo = viewModel::updateFilterNonVideo,
            onSelectMinSizeMb = viewModel::updateMinVideoSizeMb,
            onToggleFolderImageCover = viewModel::updateUseFolderImageCover,
            onTogglePreferOriginal = viewModel::updatePreferOriginal,
            onSelectLongPressSpeed = viewModel::updateLongPressBoostSpeed,
            onSelectSort = viewModel::updateSort,
            onCheckForUpdate = {
                if (updateState.latestRelease != null) {
                    showSettingsSheet = false
                }
                onCheckForUpdate()
            },
            onClearCoverCache = {
                viewModel.clearCoverCache()
                showSettingsSheet = false
            },
            onLogout = {
                showSettingsSheet = false
                viewModel.logout(onRequireLogin)
            }
        )
    }

    state.riskControlUrl?.let { url ->
        RiskControlWebDialog(
            verifyUrl = url,
            credential = credential,
            onDismiss = viewModel::dismissRiskControl,
            onVerifiedRetry = viewModel::retryAfterRiskControl
        )
    }
}

@Composable
private fun BreadcrumbBar(
    breadcrumbs: List<BreadcrumbEntry>,
    onClick: (Int) -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        itemsIndexed(breadcrumbs) { idx, entry ->
            val isLast = idx == breadcrumbs.lastIndex
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (isLast) SkyAccent.copy(alpha = 0.22f) else GlassFillSubtle)
                        .border(
                            width = 1.dp,
                            color = if (isLast) SkyAccent.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(50)
                        )
                        .clickable(enabled = !isLast) { onClick(idx) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = entry.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isLast) IceCyan else TextSecondary,
                        fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal
                    )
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
    onPlayHistory: (PlaybackHistoryEntity) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 4.dp, bottom = 10.dp, top = 2.dp)
        ) {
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
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(history.take(10), key = { it.pickCode }) { entry ->
                LiquidGlassSurface(
                    modifier = Modifier.width(224.dp),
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
                                    .height(34.dp)
                                    .align(Alignment.BottomCenter)
                                    .background(
                                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))
                                    )
                            )
                            Text(
                                text = BtFolderProcessor.formatTimeMs(entry.positionMs),
                                color = Color.White,
                                style = MicroBadgeTextStyle,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(7.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(GlassFillHud)
                                    .border(0.75.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                            if (entry.durationMs > 0L) {
                                val progress = (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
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
    onOpenFolder: () -> Unit,
    onQuickPlayVideo: (CloudItem) -> Unit,
    modifier: Modifier = Modifier
) {
    LiquidGlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        tintColor = GlassFillDark,
        onClick = onOpenFolder
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                    .background(Color(0x28050A14)),
                contentAlignment = Alignment.Center
            ) {
                val coverModel: Any? = singleMainVideo?.let { v ->
                    v.localCoverPath?.let { File(it) } ?: v.thumbUrl.takeIf { it.isNotBlank() }
                }
                if (coverModel != null) {
                    AsyncImage(
                        model = coverModel,
                        contentDescription = folder.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.12f), Color.Black.copy(alpha = 0.58f))
                                )
                            )
                    )
                    // Liquid Glass 1-tap Play Orb for single-video BT folder
                    LiquidGlassIconButton(
                        icon = Icons.Default.PlayArrow,
                        contentDescription = "一键播放",
                        onClick = { onQuickPlayVideo(singleMainVideo) },
                        size = 36.dp,
                        iconSize = 20.dp,
                        tint = Color.White,
                        active = true,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                    )
                    Text(
                        text = "文件夹",
                        color = Color.White,
                        style = MicroBadgeTextStyle,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(7.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(GlassFillHud)
                            .border(0.75.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(VipAmber.copy(alpha = 0.14f))
                            .border(1.dp, VipAmber.copy(alpha = 0.35f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = null,
                            tint = VipAmber,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
                Text(
                    text = folder.name,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                    lineHeight = 16.sp
                )
                if (singleMainVideo != null) {
                    Text(
                        text = BtFolderProcessor.formatFileSize(singleMainVideo.sizeBytes),
                        style = MaterialTheme.typography.labelSmall.merge(
                            TextStyle(fontFeatureSettings = "tnum")
                        ),
                        color = IceCyan,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoCoverCard(
    item: CloudItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    LiquidGlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        tintColor = GlassFillDark,
        onClick = onClick
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                    .background(Color(0xFF0A101B))
            ) {
                val coverModel: Any? = item.localCoverPath?.let { File(it) }
                    ?: item.thumbUrl.takeIf { it.isNotBlank() }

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
                            .size(36.dp)
                            .align(Alignment.Center)
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)))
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
                            .padding(7.dp)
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

                // Bottom-left size badge (tabular)
                val sizeLabel = BtFolderProcessor.formatFileSize(item.sizeBytes)
                if (sizeLabel.isNotBlank()) {
                    Text(
                        text = sizeLabel,
                        color = Color.White.copy(alpha = 0.94f),
                        style = MicroBadgeTextStyle,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 7.dp, vertical = 7.dp)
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
                            .padding(horizontal = 7.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(GlassFillHud)
                            .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 3.dp)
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

            Text(
                text = item.name,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
                lineHeight = 16.sp,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BrowserSettingsSheet(
    credential: Pan115Credential,
    settings: UserSettings,
    updateState: UpdateUiState,
    onDismiss: () -> Unit,
    onToggleFilterNonVideo: (Boolean) -> Unit,
    onSelectMinSizeMb: (Int) -> Unit,
    onToggleFolderImageCover: (Boolean) -> Unit,
    onTogglePreferOriginal: (Boolean) -> Unit,
    onSelectLongPressSpeed: (Float) -> Unit,
    onSelectSort: (FileSortOrder, Boolean) -> Unit,
    onCheckForUpdate: () -> Unit,
    onClearCoverCache: () -> Unit,
    onLogout: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0B1322),
        scrimColor = Color.Black.copy(alpha = 0.68f),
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
                .padding(horizontal = 20.dp, vertical = 4.dp)
        ) {
            Text(
                text = "账号与 BT 浏览设置",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "当前账号：${credential.userName.ifBlank { credential.uid.substringBefore('_') }}  ·  ${if (credential.isVip) "115 会员" else "普通账号"}（${credential.loginApp}）",
                style = MaterialTheme.typography.bodySmall,
                color = VipAmber
            )

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
            Spacer(modifier = Modifier.height(10.dp))

            SettingSwitchRow(
                title = "过滤 BT 杂文件与 Sample 小片",
                subtitle = "隐藏 .txt/.nfo/图片 和小于阈值的宣传片段",
                checked = settings.filterNonVideoFiles,
                onCheckedChange = onToggleFilterNonVideo
            )

            AnimatedVisibility(
                visible = settings.filterNonVideoFiles,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(modifier = Modifier.padding(top = 6.dp, bottom = 10.dp)) {
                    Text(
                        text = "最小视频体积阈值",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(0, 20, 50, 100, 200).forEach { mb ->
                            LiquidGlassPill(
                                label = if (mb == 0) "不限" else "${mb}MB",
                                selected = settings.minVideoSizeMb == mb,
                                onClick = { onSelectMinSizeMb(mb) }
                            )
                        }
                    }
                }
            }

            SettingSwitchRow(
                title = "同目录 BT 海报作为兜底封面",
                subtitle = "视频无缩略图时自动使用文件夹内的 poster/cover 大图",
                checked = settings.useFolderImageAsCover,
                onCheckedChange = onToggleFolderImageCover
            )

            SettingSwitchRow(
                title = "默认优先原画直链播放",
                subtitle = "关闭则默认优先播放 115 云端转码 m3u8（更省流量）",
                checked = settings.preferOriginalQuality,
                onCheckedChange = onTogglePreferOriginal
            )

            Text(
                text = "长按画面加速默认倍速",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                modifier = Modifier.padding(top = 12.dp, bottom = 8.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(2.0f, 3.0f, 4.0f).forEach { spd ->
                    LiquidGlassPill(
                        label = BoostSpeedHelper.formatSpeed(spd),
                        selected = settings.longPressBoostSpeed == spd,
                        accentColor = VipAmber,
                        onClick = { onSelectLongPressSpeed(spd) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "目录排序方式",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FileSortOrder.entries.forEach { order ->
                    LiquidGlassPill(
                        label = order.label,
                        selected = settings.sortOrder == order,
                        onClick = { onSelectSort(order, settings.sortAscending) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
            Spacer(modifier = Modifier.height(14.dp))

            // In-App Update Check Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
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

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
            Spacer(modifier = Modifier.height(14.dp))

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
                    label = "退出登录",
                    selected = false,
                    destructive = true,
                    icon = Icons.AutoMirrored.Filled.Logout,
                    minHeight = 44.dp,
                    onClick = onLogout,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(22.dp))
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = TextPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        LiquidGlassSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
