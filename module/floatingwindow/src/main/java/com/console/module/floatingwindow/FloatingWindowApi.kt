package com.console.module.floatingwindow

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/** 悬浮窗配置（04 §4）：widthDp ∈ [160,1024]，heightDp ∈ [200,2048]，越界自动 clamp。 */
data class FloatingWindowConfig(
    val widthDp: Int = 340,
    val heightDp: Int = 460,
    val startX: Int? = null,
    val startY: Int? = null,
) {
    fun clamped(): FloatingWindowConfig = copy(
        widthDp = widthDp.coerceIn(160, 1024),
        heightDp = heightDp.coerceIn(200, 2048),
    )
}

/** Local command client for the plugin's built-in clock overlay. */
internal class FloatingWindowCommands(private val context: Context) {
    fun overlayPermissionIntent(): Intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.fromParts("package", context.packageName, null),
    )

    fun show(config: FloatingWindowConfig? = null): Boolean {
        if (!Settings.canDrawOverlays(context)) return false
        if (config != null) FloatingWindowStore(context).saveConfig(config.clamped(), config.startX, config.startY)
        return try {
            context.startForegroundService(Intent(context, FloatingWindowService::class.java)) != null
        } catch (_: IllegalStateException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    fun hide(): Boolean = try {
        context.stopService(Intent(context, FloatingWindowService::class.java))
        true // Stopping an already stopped service is also a success.
    } catch (_: SecurityException) {
        false
    }
}
