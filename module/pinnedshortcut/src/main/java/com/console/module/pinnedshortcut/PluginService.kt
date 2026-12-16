package com.console.module.pinnedshortcut

import com.console.module.sdk.PluginControlService

class PluginService : PluginControlService() {
    override fun startPlugin(): Boolean = true
    override fun stopPlugin(): Boolean = true
}
