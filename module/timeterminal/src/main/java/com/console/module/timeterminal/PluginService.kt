package com.console.module.timeterminal

import com.console.module.sdk.PluginControlService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class PluginService : PluginControlService() {
    // No long-running work: the host explicitly opens PluginActivity when the user enters the module.
    override fun startPlugin(): Boolean = true

    override fun stopPlugin(): Boolean = true

    override fun callPlugin(method: String, payload: ByteArray): ByteArray = when (method) {
        "open" -> "timeterminal".toByteArray()
        "snapshot" -> {
            val zone = TimeZone.getDefault()
            val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss XXX", Locale.US).apply { timeZone = zone }
            "TIME TERMINAL\n${format.format(Date())}\nzone=${zone.id}".toByteArray()
        }
        else -> super.callPlugin(method, payload)
    }
}
