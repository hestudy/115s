package com.pan115.player.ui.login

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.pan115.player.data.model.LoginApp
import com.pan115.player.data.model.Pan115Constants
import com.pan115.player.ui.theme.EmeraldOk
import com.pan115.player.ui.theme.GlassFillDark
import com.pan115.player.ui.theme.GlassFillElevated
import com.pan115.player.ui.theme.IceCyan
import com.pan115.player.ui.theme.LiquidAuroraBackdrop
import com.pan115.player.ui.theme.LiquidGlassIconButton
import com.pan115.player.ui.theme.LiquidGlassPill
import com.pan115.player.ui.theme.LiquidGlassSurface
import com.pan115.player.ui.theme.LiquidGlassToast
import com.pan115.player.ui.theme.LiquidSegmentedControl
import com.pan115.player.ui.theme.LiquidViolet
import com.pan115.player.ui.theme.SegmentedTabItem
import com.pan115.player.ui.theme.SkyAccent
import com.pan115.player.ui.theme.TextPrimary
import com.pan115.player.ui.theme.TextSecondary
import com.pan115.player.ui.theme.VipAmber
import com.pan115.player.ui.update.UpdateUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@Composable
fun LoginScreen(
    viewModel: LoginViewModel,
    updateState: UpdateUiState = UpdateUiState(),
    initialNotice: String? = null,
    onConsumeNotice: () -> Unit = {},
    onOpenUpdateDialog: () -> Unit = {},
    onLoginSuccess: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var toastMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(initialNotice) {
        if (!initialNotice.isNullOrBlank()) {
            toastMessage = initialNotice
            onConsumeNotice()
        }
    }

    LaunchedEffect(state.isLoggedIn) {
        if (state.isLoggedIn) {
            onLoginSuccess()
        }
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == 0) {
            viewModel.resumePollingIfNeeded()
        } else {
            viewModel.stopPolling()
        }
    }

    DisposableEffect(lifecycleOwner, selectedTab) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> if (selectedTab == 0) viewModel.resumePollingIfNeeded()
                Lifecycle.Event.ON_STOP -> viewModel.stopPolling()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = selectedTab != 0) {
        selectedTab = 0
    }

    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            delay(2600L)
            toastMessage = null
        }
    }

    val tabs = remember {
        listOf(
            SegmentedTabItem("扫码登录", Icons.Default.QrCodeScanner, "tab_qr_login"),
            SegmentedTabItem("网页登录", Icons.Default.Web, "tab_web_login")
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LiquidAuroraBackdrop(intensity = 1.1f)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Hero Header with glowing glass emblem + optional non-blocking update pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassSurface(
                    modifier = Modifier.size(46.dp),
                    shape = RoundedCornerShape(15.dp),
                    tintColor = SkyAccent.copy(alpha = 0.22f),
                    accentTint = IceCyan,
                    highlightIntensity = 1.25f,
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = IceCyan,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "115s 私人影院",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = "液态视界 · 原画直链 · 实时帧预览",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                updateState.latestRelease?.let { release ->
                    LiquidGlassPill(
                        label = "更新 ${release.tagName}",
                        selected = true,
                        icon = Icons.Default.SystemUpdate,
                        minHeight = 34.dp,
                        horizontalPadding = 11.dp,
                        onClick = onOpenUpdateDialog,
                        modifier = Modifier.testTag("btn_login_update_badge")
                    )
                }
            }

            // Spring-animated floating Liquid Glass Segmented Control
            LiquidSegmentedControl(
                items = tabs,
                selectedIndex = selectedTab,
                onSelect = { idx ->
                    selectedTab = idx
                },
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    val forward = targetState > initialState
                    val slideIn = slideInHorizontally(animationSpec = tween(280, easing = FastOutSlowInEasing)) {
                        if (forward) it / 4 else -it / 4
                    } + fadeIn(tween(240))
                    val slideOut = slideOutHorizontally(animationSpec = tween(220)) {
                        if (forward) -it / 5 else it / 5
                    } + fadeOut(tween(180))
                    slideIn togetherWith slideOut
                },
                label = "login_tab_transition",
                modifier = Modifier.weight(1f)
            ) { tab ->
                if (tab == 0) {
                    QrLoginContent(
                        state = state,
                        onSelectApp = viewModel::selectLoginApp,
                        onRefreshQr = viewModel::startNewQrSession,
                        onToast = { toastMessage = it }
                    )
                } else {
                    WebViewLoginContent(
                        errorMessage = state.errorMessage,
                        onCookiesCaptured = viewModel::importWebViewCookies
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = toastMessage != null,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(200)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 22.dp)
        ) {
            LiquidGlassToast(
                message = toastMessage.orEmpty(),
                icon = Icons.Default.CheckCircle,
                accentColor = EmeraldOk
            )
        }
    }
}

