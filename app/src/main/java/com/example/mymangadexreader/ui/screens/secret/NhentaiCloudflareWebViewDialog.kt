package com.example.mymangadexreader.ui.screens.secret

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Done
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.mymangadexreader.data.secret.SecretAuthManager

private fun extractCookieValue(cookieHeader: String?, name: String): String? {
    if (cookieHeader.isNullOrBlank()) return null
    return cookieHeader.split(";")
        .map { it.trim() }
        .firstOrNull { it.startsWith("$name=") }
        ?.substringAfter("$name=")
        ?.takeIf { it.isNotBlank() }
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun NhentaiCloudflareWebViewDialog(
    onDismiss: () -> Unit,
    onCompleted: (foundClearance: Boolean) -> Unit
) {
    var currentUrl by remember { mutableStateOf("https://nhentai.net/") }
    var progress by remember { mutableIntStateOf(0) }
    var capturedUserAgent by remember { mutableStateOf<String?>(null) }

    val finishAndSave: () -> Unit = {
        val rawCookie = CookieManager.getInstance().getCookie("https://nhentai.net")
        val cf = extractCookieValue(rawCookie, "cf_clearance")
        SecretAuthManager.saveCloudflareSession(cf, capturedUserAgent)
        onCompleted(cf != null)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("Xác thực kết nối", fontWeight = FontWeight.Bold)
                            Text(
                                text = currentUrl,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Đóng")
                        }
                    },
                    actions = {
                        TextButton(onClick = finishAndSave) {
                            Icon(Icons.Default.Done, contentDescription = null)
                            Text("Xong")
                        }
                    }
                )
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                if (progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        CookieManager.getInstance().setAcceptCookie(true)
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            capturedUserAgent = settings.userAgentString
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    if (!url.isNullOrBlank()) currentUrl = url
                                    val rawCookie = CookieManager.getInstance().getCookie("https://nhentai.net")
                                    val cf = extractCookieValue(rawCookie, "cf_clearance")
                                    if (!cf.isNullOrBlank()) {
                                        SecretAuthManager.saveCloudflareSession(cf, settings.userAgentString)
                                    }
                                }
                            }
                            loadUrl("https://nhentai.net/")
                        }
                    }
                )
            }
        }
    }
}
