package com.console.module.deviceinfo

import android.os.Bundle
import com.console.framework.api.Capability
import com.console.framework.api.DeviceInfoSnapshot
import com.console.framework.api.sdk.ModuleContext
import com.console.framework.api.sdk.ModuleEntry
import com.console.framework.api.sdk.ModuleIpc
import org.json.JSONObject

/**
 * deviceinfo（06）：builtin 只读面板。提供 IPC snapshot/subscribe（subscribe 用查询代替）。
 */
class DeviceInfoModule : ModuleEntry, ModuleIpc {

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
        "snapshot" -> {
            val c = ctx
            if (c == null) {
                "{}".toByteArray()
            } else {
                val snap: DeviceInfoSnapshot = c.host(Capability.DEVICE_INFO, "snapshot", Bundle())
                summaryJson(snap).toByteArray()
            }
        }
        "subscribe" -> ByteArray(0)
        else -> ByteArray(0)
    }

    private fun summaryJson(s: DeviceInfoSnapshot): String {
        val o = JSONObject()
        o.put("model", s.device.model)
        o.put("brand", s.device.brand)
        o.put("androidVersion", s.system.androidVersion)
        o.put("sdkInt", s.system.sdkInt)
        o.put("rootDetected", s.rootStatus.detected)
        o.put("sampledAt", s.sampledAt)
        return o.toString()
    }
}
