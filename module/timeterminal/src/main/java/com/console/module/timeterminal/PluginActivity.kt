package com.console.module.timeterminal

import androidx.compose.runtime.Composable
import com.console.module.sdk.PluginBaseActivity

class PluginActivity : PluginBaseActivity() {
    @Composable
    override fun PluginContent() = TimeTerminalScreen(onExit = ::finish)
}
