package com.console.app

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import com.console.framework.admin.ConsolePrefs
import com.console.framework.admin.ConsoleRoot
import com.console.framework.admin.ModuleScreenSlot
import com.console.module.deviceinfo.DeviceInfoScreen
import com.console.module.floatingwindow.FloatingWindowScreen
import com.console.module.notifyshortcut.NotifyShortcutScreen
import com.console.module.timeterminal.TimeTerminalControl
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
        // 时间终端页面控制桥（会话内对象，不跨 Activity 保存）
        val ttControl = TimeTerminalControl()
        val screens = mapOf(
            "deviceinfo" to ModuleScreenSlot(
                content = { _ -> DeviceInfoScreen(provider = core.deviceInfo) },
            ),
            "notifyshortcut" to ModuleScreenSlot(
                content = { _ -> NotifyShortcutScreen() },
            ),
            "floatingwindow" to ModuleScreenSlot(
                content = { _ -> FloatingWindowScreen() },
            ),
            "timeterminal" to ModuleScreenSlot(
                content = { onExit ->
                    TimeTerminalScreen(
                        embed = false,
                        onExit = onExit,
                        controller = ttControl,
                    )
                },
                actions = {
                    // 对应页面原顶栏的两个功能：复制全部 / 打开设置
                    IconButton(onClick = { ttControl.copyAll() }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null)
                    }
                    IconButton(onClick = { ttControl.openSettings() }) {
                        Icon(Icons.Default.Settings, contentDescription = null)
                    }
                },
            ),
        )
        setContent {
            ConsoleRoot(core = core, moduleScreens = screens)
        }
    }
}
