package com.console.module.pinnedshortcut

import androidx.compose.runtime.Composable
import com.console.module.sdk.PluginBaseActivity

class PluginActivity : PluginBaseActivity() {
    @Composable
    override fun PluginContent() = PinnedShortcutScreen()
}
