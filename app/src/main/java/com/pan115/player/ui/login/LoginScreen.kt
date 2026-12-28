package com.pan115.player.ui.login

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.pan115.player.data.model.LoginApp
import com.pan115.player.data.model.Pan115Constants
import com.pan115.player.ui.theme.EmeraldOk
import com.pan115.player.ui.theme.GlassFillDark
import com.pan115.player.ui.theme.GlassFillElevated
import com.pan115.player.ui.theme.IceCyan
import com.pan115.player.ui.theme.LiquidAuroraBackdrop
import com.pan115.player.ui.theme.LiquidGlassPill
import com.pan115.player.ui.theme.LiquidGlassSurface
import com.pan115.player.ui.theme.LiquidSegmentedControl
import com.pan115.player.ui.theme.LiquidViolet
import com.pan115.player.ui.theme.SegmentedTabItem
import com.pan115.player.ui.theme.SkyAccent
import com.pan115.player.ui.theme.TextPrimary
import com.pan115.player.ui.theme.TextSecondary
import com.pan115.player.ui.theme.VipAmber

@Composable
fun LoginScreen(
    viewModel: LoginViewModel,
    onLoginSuccess: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(state.isLoggedIn) {
        if (state.isLoggedIn) {
            onLoginSuccess()
        }
    }

    val tabs = remember {
        listOf(
            SegmentedTabItem("扫码登录", Icons.Default.QrCodeScanner, "tab_qr_login"),
            SegmentedTabItem("网页登录", Icons.Default.Web, "tab_web_login")
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LiquidAuroraBackdrop(intensity = 1.15f)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Hero Header with glowing glass emblem
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassSurface(
                    modifier = Modifier.size(48.dp),
                    shape = RoundedCornerShape(16.dp),
                    tintColor = SkyAccent.copy(alpha = 0.22f),
                    accentTint = IceCyan,
                    highlightIntensity = 1.25f,
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = IceCyan,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column {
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
            }

            // Spring-animated floating Liquid Glass Segmented Control
            LiquidSegmentedControl(
                items = tabs,
                selectedIndex = selectedTab,
                onSelect = { idx ->
                    selectedTab = idx
                    if (idx == 0 && (state.qrPhase == QrUiPhase.EXPIRED || state.qrPhase == QrUiPhase.ERROR)) {
                        viewModel.startNewQrSession()
                    }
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
                        onRefreshQr = viewModel::startNewQrSession
                    )
                } else {
                    WebViewLoginContent(
                        errorMessage = state.errorMessage,
                        onCookiesCaptured = viewModel::importWebViewCookies
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QrLoginContent(
    state: LoginUiState,
    onSelectApp: (LoginApp) -> Unit,
    onRefreshQr: () -> Unit
) {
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
    val scanBeamY by infinite.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "qr_scan_beam"
    )
    val qrScale by animateFloatAsState(
        targetValue = if (state.qrBitmap != null) 1.0f else 0.92f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "qr_bitmap_scale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Frosted Terminal Slot Selector Card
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
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(LoginApp.ALIPAY_MINI, LoginApp.TV, LoginApp.WECHAT_MINI, LoginApp.WEB).forEach { app ->
                        LiquidGlassPill(
                            label = app.displayName,
                            selected = state.selectedApp == app,
                            onClick = { onSelectApp(app) }
                        )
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

        Spacer(modifier = Modifier.height(22.dp))

        // Liquid Halo + Glass Frame around crisp white scannable QR card
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                SkyAccent.copy(alpha = 0.28f * haloBreath),
                                LiquidViolet.copy(alpha = 0.14f * haloBreath),
                                Color.Transparent
                            ),
                            radius = size.maxDimension * 0.72f
                        ),
                        radius = size.maxDimension * 0.72f
                    )
                }
        ) {
            LiquidGlassSurface(
                modifier = Modifier
                    .size(286.dp)
                    .testTag("qr_code_box"),
                shape = RoundedCornerShape(28.dp),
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
                        .size(252.dp)
                        .graphicsLayer {
                            scaleX = qrScale
                            scaleY = qrScale
                        }
                        .clip(RoundedCornerShape(20.dp))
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
                            // Subtle optical scanning sheen (very low opacity so scanning stays 100% reliable)
                            if (state.qrPhase == QrUiPhase.WAITING_SCAN) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .drawBehind {
                                            val beamTop = size.height * scanBeamY
                                            drawRect(
                                                brush = Brush.verticalGradient(
                                                    colors = listOf(
                                                        Color.Transparent,
                                                        SkyAccent.copy(alpha = 0.16f),
                                                        Color.Transparent
                                                    ),
                                                    startY = (beamTop - 28f).coerceAtLeast(0f),
                                                    endY = (beamTop + 28f).coerceAtMost(size.height)
                                                )
                                            )
                                        }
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
                                            modifier = Modifier.size(56.dp)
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
                                    modifier = Modifier.size(48.dp)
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

        Spacer(modifier = Modifier.height(18.dp))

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

        Spacer(modifier = Modifier.height(16.dp))

        LiquidGlassPill(
            label = "刷新二维码",
            selected = false,
            onClick = onRefreshQr,
            icon = Icons.Default.Refresh,
            modifier = Modifier.testTag("btn_refresh_qr")
        )

        Spacer(modifier = Modifier.height(20.dp))

        LiquidGlassSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            tintColor = GlassFillDark,
            highlightIntensity = 0.7f
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = IceCyan,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(18.dp)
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

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebViewLoginContent(
    errorMessage: String?,
    onCookiesCaptured: (rawCookies: String, userAgent: String) -> Unit
) {
    var capturedUa by remember { mutableStateOf(Pan115Constants.DEFAULT_USER_AGENT) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        LiquidGlassSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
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
                    text = errorMessage ?: "在下方网页登录 115 后将自动或点击导入",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (errorMessage != null) MaterialTheme.colorScheme.error else TextSecondary,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp)
                )
                LiquidGlassPill(
                    label = "导入登录态",
                    selected = true,
                    onClick = {
                        val cookies = CookieManager.getInstance().getCookie("https://115.com").orEmpty()
                        onCookiesCaptured(cookies, capturedUa)
                    }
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
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp)),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.userAgentString = Pan115Constants.DEFAULT_USER_AGENT
                        capturedUa = settings.userAgentString
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                val cookies = CookieManager.getInstance().getCookie("https://115.com").orEmpty()
                                if (cookies.contains("UID=") && cookies.contains("CID=") && cookies.contains("SEID=")) {
                                    onCookiesCaptured(cookies, capturedUa)
                                }
                            }
                        }
                        loadUrl("https://115.com/")
                    }
                }
            )
        }
    }
}
