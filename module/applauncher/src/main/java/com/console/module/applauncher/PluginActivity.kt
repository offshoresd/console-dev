package com.console.module.applauncher

import com.console.module.sdk.PluginBaseActivity
import androidx.compose.runtime.Composable

class PluginActivity : PluginBaseActivity() {
    @Composable override fun Content() = AppLauncherScreen()
}
