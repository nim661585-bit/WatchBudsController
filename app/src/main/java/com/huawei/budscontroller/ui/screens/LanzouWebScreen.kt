package com.huawei.budscontroller.ui.screens

import android.content.Intent
import android.net.Uri
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONObject

/**
 * 蓝奏云备用下载页：在应用内打开分享链接，自动填入提取码并提交，
 * 让用户无需手动输入提取码即可看到文件列表。
 */
@Composable
fun LanzouWebScreen(url: String, extractCode: String) {
    val context = LocalContext.current
    val safeUrl = url.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
        ?: return

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            try {
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                    setDownloadListener { downloadUrl, _, _, _, _ ->
                        try {
                            ctx.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } catch (_: Exception) {
                            Toast.makeText(ctx, "无法打开下载链接", Toast.LENGTH_SHORT).show()
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                            if (extractCode.isBlank()) return
                            val quotedCode = JSONObject.quote(extractCode)
                            val js = """
                                (function(){
                                    if (window.__lanzouAutoFilled) return true;
                                    var el = document.getElementById('pwd');
                                    if (!el || typeof file !== 'function' || typeof jQuery === 'undefined') return false;
                                    try {
                                        el.value = $quotedCode;
                                        file();
                                        window.__lanzouAutoFilled = true;
                                        return true;
                                    } catch (e) { return false; }
                                })()
                            """.trimIndent()
                            var tries = 0
                            fun inject() {
                                if (tries >= 10) return
                                tries++
                                view?.evaluateJavascript(js) { result ->
                                    if (result != "true") {
                                        view.postDelayed({ inject() }, 300L)
                                    }
                                }
                            }
                            view?.postDelayed({ inject() }, 250L)
                        }
                    }
                    loadUrl(safeUrl)
                }
            } catch (_: Exception) {
                // 设备缺少 WebView 实现时降级到系统浏览器，并提示提取码
                try {
                    ctx.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                    if (extractCode.isNotBlank()) {
                        Toast.makeText(ctx, "提取码：$extractCode", Toast.LENGTH_LONG).show()
                    }
                } catch (_: Exception) {
                    Toast.makeText(ctx, "无法打开蓝奏云，请在浏览器访问分享链接", Toast.LENGTH_SHORT).show()
                }
                android.view.View(ctx)
            }
        }
    )
}
