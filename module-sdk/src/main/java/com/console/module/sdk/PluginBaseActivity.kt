package com.console.module.sdk

import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ContextThemeWrapper
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

/** The plugin owns its window, resources, and system theme independently of the host. */
abstract class PluginBaseActivity : ComponentActivity() {
    final override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openActivities.add(this)
        val theme = intent.getStringExtra(EXTRA_THEME)
        val language = when (intent.getStringExtra(EXTRA_LANGUAGE)?.lowercase(Locale.ROOT)) {
            "zh", "zh-cn", "zh-hans" -> Locale.SIMPLIFIED_CHINESE
            "en", "en-us" -> Locale.ENGLISH
            else -> null
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(0, 0) { useDarkTheme(it.configuration, theme) },
            navigationBarStyle = SystemBarStyle.auto(0xE6FFFFFF.toInt(), 0x801B1B1B.toInt()) {
                useDarkTheme(it.configuration, theme)
            },
        )
        setContent {
            val deviceConfiguration = LocalConfiguration.current
            val dark = useDarkTheme(deviceConfiguration, theme)
            val configuration = remember(deviceConfiguration, language, dark) {
                Configuration(deviceConfiguration).apply {
                    if (language != null) setLocale(language)
                    uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                        if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                }
            }
            // Keep the Activity discoverable for Activity Result, BackHandler and startActivity.
            val localizedContext = remember(configuration) {
                ContextThemeWrapper(this, R.style.Theme_ConsolePlugin).apply {
                    applyOverrideConfiguration(configuration)
                }
            }
            CompositionLocalProvider(LocalContext provides localizedContext, LocalConfiguration provides configuration) {
                MaterialTheme(colorScheme = if (dark) DarkColors else LightColors) {
                    Surface(Modifier.fillMaxSize()) {
                        Surface(Modifier.fillMaxSize().safeDrawingPadding()) { PluginContent() }
                    }
                }
            }
        }
    }

    final override fun onDestroy() {
        openActivities.remove(this)
        super.onDestroy()
    }

    @Composable
    protected abstract fun PluginContent()

    companion object {
        private const val EXTRA_LANGUAGE = "com.console.app.extra.LANGUAGE"
        private const val EXTRA_THEME = "com.console.app.extra.THEME"
        private val openActivities = mutableSetOf<PluginBaseActivity>() // main thread only

        internal fun closeActivities() {
            Handler(Looper.getMainLooper()).post { openActivities.toList().forEach { it.finish() } }
        }

        private fun useDarkTheme(configuration: Configuration, theme: String?): Boolean = when (theme) {
            "dark" -> true
            "light" -> false
            else -> (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }

        private val LightColors = lightColorScheme(primary = Color(0xFF1A73E8))
        private val DarkColors = darkColorScheme(primary = Color(0xFF8AB4F8), onPrimary = Color(0xFF202124))
    }
}
