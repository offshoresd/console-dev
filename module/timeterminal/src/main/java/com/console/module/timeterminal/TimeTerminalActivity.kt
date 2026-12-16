package com.console.module.timeterminal

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface

/** 时间终端完整页（FULL）独立 Activity：exported=false，仅控制台显式 Intent 拉起。 */
class TimeTerminalActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val embed = intent?.getBooleanExtra(EXTRA_EMBED, false) ?: false
        setContent {
            MaterialTheme {
                Surface {
                    TimeTerminalScreen(
                        embed = embed,
                        onExit = { finish() },
                        env = "standalone",
                    )
                }
            }
        }
    }

    companion object {
        const val EXTRA_EMBED = "embed"
    }
}

/** 05 §5 接口：模块导出入口。 */
object TimeTerminalEntry {
    const val ROUTE = "timeterminal"

    fun createIntent(context: Context): Intent =
        Intent(context, TimeTerminalActivity::class.java)

    fun launch(context: Context) {
        context.startActivity(createIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

enum class TimeTerminalMode { FULL, FLOAT }

interface TimeTerminalSurface {
    val view: android.view.View
    fun destroy()
}

/** 05 §5 嵌入接口（供悬浮窗等宿主注入内容）。 */
object TimeTerminalEmbed {
    fun create(
        context: Context,
        mode: TimeTerminalMode = TimeTerminalMode.FULL,
        lang: String? = null,
    ): TimeTerminalSurface {
        val holder = FileChooserHolder()
        val wv = createTimeTerminalWebView(
            context = context,
            embed = mode == TimeTerminalMode.FLOAT,
            lang = lang ?: if (context.resources.configuration.locales[0].language == "zh") "zh" else "en",
            holder = holder,
            onFileChooser = null,
            theme = resolveConsoleTheme(context),
            env = "standalone",
        )
        return object : TimeTerminalSurface {
            override val view: android.view.View = wv
            override fun destroy() {
                try {
                    wv.stopLoading()
                    wv.removeJavascriptInterface(TimeTerminalWeb.JS_BRIDGE)
                    wv.destroy()
                } catch (_: Throwable) {
                }
            }
        }
    }
}
