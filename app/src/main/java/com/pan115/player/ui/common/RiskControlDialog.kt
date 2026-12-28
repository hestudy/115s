package com.pan115.player.ui.common

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pan115.player.data.model.Pan115Credential
import com.pan115.player.ui.theme.SlateCard

/**
 * Full-screen WebView fallback when 115 triggers captcha / risk-control (errno 911).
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
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SlateCard)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = onDismiss) {
                    Text("取消")
                }
                Text(
                    text = "完成 115 安全验证",
                    style = MaterialTheme.typography.titleSmall
                )
                Button(onClick = onVerifiedRetry) {
                    Text("已完成，重试")
                }
            }

            AndroidView(
                modifier = Modifier.fillMaxSize(),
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
                        webViewClient = WebViewClient()
                        loadUrl(verifyUrl)
                    }
                }
            )
        }
    }
}
