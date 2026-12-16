package com.console.app

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.console.framework.admin.ConsolePrefs
import com.console.framework.admin.ConsoleRoot
import com.console.framework.admin.ModuleScreenSlot
import com.console.module.deviceinfo.DeviceInfoScreen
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
        val screens = mapOf("deviceinfo" to ModuleScreenSlot(content = { _ ->
            DeviceInfoScreen(provider = core.deviceInfo)
        }))
        setContent {
            ConsoleRoot(core = core, moduleScreens = screens, onScanModules = app::refreshModules,
                openExternalModule = { manifest ->
                    manifest.runtime == com.console.framework.api.ModuleRuntimeType.EXTERNAL_APK &&
                        app.apkRuntime.verifiedVersion(manifest) != null && runCatching {
                            startActivity(android.content.Intent().setClassName(manifest.packageName, manifest.entry)
                                .putExtra("com.console.app.extra.LANGUAGE", ConsolePrefs.language(this))
                                .putExtra("com.console.app.extra.THEME", ConsolePrefs.theme(this)))
                        }.isSuccess
                })
        }
    }

    override fun onResume() {
        super.onResume()
        (application as ConsoleApplication).refreshModules()
    }
}
