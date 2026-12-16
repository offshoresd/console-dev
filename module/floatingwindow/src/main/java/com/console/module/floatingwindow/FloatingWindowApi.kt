package com.console.module.floatingwindow

import android.content.Context
import android.content.Intent
import android.view.View
import com.console.framework.api.ConsoleEnv

/** 悬浮窗配置（04 §4）：widthDp ∈ [160,1024]，heightDp ∈ [200,2048]，越界自动 clamp。 */
data class FloatingWindowConfig(
    val title: String = "悬浮窗",
    val widthDp: Int = 340,
    val heightDp: Int = 460,
    val resizable: Boolean = true,
    val movable: Boolean = true,
    val startX: Int? = null,
    val startY: Int? = null,
) {
    fun clamped(): FloatingWindowConfig = copy(
        widthDp = widthDp.coerceIn(160, 1024),
        heightDp = heightDp.coerceIn(200, 2048),
    )
}

interface FloatingWindowContent {
    fun createView(context: Context, controller: FloatingWindowController): View
    fun onRelease(view: View) {}
}

interface FloatingWindowController {
    fun setFocusable(focusable: Boolean)
    fun minimize()
    fun close()
}

sealed interface ShowResult {
    data object Shown : ShowResult
    data object PermissionRequired : ShowResult
    data object AlreadyShowing : ShowResult
    data class Failed(val code: String) : ShowResult
}

interface FloatingWindowFacade {
    fun canDrawOverlays(): Boolean
    fun overlayPermissionIntent(): Intent
    fun show(config: FloatingWindowConfig): ShowResult
    fun minimize()
    fun expand()
    fun hide()
    fun isShowing(): Boolean
}

/** 基于前台服务的默认实现（内容为内置时钟；可注入扩展留作后续）。 */
object FloatingWindowFacadeImpl : FloatingWindowFacade {

    override fun canDrawOverlays(): Boolean =
        android.provider.Settings.canDrawOverlays(ConsoleEnv.requireContext())

    override fun overlayPermissionIntent(): Intent {
        val ctx = ConsoleEnv.requireContext()
        return Intent(
            android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            android.net.Uri.parse("package:" + ctx.packageName),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    override fun show(config: FloatingWindowConfig): ShowResult {
        val ctx = ConsoleEnv.requireContext()
        if (!canDrawOverlays()) return ShowResult.PermissionRequired
        val c = config.clamped()
        FloatingWindowStore(ctx).saveConfig(c, config.startX, config.startY)
        val i = Intent(ctx, FloatingWindowService::class.java).setAction(FloatingWindowService.ACTION_SHOW)
        ctx.startForegroundService(i)
        return ShowResult.Shown
    }

    override fun minimize() {
        send(FloatingWindowService.ACTION_MINIMIZE)
    }

    override fun expand() {
        send(FloatingWindowService.ACTION_EXPAND)
    }

    override fun hide() {
        send(FloatingWindowService.ACTION_HIDE)
    }

    override fun isShowing(): Boolean =
        FloatingWindowStore(ConsoleEnv.requireContext()).readShowing()

    private fun send(action: String) {
        val ctx = ConsoleEnv.requireContext()
        ctx.startService(Intent(ctx, FloatingWindowService::class.java).setAction(action))
    }
}
