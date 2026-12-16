package com.console.module.floatingwindow

import com.console.module.sdk.PluginControlService
import org.json.JSONObject

class PluginService : PluginControlService() {
    override fun startPlugin(): Boolean = FloatingWindowCommands(this).show()

    override fun stopPlugin(): Boolean = FloatingWindowCommands(this).hide()

    override fun callPlugin(method: String, payload: ByteArray): ByteArray = when (method) {
        "query" -> {
            val store = FloatingWindowStore(this)
            val state = FloatingWindowService.windowState.value
            JSONObject()
                .put("showing", state != FloatingWindowService.WindowState.HIDDEN)
                .put("minimized", state == FloatingWindowService.WindowState.MINIMIZED)
                .put("widthDp", store.widthDp())
                .put("heightDp", store.heightDp())
                .toString()
                .toByteArray()
        }
        "hide" -> if (stopPlugin()) "{}".toByteArray() else byteArrayOf()
        else -> super.callPlugin(method, payload)
    }
}
