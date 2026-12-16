package com.console.module.floatingwindow

import androidx.compose.runtime.Composable
import com.console.module.sdk.PluginBaseActivity

class PluginActivity : PluginBaseActivity() {
    @Composable
    override fun PluginContent() = FloatingWindowScreen()
}
