package com.console.module.timeterminal

import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView

/**
 * 时间终端页面（FULL / FLOAT 由 embed 控制）。返回键先关全屏层、再关设置面板，
 * 最后才回调 onExit（05 §4.6 / §8.2 后进先出）。
 */
/** 控制台顶栏操作 → WebView 页面函数桥（复制全部 / 打开设置）。 */
class TimeTerminalControl {
    @Volatile
    var webView: WebView? = null

    fun copyAll() {
        webView?.evaluateJavascript("(window.__ttCopyAll && window.__ttCopyAll())", null)
    }

    fun openSettings() {
        webView?.evaluateJavascript("(window.__ttOpenSettings && window.__ttOpenSettings())", null)
    }
}

@Composable
fun TimeTerminalScreen(
    modifier: Modifier = Modifier,
    embed: Boolean = false,
    onExit: (() -> Unit)? = null,
    controller: TimeTerminalControl? = null,
    env: String = "console",
) {
    val context = LocalContext.current
    val lang = if (context.resources.configuration.locales[0].language == "zh") "zh" else "en"
    val theme = resolveConsoleTheme(context)
    val holder = remember { FileChooserHolder() }
    val webViewRef = remember { androidx.compose.runtime.mutableStateOf<WebView?>(null) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uris = WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
        holder.onResult(uris)
    }

    BackHandler {
        webViewRef.value?.evaluateJavascript(
            "(function(){ return window.__ttHandleBack ? window.__ttHandleBack() : false; })()"
        ) { result ->
            if (result != "true") {
                onExit?.invoke()
            }
        }
    }

    key(theme) {
        AndroidView(
            modifier = modifier.fillMaxSize(),
            factory = { ctx ->
                val wv = createTimeTerminalWebView(
                    context = ctx,
                    embed = embed,
                    lang = lang,
                    holder = holder,
                    onFileChooser = { params ->
                        try {
                            launcher.launch(params.createIntent())
                        } catch (_: Throwable) {
                            holder.onResult(null)
                        }
                    },
                    theme = theme,
                    env = env,
                )
                webViewRef.value = wv
                controller?.webView = wv
                wv
            },
            onRelease = { wv ->
                if (webViewRef.value === wv) webViewRef.value = null
                if (controller?.webView === wv) controller?.webView = null
                try {
                    wv.stopLoading()
                    wv.removeJavascriptInterface(TimeTerminalWeb.JS_BRIDGE)
                    wv.destroy()
                } catch (_: Throwable) {
                }
            },
        )
    }
}
