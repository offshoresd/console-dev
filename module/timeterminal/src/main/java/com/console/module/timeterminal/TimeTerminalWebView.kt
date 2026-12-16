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

/**
 * 时间终端 WebView 薄壳（05 §4）：
 * 三重断网：blockNetworkLoads + AssetLoader 白名单 + HTML CSP connect-src 'none'；
 * JS 桥 AndroidTimeTerminal 仅 copyText / haptic / saveText。
 */
object TimeTerminalWeb {
    const val HOST = "timeterminal.appassets.androidplatform.net"
    const val ASSET_PREFIX = "/assets/timeterminal/"
    const val JS_BRIDGE = "AndroidTimeTerminal"

    fun startUrl(
        embed: Boolean,
        lang: String,
        theme: String = "light",
        env: String = "standalone",
    ): String =
        "https://$HOST/assets/timeterminal/index.html?embed=${if (embed) 1 else 0}&lang=$lang&env=$env&theme=$theme"
}

class TimeTerminalBridge(private val context: Context) {

    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun copyText(text: String?) {
        val t = (text ?: "").take(4096)
        main.post {
            try {
                val cm = context.getSystemService(ClipboardManager::class.java)
                cm?.setPrimaryClip(ClipData.newPlainText("timeterminal", t))
            } catch (_: Throwable) {
            }
        }
    }

    @JavascriptInterface
    fun haptic(ms: Int) {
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
        if (raw.length > 1_048_576) return
        val safe = sanitizeName(fileName ?: "export.txt")
        io.execute {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, safe)
                        put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                        put(
                            MediaStore.Downloads.RELATIVE_PATH,
                            Environment.DIRECTORY_DOWNLOADS + "/TimeTerminal",
                        )
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    if (uri != null) {
                        resolver.openOutputStream(uri)?.use { it.write(raw.toByteArray()) }
                        main.post {
                            Toast.makeText(
                                context,
                                R.string.timeterminal_exported,
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                } else {
                    main.post {
                        Toast.makeText(
                            context,
                            R.string.timeterminal_export_failed,
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            } catch (_: Throwable) {
                main.post {
                    Toast.makeText(
                        context,
                        R.string.timeterminal_export_failed,
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    private fun sanitizeName(name: String): String {
        var n = name.replace("/", "_").replace("\\", "_").replace("\u0000", "_")
        if (n.contains("..")) n = n.replace("..", "_")
        if (n.isBlank()) n = "export.txt"
        return n.take(120)
    }

    fun release() {
        io.shutdownNow()
    }
}

class FileChooserHolder {
    var callback: ValueCallback<Array<Uri>>? = null
    fun onResult(uris: Array<Uri>?) {
        callback?.onReceiveValue(uris)
        callback = null
    }
}

@SuppressLint("SetJavaScriptEnabled")
fun createTimeTerminalWebView(
    context: Context,
    embed: Boolean,
    lang: String,
    holder: FileChooserHolder,
    onFileChooser: ((WebChromeClient.FileChooserParams) -> Unit)? = null,
    theme: String = "light",
    env: String = "standalone",
): WebView {
    val webView = WebView(context)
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
            val res = loader.shouldInterceptRequest(request.url)
            return res ?: WebResourceResponse(
                "text/plain", "utf-8", 404, "Not Found", emptyMap(),
                ByteArrayInputStream(ByteArray(0)),
            )
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val url = request.url
            return !(url.host == TimeTerminalWeb.HOST &&
                (url.path ?: "").startsWith(TimeTerminalWeb.ASSET_PREFIX))
        }

        override fun onPageFinished(view: WebView, url: String) {
            injectI18n(view, context, lang)
        }
    }

    webView.webChromeClient = object : WebChromeClient() {
        override fun onShowFileChooser(
            webView: WebView,
            filePathCallback: ValueCallback<Array<Uri>>,
            fileChooserParams: FileChooserParams,
        ): Boolean {
            val chooser = onFileChooser
            if (chooser == null) {
                filePathCallback.onReceiveValue(null)
                return false
            }
            holder.callback = filePathCallback
            return try {
                chooser(fileChooserParams)
                true
            } catch (_: Throwable) {
                holder.onResult(null)
                false
            }
        }
    }

    webView.addJavascriptInterface(TimeTerminalBridge(context), TimeTerminalWeb.JS_BRIDGE)
    webView.loadUrl(TimeTerminalWeb.startUrl(embed, lang, theme, env))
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


/** 控制台主题设置（console_prefs.theme: light/dark/system）→ 实际亮暗。 */
fun resolveConsoleTheme(context: Context): String {
    val prefs = context.getSharedPreferences("console_prefs", Context.MODE_PRIVATE)
    val t = prefs.getString("theme", "system") ?: "system"
    return when (t) {
        "dark" -> "dark"
        "light" -> "light"
        else -> {
            val mode = context.resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK
            if (mode == android.content.res.Configuration.UI_MODE_NIGHT_YES) "dark" else "light"
        }
    }
}
