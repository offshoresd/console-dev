package com.console.module.floatingwindow

import android.content.Intent
import android.provider.Settings
import com.console.framework.api.ConsoleEnv
import com.console.framework.api.sdk.ModuleContext
import com.console.framework.api.sdk.ModuleEntry
import com.console.framework.api.sdk.ModuleIpc
import org.json.JSONObject

/** floatingwindow 模块入口（04）。 */
class FloatingWindowModule : ModuleEntry, ModuleIpc {

    override fun onCreate(context: ModuleContext) {}

    override fun onStart() {
        val ctx = ConsoleEnv.requireContext()
        if (Settings.canDrawOverlays(ctx)) {
            ctx.startForegroundService(
                Intent(ctx, FloatingWindowService::class.java)
                    .setAction(FloatingWindowService.ACTION_SHOW)
            )
        }
    }

    override fun onStop() {
        val ctx = ConsoleEnv.requireContext()
        ctx.startService(
            Intent(ctx, FloatingWindowService::class.java)
                .setAction(FloatingWindowService.ACTION_HIDE)
        )
    }

    override fun onDestroy() {
        onStop()
    }

    override suspend fun onIpc(method: String, payload: ByteArray): ByteArray = when (method) {
        "query" -> {
            val ctx = ConsoleEnv.requireContext()
            val store = FloatingWindowStore(ctx)
            JSONObject()
                .put("showing", store.readShowing())
                .put("minimized", store.minimized())
                .put("widthDp", store.widthDp())
                .put("heightDp", store.heightDp())
                .toString()
                .toByteArray()
        }
        "hide" -> {
            val ctx = ConsoleEnv.requireContext()
            ctx.startService(
                Intent(ctx, FloatingWindowService::class.java)
                    .setAction(FloatingWindowService.ACTION_HIDE)
            )
            "{}".toByteArray()
        }
        else -> ByteArray(0)
    }
}
