package com.console.module.notifyshortcut

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.console.framework.api.ConsoleEnv
import com.console.framework.api.sdk.ModuleContext
import com.console.framework.api.sdk.ModuleEntry
import com.console.framework.api.sdk.ModuleIpc
import org.json.JSONArray
import org.json.JSONObject

/** notifyshortcut 模块入口（03）。 */
class NotificationShortcutModule : ModuleEntry, ModuleIpc {

    private var started = false

    override fun onCreate(context: ModuleContext) {}

    override fun onStart() {
        startService()
    }

    override fun onStop() {
        stopService()
    }

    override fun onDestroy() {
        stopService()
    }

    fun startService() {
        if (started) return
        val ctx = ConsoleEnv.requireContext()
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val entries = ShortcutStore(ctx).load()
        if (entries.isEmpty()) return
        ctx.startForegroundService(Intent(ctx, ShortcutNotificationService::class.java))
        started = true
    }

    fun stopService() {
        val ctx = ConsoleEnv.requireContext()
        ctx.stopService(Intent(ctx, ShortcutNotificationService::class.java))
        started = false
    }

    fun isStarted(): Boolean = started

    override suspend fun onIpc(method: String, payload: ByteArray): ByteArray = when (method) {
        "query" -> {
            val arr = JSONArray()
            for (e in ShortcutStore(ConsoleEnv.requireContext()).load()) {
                arr.put(
                    JSONObject()
                        .put("requestCode", e.requestCode)
                        .put("packageName", e.packageName)
                        .put("title", e.title)
                )
            }
            arr.toString().toByteArray()
        }
        else -> ByteArray(0)
    }
}
