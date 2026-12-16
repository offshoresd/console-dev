package com.console.module.applauncher

import androidx.compose.runtime.Composable
import com.console.module.sdk.PluginBaseActivity

class PluginActivity : PluginBaseActivity() {
    @Composable
    override fun PluginContent() = AppLauncherScreen()
}
