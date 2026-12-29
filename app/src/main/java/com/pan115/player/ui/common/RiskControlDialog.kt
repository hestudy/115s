package com.pan115.player.ui.common

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pan115.player.data.model.Pan115Credential
import com.pan115.player.ui.theme.GlassFillDark
import com.pan115.player.ui.theme.GlassFillElevated
import com.pan115.player.ui.theme.IceCyan
import com.pan115.player.ui.theme.LiquidAuroraBackdrop
import com.pan115.player.ui.theme.LiquidGlassIconButton
import com.pan115.player.ui.theme.LiquidGlassPill
import com.pan115.player.ui.theme.LiquidGlassSurface
import com.pan115.player.ui.theme.SkyAccent
import com.pan115.player.ui.theme.TextPrimary
import com.pan115.player.ui.theme.TextSecondary

/**
 * Full-screen Liquid Glass WebView fallback when 115 triggers captcha / risk-control (errno 911).
 * Injects the exact same Cookie & User-Agent so passing the slide captcha unblocks the session.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RiskControlWebDialog(
    verifyUrl: String,
    credential: Pan115Credential,
    onDismiss: () -> Unit,
    onVerifiedRetry: () -> Unit
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { wv ->
                wv.stopLoading()
                wv.destroy()
            }
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            LiquidAuroraBackdrop(intensity = 0.7f, animate = false)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                LiquidGlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    tintColor = GlassFillElevated,
                    highlightIntensity = 1.15f
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LiquidGlassIconButton(
                                icon = Icons.Default.Close,
                                contentDescription = "取消安全验证",
                                onClick = onDismiss,
                                size = 36.dp,
                                touchTargetSize = 42.dp,
                                iconSize = 18.dp
                            )
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = null,
                                tint = IceCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "115 安全验证",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "通过下方滑块后点右侧重试",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            LiquidGlassIconButton(
                                icon = Icons.Default.Refresh,
                                contentDescription = "刷新验证页",
                                onClick = { webViewRef?.reload() },
                                size = 36.dp,
                                touchTargetSize = 42.dp,
                                iconSize = 17.dp
                            )
                            LiquidGlassPill(
                                label = "已完成",
                                selected = true,
                                icon = Icons.Default.Check,
                                minHeight = 36.dp,
                                onClick = onVerifiedRetry
                            )
                        }

                        if (loadProgress in 1..99) {
                            LinearProgressIndicator(
                                progress = { loadProgress / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.5.dp),
                                color = SkyAccent,
                                trackColor = Color.Transparent,
                                gapSize = 0.dp,
                                drawStopIndicator = {}
                            )
                        }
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
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.White),
                        factory = { ctx ->
                            val cookieManager = CookieManager.getInstance()
                            cookieManager.setAcceptCookie(true)
                            listOf(
                                "UID=${credential.uid}; Domain=.115.com; Path=/",
                                "CID=${credential.cid}; Domain=.115.com; Path=/",
                                "SEID=${credential.seid}; Domain=.115.com; Path=/",
                                "KID=${credential.kid}; Domain=.115.com; Path=/"
                            ).forEach { cookieManager.setCookie("https://115.com", it) }
                            cookieManager.flush()

                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.userAgentString = credential.userAgent
                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        loadProgress = newProgress
                                    }
                                }
                                webViewClient = WebViewClient()
                                webViewRef = this
                                loadUrl(verifyUrl)
                            }
                        }
                    )
                }
            }
        }
    }
}
