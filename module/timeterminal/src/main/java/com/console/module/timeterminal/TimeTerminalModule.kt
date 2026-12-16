package com.console.module.timeterminal

import android.os.Bundle
import com.console.framework.api.Capability
import com.console.framework.api.sdk.ModuleContext
import com.console.framework.api.sdk.ModuleEntry
import com.console.framework.api.sdk.ModuleIpc
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** timeterminal 模块入口（05）。零权限、零 INTERNET、时间只读系统墙钟。 */
class TimeTerminalModule : ModuleEntry, ModuleIpc {

    private var ctx: ModuleContext? = null

    override fun onCreate(context: ModuleContext) {
        ctx = context
    }

    override fun onStart() {}

    override fun onStop() {}

    override fun onDestroy() {
        ctx = null
    }

    override suspend fun onIpc(method: String, payload: ByteArray): ByteArray = when (method) {
        "open" -> TimeTerminalEntry.ROUTE.toByteArray()
        "snapshot" -> buildSnapshot().toByteArray()
        else -> ByteArray(0)
    }

    private suspend fun buildSnapshot(): String {
        val c = ctx
        val now = try {
            c?.host<Long>(Capability.TIME_SYSTEM, "now", Bundle()) ?: System.currentTimeMillis()
        } catch (_: Throwable) {
            System.currentTimeMillis()
        }
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss XXX", Locale.US)
        return "TIME TERMINAL\n" + fmt.format(Date(now)) + "\n" +
            "zone=" + java.util.TimeZone.getDefault().id
    }
}
