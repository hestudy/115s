package com.pan115.player.ui.update

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pan115.player.data.update.ApkInstallLaunchResult
import com.pan115.player.data.update.ApkInstaller
import com.pan115.player.data.update.AppReleaseInfo
import com.pan115.player.domain.BtFolderProcessor
import com.pan115.player.ui.theme.DangerRed
import com.pan115.player.ui.theme.EmeraldOk
import com.pan115.player.ui.theme.GlassFillDark
import com.pan115.player.ui.theme.IceCyan
import com.pan115.player.ui.theme.LiquidGlassPill
import com.pan115.player.ui.theme.LiquidGlassSurface
import com.pan115.player.ui.theme.LiquidMotion
import com.pan115.player.ui.theme.MicroBadgeTextStyle
import com.pan115.player.ui.theme.SkyAccent
import com.pan115.player.ui.theme.TextPrimary
import com.pan115.player.ui.theme.TextSecondary
import com.pan115.player.ui.theme.VipAmber

@Composable
fun LiquidUpdateDialogOverlay(
    uiState: UpdateUiState,
    onStartDownload: (AppReleaseInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onDismiss: () -> Unit,
    onInstallPermissionRequired: () -> Unit,
    onInstallError: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val dialogState = uiState.dialogState
    val isVisible = dialogState != UpdateDialogState.Hidden
    val dismissible = dialogState !is UpdateDialogState.Downloading && dialogState !is UpdateDialogState.Verifying
    var permissionRefreshTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner, isVisible) {
        if (!isVisible) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionRefreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = isVisible) {
        if (dismissible) {
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(tween(160)),
        exit = fadeOut(tween(130)),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.76f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (dismissible) {
                        onDismiss()
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .animateEnterExit(
                        enter = scaleIn(LiquidMotion.ShellSpring, initialScale = 0.92f) + fadeIn(tween(140)),
                        exit = scaleOut(tween(110), targetScale = 0.95f) + fadeOut(tween(110))
                    )
                    .padding(horizontal = 24.dp)
                    .testTag("update_dialog_card")
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
            ) {
                LiquidGlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(26.dp),
                    tintColor = Color(0xEE0D1627),
                    highlightIntensity = 1.15f
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        when (dialogState) {
                            UpdateDialogState.Hidden -> Unit

                            is UpdateDialogState.Available -> {
                                UpdateHeaderRow(
                                    title = "发现新版本",
                                    badge = "v${uiState.currentVersion} → ${dialogState.release.tagName}",
                                    accent = SkyAccent,
                                    icon = Icons.Default.SystemUpdate
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                ReleaseNotesBox(release = dialogState.release)
                                Spacer(modifier = Modifier.height(16.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    LiquidGlassPill(
                                        label = "稍后再说",
                                        selected = false,
                                        minHeight = 42.dp,
                                        onClick = onDismiss,
                                        modifier = Modifier.weight(1f)
                                    )
                                    LiquidGlassPill(
                                        label = "立即更新",
                                        selected = true,
                                        icon = Icons.Default.Download,
                                        minHeight = 42.dp,
                                        onClick = { onStartDownload(dialogState.release) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("btn_update_download_now")
                                    )
                                }
                            }

                            is UpdateDialogState.Downloading -> {
                                UpdateHeaderRow(
                                    title = "正在下载安装包",
                                    badge = dialogState.release.tagName,
                                    accent = SkyAccent,
                                    icon = Icons.Default.Download
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                LinearProgressIndicator(
                                    progress = { dialogState.progress.fraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = SkyAccent,
                                    trackColor = Color.White.copy(alpha = 0.14f),
                                    gapSize = 0.dp,
                                    drawStopIndicator = {}
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    val downloadedStr = BtFolderProcessor.formatFileSize(dialogState.progress.downloadedBytes)
                                        .ifBlank { "0 B" }
                                    val totalStr = BtFolderProcessor.formatFileSize(dialogState.progress.totalBytes)
                                        .ifBlank { "--" }
                                    Text(
                                        text = "$downloadedStr / $totalStr",
                                        style = MaterialTheme.typography.bodySmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                                        color = TextSecondary
                                    )
                                    Text(
                                        text = "${dialogState.progress.percent}%",
                                        style = MaterialTheme.typography.bodySmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                                        fontWeight = FontWeight.SemiBold,
                                        color = IceCyan
                                    )
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                                LiquidGlassPill(
                                    label = "取消下载",
                                    selected = false,
                                    destructive = true,
                                    minHeight = 42.dp,
                                    onClick = onCancelDownload,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            is UpdateDialogState.Verifying -> {
                                UpdateHeaderRow(
                                    title = "正在校验安装包",
                                    badge = dialogState.release.tagName,
                                    accent = IceCyan,
                                    icon = Icons.Default.SystemUpdate
                                )
                                Spacer(modifier = Modifier.height(18.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    CircularProgressIndicator(
                                        color = SkyAccent,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = "正在核对 SHA-256 完整性...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                            }

                            is UpdateDialogState.ReadyToInstall -> {
                                val canInstall = remember(permissionRefreshTick) {
                                    ApkInstaller.canRequestPackageInstalls(context)
                                }
                                val needsPermission = dialogState.needsPermissionPrompt && !canInstall
                                UpdateHeaderRow(
                                    title = "下载并校验完成",
                                    badge = dialogState.release.tagName,
                                    accent = EmeraldOk,
                                    icon = Icons.Default.CheckCircle
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = if (needsPermission) {
                                        "系统需要开启「允许安装未知应用」权限后才能安装更新，请在打开的系统设置中授权后返回点击「立即安装」。"
                                    } else {
                                        "安装包已通过完整性校验，点击下方按钮将直接调用系统安装器完成覆盖升级（保留你的登录态与封面缓存）。"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (needsPermission) VipAmber else TextSecondary,
                                    lineHeight = 18.sp
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    LiquidGlassPill(
                                        label = "稍后安装",
                                        selected = false,
                                        minHeight = 42.dp,
                                        onClick = onDismiss,
                                        modifier = Modifier.weight(1f)
                                    )
                                    LiquidGlassPill(
                                        label = if (needsPermission) "前往授权安装" else "立即安装",
                                        selected = true,
                                        accentColor = if (needsPermission) VipAmber else EmeraldOk,
                                        icon = Icons.Default.InstallMobile,
                                        minHeight = 42.dp,
                                        onClick = {
                                            when (val res = ApkInstaller.launchInstall(context, dialogState.apkFile)) {
                                                ApkInstallLaunchResult.Launched -> Unit
                                                is ApkInstallLaunchResult.RequiresInstallPermission -> {
                                                    onInstallPermissionRequired()
                                                    runCatching { context.startActivity(res.settingsIntent) }
                                                        .onFailure { onInstallError("无法打开系统安装权限页：${it.message}") }
                                                }
                                                is ApkInstallLaunchResult.Failed -> {
                                                    onInstallError(res.message)
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("btn_update_install_now")
                                    )
                                }
                            }

                            is UpdateDialogState.Error -> {
                                UpdateHeaderRow(
                                    title = "更新失败",
                                    badge = dialogState.release?.tagName ?: "ERROR",
                                    accent = DangerRed,
                                    icon = Icons.Default.ErrorOutline
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = dialogState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    lineHeight = 18.sp
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    LiquidGlassPill(
                                        label = "关闭",
                                        selected = false,
                                        minHeight = 42.dp,
                                        onClick = onDismiss,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (dialogState.release != null) {
                                        LiquidGlassPill(
                                            label = "重试下载",
                                            selected = true,
                                            minHeight = 42.dp,
                                            onClick = { onStartDownload(dialogState.release) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateHeaderRow(
    title: String,
    badge: String,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = badge,
            style = MicroBadgeTextStyle,
            color = accent,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(accent.copy(alpha = 0.16f))
                .border(0.75.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun ReleaseNotesBox(release: AppReleaseInfo) {
    val sizeText = BtFolderProcessor.formatFileSize(release.apkSizeBytes)
    val noteLines = remember(release.releaseNotes) {
        formatReleaseNotesForDisplay(release.releaseNotes)
            .lines()
            .filter { it.isNotBlank() }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(GlassFillDark)
            .border(0.75.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        if (sizeText.isNotBlank()) {
            Text(
                text = "安装包大小：$sizeText",
                style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                color = IceCyan
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 160.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            noteLines.forEach { line ->
                val isBullet = line.startsWith("• ")
                val body = if (isBullet) line.removePrefix("• ").trim() else line
                if (isBullet) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodySmall,
                            color = IceCyan,
                            modifier = Modifier.padding(end = 6.dp)
                        )
                        Text(
                            text = body,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            lineHeight = 19.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        lineHeight = 19.sp
                    )
                }
            }
        }
    }
}

/**
 * Cleans raw GitHub Release Markdown (bold markers, heading hashes, verbose compare URLs)
 * into concise, readable Chinese release bullets without orphan URL fragments.
 */
internal fun formatReleaseNotesForDisplay(raw: String): String {
    val compareRegex = Regex("""https?://github\.com/[^/\s]+/[^/\s]+/compare/([^\s]+)""")
    val lines = raw.lines()
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .mapNotNull { line ->
            val withoutMd = line
                .replace(Regex("""^#{1,6}\s*"""), "")
                .replace("**", "")
                .replace("__", "")
                .replace("`", "")
                .replace(Regex("""^[-*]\s+"""), "• ")
            if (withoutMd.equals("What's Changed", ignoreCase = true) ||
                withoutMd.equals("Changelog", ignoreCase = true)
            ) {
                return@mapNotNull null
            }
            val compareMatch = compareRegex.find(withoutMd)
            if (compareMatch != null) {
                val range = compareMatch.groupValues[1].replace("...", " → ")
                "• 完整版本变更：$range"
            } else {
                withoutMd
            }
        }
    return lines.joinToString("\n").ifBlank { "包含体验优化与问题修复，建议更新体验最新版本。" }
}
