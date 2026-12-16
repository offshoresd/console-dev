package com.console.module.pinnedshortcut

import com.console.module.sdk.PluginBaseActivity
import androidx.compose.runtime.Composable

class PluginActivity : PluginBaseActivity() {
    @Composable override fun Content() = PinnedShortcutScreen()
}
