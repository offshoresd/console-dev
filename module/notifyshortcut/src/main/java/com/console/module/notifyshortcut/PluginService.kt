package com.console.module.notifyshortcut

import com.console.module.sdk.PluginControlService
import org.json.JSONArray
import org.json.JSONObject

class PluginService : PluginControlService() {
    override fun startPlugin(): Boolean = ShortcutNotificationService.requestStart(this, ShortcutStore(this).load())

    override fun stopPlugin(): Boolean = ShortcutNotificationService.requestStop(this)

    override fun callPlugin(method: String, payload: ByteArray): ByteArray = when (method) {
        "query" -> JSONArray().apply {
            for (entry in ShortcutStore(this@PluginService).load()) {
                put(JSONObject()
                    .put("requestCode", entry.requestCode)
                    .put("packageName", entry.packageName)
                    .put("title", entry.title))
            }
        }.toString().toByteArray()
        else -> super.callPlugin(method, payload)
    }
}