@Composable
private fun QrLoginContent(
    state: LoginUiState,
    onSelectApp: (LoginApp) -> Unit,
    onRefreshQr: () -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val infinite = rememberInfiniteTransition(label = "qr_halo")
    val haloBreath by infinite.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "qr_halo_alpha"
    )
    val qrScale by animateFloatAsState(
        targetValue = if (state.qrBitmap != null) 1.0f else 0.92f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "qr_bitmap_scale"
    )

    val slotRows = remember {
        listOf(
            listOf(LoginApp.ALIPAY_MINI to "支付宝小程序", LoginApp.TV to "TV 电视端"),
            listOf(LoginApp.WECHAT_MINI to "微信小程序", LoginApp.WEB to "网页端")
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Balanced 2x2 Terminal Slot Selector Card (eliminates orphan 4th chip)
        LiquidGlassSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            tintColor = GlassFillDark
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "选择独立终端槽位",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    slotRows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { (app, shortLabel) ->
                                LiquidGlassPill(
                                    label = shortLabel,
                                    selected = state.selectedApp == app,
                                    minHeight = 38.dp,
                                    onClick = { onSelectApp(app) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = state.selectedApp.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = VipAmber
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Liquid Halo + Glass Frame around crisp white scannable QR card
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                SkyAccent.copy(alpha = 0.26f * haloBreath),
                                LiquidViolet.copy(alpha = 0.13f * haloBreath),
                                Color.Transparent
                            ),
                            radius = size.maxDimension * 0.70f
                        ),
                        radius = size.maxDimension * 0.70f
                    )
                }
        ) {
            LiquidGlassSurface(
                modifier = Modifier
                    .size(264.dp)
                    .testTag("qr_code_box"),
                shape = RoundedCornerShape(26.dp),
                tintColor = GlassFillElevated,
                highlightIntensity = 1.3f,
                onClick = if (state.qrPhase == QrUiPhase.EXPIRED || state.qrPhase == QrUiPhase.ERROR) {
                    onRefreshQr
                } else {
                    null
                },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(234.dp)
                        .graphicsLayer {
                            scaleX = qrScale
                            scaleY = qrScale
                        }
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    when (state.qrPhase) {
                        QrUiPhase.LOADING, QrUiPhase.LOGGING_IN -> {
                            CircularProgressIndicator(color = SkyAccent, strokeWidth = 3.dp)
                        }
                        QrUiPhase.WAITING_SCAN, QrUiPhase.SCANNED_CONFIRM -> {
                            val bmp = state.qrBitmap
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "115 登录二维码",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(12.dp)
                                )
                            }
                            if (state.qrPhase == QrUiPhase.SCANNED_CONFIRM) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color(0xCC060B14)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = EmeraldOk,
                                            modifier = Modifier.size(52.dp)
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text(
                                            text = "已扫码，请在手机确认",
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                        QrUiPhase.EXPIRED, QrUiPhase.ERROR -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "刷新二维码",
                                    tint = Color(0xFF0F172A),
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = if (state.qrPhase == QrUiPhase.EXPIRED) "二维码已失效\n轻触刷新" else "加载失败\n轻触重试",
                                    color = Color(0xFF0F172A),
                                    textAlign = TextAlign.Center,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Status pill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(GlassFillDark)
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(50))
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        when (state.qrPhase) {
                            QrUiPhase.SCANNED_CONFIRM, QrUiPhase.LOGGING_IN -> EmeraldOk
                            QrUiPhase.ERROR, QrUiPhase.EXPIRED -> MaterialTheme.colorScheme.error
                            else -> SkyAccent
                        }
                    )
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = state.statusMessage,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                modifier = Modifier.testTag("qr_status_text")
            )
        }

        if (!state.errorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = state.errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Balanced dual action row: Save QR (for single-phone 115 scanning) + Refresh QR
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LiquidGlassPill(
                label = "保存二维码",
                selected = state.qrBitmap != null &&
                    (state.qrPhase == QrUiPhase.WAITING_SCAN || state.qrPhase == QrUiPhase.SCANNED_CONFIRM),
                enabled = state.qrBitmap != null &&
                    (state.qrPhase == QrUiPhase.WAITING_SCAN || state.qrPhase == QrUiPhase.SCANNED_CONFIRM),
                icon = Icons.Default.Download,
                minHeight = 42.dp,
                onClick = {
                    val bmp = state.qrBitmap ?: return@LiquidGlassPill
                    scope.launch {
                        val message = when (saveOrShareQrBitmap(context, bmp)) {
                            QrSaveResult.SAVED -> "已保存至相册，去 115 扫码确认后切回即可自动登录"
                            QrSaveResult.SHARED -> "已调起分享，扫码确认后切回即可自动登录"
                            QrSaveResult.FAILED -> "保存或分享二维码失败，请重试"
                        }
                        onToast(message)
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("btn_save_qr")
            )
            LiquidGlassPill(
                label = "刷新二维码",
                selected = false,
                icon = Icons.Default.Refresh,
                minHeight = 42.dp,
                onClick = onRefreshQr,
                modifier = Modifier
                    .weight(1f)
                    .testTag("btn_refresh_qr")
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        LiquidGlassSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            tintColor = GlassFillDark,
            highlightIntensity = 0.7f
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = IceCyan,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(17.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "凭证仅存本机私有存储，App 仅在手动浏览目录与播放视频时按低频限流请求 115，不进行全盘后台扫描。",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    lineHeight = 18.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebViewLoginContent(
    errorMessage: String?,
    onCookiesCaptured: (rawCookies: String, userAgent: String, isAutoCapture: Boolean) -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var capturedUa by remember { mutableStateOf(Pan115Constants.WEBVIEW_USER_AGENT) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isPageCommitted by remember { mutableStateOf(false) }
    var webLoadError by remember { mutableStateOf<String?>(null) }

    fun tryAutoImportCookies() {
        val cookies = collectWebView115Cookies()
        if (cookies.contains("UID=") && cookies.contains("CID=") && cookies.contains("SEID=")) {
            runCatching { CookieManager.getInstance().flush() }
            onCookiesCaptured(cookies, capturedUa, true)
        }
    }

    BackHandler(enabled = canGoBack) {
        webViewRef?.goBack()
    }

    // Periodically inspect WebView cookies so XHR/SPA QR logins on 115.com are captured immediately
    // even before a full navigation completes.
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            tryAutoImportCookies()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    webViewRef?.onResume()
                    webViewRef?.resumeTimers()
                    tryAutoImportCookies()
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    runCatching { CookieManager.getInstance().flush() }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { CookieManager.getInstance().flush() }
            webViewRef?.let { wv ->
                wv.stopLoading()
                wv.destroy()
            }
            webViewRef = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 4.dp)
    ) {
        LiquidGlassSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            tintColor = GlassFillElevated
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LiquidGlassIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "网页后退",
                    onClick = { webViewRef?.goBack() },
                    enabled = canGoBack,
                    size = 34.dp,
                    touchTargetSize = 44.dp,
                    iconSize = 17.dp
                )
                LiquidGlassIconButton(
                    icon = Icons.Default.Refresh,
                    contentDescription = "刷新网页",
                    onClick = {
                        webLoadError = null
                        isPageCommitted = false
                        webViewRef?.reload()
                    },
                    size = 34.dp,
                    touchTargetSize = 44.dp,
                    iconSize = 17.dp
                )
                Text(
                    text = errorMessage ?: "登录后自动导入，也可手动导入",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (errorMessage != null) MaterialTheme.colorScheme.error else TextSecondary,
                    maxLines = 2,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp)
                )
                LiquidGlassPill(
                    label = "导入登录态",
                    selected = true,
                    minHeight = 36.dp,
                    onClick = {
                        runCatching { CookieManager.getInstance().flush() }
                        val cookies = collectWebView115Cookies()
                        onCookiesCaptured(cookies, capturedUa, false)
                    },
                    modifier = Modifier.testTag("btn_import_webview_cookies")
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LiquidGlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(20.dp),
            tintColor = GlassFillDark
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp))
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setBackgroundColor(AndroidColor.parseColor("#0B1322"))
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.setSupportZoom(true)
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            settings.userAgentString = Pan115Constants.WEBVIEW_USER_AGENT
                            capturedUa = settings.userAgentString
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                    if (newProgress >= 35) {
                                        isPageCommitted = true
                                    }
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    super.onPageStarted(view, url, favicon)
                                    tryAutoImportCookies()
                                }

                                override fun onPageCommitVisible(view: WebView?, url: String?) {
                                    super.onPageCommitVisible(view, url)
                                    isPageCommitted = true
                                    webLoadError = null
                                }

                                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                    super.doUpdateVisitedHistory(view, url, isReload)
                                    canGoBack = view?.canGoBack() == true
                                    tryAutoImportCookies()
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    isPageCommitted = true
                                    canGoBack = view?.canGoBack() == true
                                    // 115.com's desktop page locks viewport to initial-scale=1.0, user-scalable=no,
                                    // which clips the login entry off-screen on phones; relax viewport so the full
                                    // page fits cleanly and supports pinch-zoom.
                                    if (url != null && url.contains("115.com")) {
                                        view?.evaluateJavascript(
                                            "(function(){var m=document.querySelector('meta[name=viewport]');if(m){m.setAttribute('content','width=1180,user-scalable=yes');}})();",
                                            null
                                        )
                                    }
                                    tryAutoImportCookies()
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: android.webkit.WebResourceRequest?,
                                    error: android.webkit.WebResourceError?
                                ) {
                                    super.onReceivedError(view, request, error)
                                    if (request?.isForMainFrame == true) {
                                        webLoadError = "网页加载失败，请检查网络后重试"
                                        isPageCommitted = true
                                    }
                                }
                            }
                            webViewRef = this
                            loadUrl("https://115.com/")
                        }
                    }
                )

                // Flush top progress bar cleanly clipped inside the WebView glass card
                if (loadProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { loadProgress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .align(Alignment.TopCenter),
                        color = SkyAccent,
                        trackColor = Color.Transparent,
                        gapSize = 0.dp,
                        drawStopIndicator = {}
                    )
                }

                if (!isPageCommitted && webLoadError == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xD908101E)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(
                                color = SkyAccent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "正在加载 115 登录页...",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }

                if (webLoadError != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xE608101E)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Text(
                                text = webLoadError.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            LiquidGlassPill(
                                label = "重新加载",
                                selected = true,
                                icon = Icons.Default.Refresh,
                                onClick = {
                                    webLoadError = null
                                    isPageCommitted = false
                                    webViewRef?.reload()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

private enum class QrSaveResult {
    SAVED, SHARED, FAILED
}

private fun collectWebView115Cookies(): String {
    val cm = CookieManager.getInstance()
    val merged = linkedMapOf<String, String>()
    val urls = listOf("https://115.com", "https://passportapi.115.com", "https://webapi.115.com")
    for (url in urls) {
        val raw = runCatching { cm.getCookie(url) }.getOrNull().orEmpty()
        raw.split(";").forEach { part ->
            val idx = part.indexOf('=')
            if (idx > 0) {
                val key = part.substring(0, idx).trim()
                val value = part.substring(idx + 1).trim()
                if (key.isNotEmpty() && value.isNotEmpty()) {
                    merged[key] = value
                }
            }
        }
    }
    return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
}

/**
 * Saves the QR code with a generous white quiet-zone border to the gallery (API 29+ zero-permission),
 * or falls back to a system share sheet on older Android versions.
 */
private suspend fun saveOrShareQrBitmap(context: Context, qrBitmap: Bitmap): QrSaveResult = withContext(Dispatchers.IO) {
    val padding = (qrBitmap.width * 0.14f).toInt().coerceAtLeast(48)
    val outSize = qrBitmap.width + padding * 2
    val framed = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(framed)
    canvas.drawColor(AndroidColor.WHITE)
    canvas.drawBitmap(qrBitmap, padding.toFloat(), padding.toFloat(), null)

    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val fileName = "115s_login_qr_${System.currentTimeMillis()}.png"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/115s")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { out ->
                    framed.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                return@withContext QrSaveResult.SAVED
            }
        }

        // Fallback: share via FileProvider
        val qrDir = File(context.cacheDir, "qr").apply { mkdirs() }
        val file = File(qrDir, "115s_login_qr.png")
        FileOutputStream(file).use { out ->
            framed.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val shareUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        withContext(Dispatchers.Main) {
            context.startActivity(Intent.createChooser(shareIntent, "保存或分享 115 登录二维码"))
        }
        QrSaveResult.SHARED
    } catch (_: Exception) {
        QrSaveResult.FAILED
    } finally {
        framed.recycle()
    }
}
