package com.console.module.applauncher

import com.console.module.sdk.PluginControlService

class PluginService : PluginControlService() {
    override fun startPlugin(): Boolean = true
    override fun stopPlugin(): Boolean = true
}
