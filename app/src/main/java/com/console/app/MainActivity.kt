package com.console.app

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import com.console.framework.admin.ConsolePrefs
import com.console.framework.admin.ConsoleRoot
import com.console.module.deviceinfo.DeviceInfoScreen
import com.console.module.floatingwindow.FloatingWindowScreen
import com.console.module.notifyshortcut.NotifyShortcutScreen
import com.console.module.timeterminal.TimeTerminalScreen
import java.util.Locale

class MainActivity : ComponentActivity() {

    /** 09 §1.1：语言切换立即生效（recreate 后按新 Locale 取资源）。 */
    override fun attachBaseContext(newBase: Context) {
        val lang = ConsolePrefs.language(newBase)
        val locale = when (lang) {
            "zh" -> Locale.SIMPLIFIED_CHINESE
            "en" -> Locale.US
            else -> null
        }
        if (locale != null) {
            val config = Configuration(newBase.resources.configuration)
            config.setLocale(locale)
            super.attachBaseContext(newBase.createConfigurationContext(config))
        } else {
            super.attachBaseContext(newBase)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as ConsoleApplication
        val core = app.core
        val screens = mapOf<String, @Composable (onExit: () -> Unit) -> Unit>(
            "deviceinfo" to { _ -> DeviceInfoScreen(provider = core.deviceInfo) },
            "notifyshortcut" to { _ -> NotifyShortcutScreen() },
            "floatingwindow" to { _ -> FloatingWindowScreen() },
            "timeterminal" to { onExit -> TimeTerminalScreen(embed = false, onExit = onExit) },
        )
        setContent {
            ConsoleRoot(core = core, moduleScreens = screens)
        }
    }
}
