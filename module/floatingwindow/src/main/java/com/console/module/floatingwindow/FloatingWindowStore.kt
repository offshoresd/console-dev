package com.console.module.floatingwindow

import android.content.Context

/** 状态持久化到模块私有 SharedPreferences("floatingwindow_state")（04 §3.8）。 */
class FloatingWindowStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun widthDp(): Int = prefs.getInt(KEY_W, 340).coerceIn(160, 1024)
    fun heightDp(): Int = prefs.getInt(KEY_H, 460).coerceIn(200, 2048)
    fun x(): Int = prefs.getInt(KEY_X, 0)
    fun y(): Int = prefs.getInt(KEY_Y, 120)
    fun doubleTapMax(): Boolean = prefs.getBoolean(KEY_DTAP, true)
    fun readShowing(): Boolean = prefs.getBoolean(KEY_SHOWING, false)
    fun minimized(): Boolean = prefs.getBoolean(KEY_MIN, false)

    fun saveConfig(c: FloatingWindowConfig, x: Int?, y: Int?) {
        val edit = prefs.edit()
            .putInt(KEY_W, c.widthDp.coerceIn(160, 1024))
            .putInt(KEY_H, c.heightDp.coerceIn(200, 2048))
        if (x != null) edit.putInt(KEY_X, x)
        if (y != null) edit.putInt(KEY_Y, y)
        edit.apply()
    }

    fun saveBounds(widthDp: Int, heightDp: Int) {
        prefs.edit()
            .putInt(KEY_W, widthDp.coerceIn(160, 1024))
            .putInt(KEY_H, heightDp.coerceIn(200, 2048))
            .apply()
    }

    fun savePosition(x: Int, y: Int) {
        prefs.edit().putInt(KEY_X, x).putInt(KEY_Y, y).apply()
    }

    fun setShowing(showing: Boolean) = prefs.edit().putBoolean(KEY_SHOWING, showing).apply()
    fun setMinimized(minimized: Boolean) = prefs.edit().putBoolean(KEY_MIN, minimized).apply()
    fun setDoubleTapMax(enabled: Boolean) = prefs.edit().putBoolean(KEY_DTAP, enabled).apply()

    companion object {
        const val PREFS = "floatingwindow_state"
        private const val KEY_W = "width_dp"
        private const val KEY_H = "height_dp"
        private const val KEY_X = "x"
        private const val KEY_Y = "y"
        private const val KEY_DTAP = "double_tap_max"
        private const val KEY_SHOWING = "showing"
        private const val KEY_MIN = "minimized"
    }
}
