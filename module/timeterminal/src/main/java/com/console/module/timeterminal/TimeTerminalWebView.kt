package com.console.module.timeterminal

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.MediaStore
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.Toast
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat
import java.io.ByteArrayInputStream
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/**
 * 时间终端 WebView 薄壳（05 §4）：
 * 三重断网：blockNetworkLoads + AssetLoader 白名单 + HTML CSP connect-src 'none'；
 * JS 桥 AndroidTimeTerminal 仅 copyText / haptic / saveText。
 */
object TimeTerminalWeb {
    const val HOST = "timeterminal.appassets.androidplatform.net"
    const val ASSET_PREFIX = "/assets/timeterminal/"
    const val JS_BRIDGE = "AndroidTimeTerminal"

    fun startUrl(lang: String): String = "https://$HOST${ASSET_PREFIX}index.html?lang=$lang&env=plugin"
}

private class TimeTerminalBridge(private val context: Context) {

    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var released = false

    @JavascriptInterface
    fun copyText(text: String?) {
        if (released) return
        val t = (text ?: "").take(4096)
        main.post {
            if (released) return@post
            try {
                val cm = context.getSystemService(ClipboardManager::class.java)
                cm?.setPrimaryClip(ClipData.newPlainText("timeterminal", t))
            } catch (_: Throwable) {
            }
        }
    }

    @JavascriptInterface
    fun haptic(ms: Int) {
        if (released) return
        try {
            val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Vibrator::class.java)
            }
            if (v != null) {
                v.vibrate(
                    VibrationEffect.createOneShot(
                        ms.coerceIn(1, 500).toLong(),
                        VibrationEffect.DEFAULT_AMPLITUDE,
                    )
                )
            }
        } catch (_: Throwable) {
        }
    }

    @JavascriptInterface
    fun saveText(fileName: String?, content: String?) {
        val raw = content ?: return
        if (released || raw.length > 1_048_576) return
        val safe = sanitizeName(fileName ?: "export.txt")
        try {
            io.execute {
                val exported = try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val resolver = context.contentResolver
                        val values = ContentValues().apply {
                            put(MediaStore.Downloads.DISPLAY_NAME, safe)
                            put(MediaStore.Downloads.MIME_TYPE, if (safe.endsWith(".json", ignoreCase = true)) "application/json" else "text/plain")
                            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/TimeTerminal")
                            put(MediaStore.Downloads.IS_PENDING, 1)
                        }
                        val uri = checkNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values))
                        try {
                            checkNotNull(resolver.openOutputStream(uri)).use { it.write(raw.toByteArray()) }
                            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
                        } catch (e: Exception) {
                            resolver.delete(uri, null, null)
                            throw e
                        }
                        true
                    } else {
                        false
                    }
                } catch (_: Exception) {
                    false
                }
                main.post {
                    if (!released) {
                        val label = if (exported) R.string.timeterminal_exported else R.string.timeterminal_export_failed
                        Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        } catch (_: RejectedExecutionException) {
            // The owning WebView was destroyed while JS was dispatching the call.
        }
    }

    private fun sanitizeName(name: String): String {
        var n = name.replace("/", "_").replace("\\", "_").replace("\u0000", "_")
        if (n.contains("..")) n = n.replace("..", "_")
        if (n.isBlank()) n = "export.txt"
        return n.take(120)
    }

    fun release() {
        released = true
        main.removeCallbacksAndMessages(null)
        io.shutdown()
    }
}

internal class FileChooserHolder {
    var callback: ValueCallback<Array<Uri>>? = null
    fun onResult(uris: Array<Uri>?) {
        val pending = callback
        callback = null
        pending?.onReceiveValue(uris)
    }
}

@SuppressLint("SetJavaScriptEnabled")
internal fun createTimeTerminalWebView(
    context: Context,
    lang: String,
    theme: String,
    holder: FileChooserHolder,
    onFileChooser: (WebChromeClient.FileChooserParams) -> Unit,
): WebView {
    val bridge = TimeTerminalBridge(context)
    val webView = object : WebView(context) {
        override fun destroy() {
            stopLoading()
            removeJavascriptInterface(TimeTerminalWeb.JS_BRIDGE)
            bridge.release()
            super.destroy()
        }
    }
    val settings: WebSettings = webView.settings
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.blockNetworkLoads = true
    settings.blockNetworkImage = true
    settings.allowFileAccess = false
    settings.allowContentAccess = false
    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    settings.javaScriptCanOpenWindowsAutomatically = false
    settings.setSupportMultipleWindows(false)
    settings.mediaPlaybackRequiresUserGesture = true

    val loader = WebViewAssetLoader.Builder()
        .setDomain(TimeTerminalWeb.HOST)
        .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
        .build()

    webView.webViewClient = object : WebViewClientCompat() {
        override fun shouldInterceptRequest(
            view: WebView,
            request: WebResourceRequest,
        ): WebResourceResponse {
            val url = request.url
            val response = if (url.scheme == "https" && url.host == TimeTerminalWeb.HOST &&
                url.path?.startsWith(TimeTerminalWeb.ASSET_PREFIX) == true) {
                loader.shouldInterceptRequest(url)
            } else null
            return response ?: WebResourceResponse(
                "text/plain", "utf-8", 404, "Not Found", emptyMap(),
                ByteArrayInputStream(ByteArray(0)),
            )
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val url = request.url
            return url.scheme != "https" || url.host != TimeTerminalWeb.HOST ||
                url.path != "${TimeTerminalWeb.ASSET_PREFIX}index.html"
        }

        override fun onPageFinished(view: WebView, url: String) {
            if (Uri.parse(url).host == TimeTerminalWeb.HOST) {
                injectI18n(view, context, lang)
                view.evaluateJavascript("window.__ttSetSystemTheme && window.__ttSetSystemTheme('$theme')", null)
            }
        }
    }

    webView.webChromeClient = object : WebChromeClient() {
        override fun onShowFileChooser(
            webView: WebView,
            filePathCallback: ValueCallback<Array<Uri>>,
            fileChooserParams: FileChooserParams,
        ): Boolean {
            holder.onResult(null)
            holder.callback = filePathCallback
            try {
                onFileChooser(fileChooserParams)
            } catch (_: android.content.ActivityNotFoundException) {
                holder.onResult(null)
            } catch (_: SecurityException) {
                holder.onResult(null)
            }
            return true
        }
    }

    webView.addJavascriptInterface(bridge, TimeTerminalWeb.JS_BRIDGE)
    webView.loadUrl(TimeTerminalWeb.startUrl(lang))
    return webView
}

private fun injectI18n(webView: WebView, context: Context, lang: String) {
    try {
        val path = if (lang == "en") "timeterminal/i18n/en.json" else "timeterminal/i18n/zh.json"
        val json = context.assets.open(path).bufferedReader().use { it.readText() }
        val js = "window.__ttI18n && window.__ttI18n('$lang', $json)"
        webView.evaluateJavascript(js, null)
    } catch (_: Throwable) {
    }
}
