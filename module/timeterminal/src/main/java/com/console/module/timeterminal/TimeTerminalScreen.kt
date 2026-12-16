package com.console.module.timeterminal

import android.content.res.Configuration
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.viewinterop.AndroidView

/** Back closes the WebView's panels first, then returns to the host. */
@Composable
internal fun TimeTerminalScreen(onExit: () -> Unit) {
    val configuration = LocalConfiguration.current
    val lang = if (configuration.locales[0].language == "zh") "zh" else "en"
    val theme = if ((configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES) "dark" else "light"
    val holder = remember { FileChooserHolder() }
    val webViewRef = remember { mutableStateOf<WebView?>(null) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uris = WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
        holder.onResult(uris)
    }

    BackHandler {
        val webView = webViewRef.value
        if (webView == null) {
            onExit()
        } else {
            webView.evaluateJavascript("(window.__ttHandleBack && window.__ttHandleBack()) === true") { result ->
                if (result != "true") onExit()
            }
        }
    }

    key(lang, theme) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                createTimeTerminalWebView(ctx, lang, theme, holder) { params ->
                    launcher.launch(params.createIntent())
                }.also { webViewRef.value = it }
            },
            onRelease = { webView ->
                if (webViewRef.value === webView) webViewRef.value = null
                holder.onResult(null)
                webView.destroy()
            },
        )
    }
}
