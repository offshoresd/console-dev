package com.console.module.floatingwindow

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 持久化：窗口状态 + 快捷卡片列表。
 * 卡片最多 8 张，每张含 id/title/subtitle/icon/packageName/command。
 */
class FloatingWindowStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ── 窗口物理状态 ──────────────────────────────────────────
    fun widthDp(): Int  = prefs.getInt(KEY_W, 340).coerceIn(160, 1024)
    fun heightDp(): Int = prefs.getInt(KEY_H, 460).coerceIn(200, 2048)
    fun x(): Int = prefs.getInt(KEY_X, 0)
    fun y(): Int = prefs.getInt(KEY_Y, 120)
    fun opacity(): Float = prefs.getFloat(KEY_OPACITY, 1f).coerceIn(0.3f, 1f)
    fun doubleTapMax(): Boolean = prefs.getBoolean(KEY_DTAP, true)
    fun cornerRadius(): Int = prefs.getInt(KEY_CORNER, 0).coerceIn(0, 24)
    fun showShadow(): Boolean = prefs.getBoolean(KEY_SHADOW, true)
    fun activeCardId(): String = prefs.getString(KEY_ACTIVE_CARD, "") ?: ""

    fun saveConfig(c: FloatingWindowConfig, x: Int?, y: Int?) {
        prefs.edit()
            .putInt(KEY_W, c.widthDp.coerceIn(160, 1024))
            .putInt(KEY_H, c.heightDp.coerceIn(200, 2048))
            .also { e -> if (x != null) e.putInt(KEY_X, x) }
            .also { e -> if (y != null) e.putInt(KEY_Y, y) }
            .apply()
    }
    fun saveBounds(w: Int, h: Int) {
        prefs.edit().putInt(KEY_W, w.coerceIn(160,1024)).putInt(KEY_H, h.coerceIn(200,2048)).apply()
    }
    fun savePosition(x: Int, y: Int) {
        prefs.edit().putInt(KEY_X, x).putInt(KEY_Y, y).apply()
    }
    fun setDoubleTapMax(v: Boolean) = prefs.edit().putBoolean(KEY_DTAP, v).apply()
    fun setOpacity(v: Float) = prefs.edit().putFloat(KEY_OPACITY, v.coerceIn(0.3f, 1f)).apply()
    fun setCornerRadius(v: Int) = prefs.edit().putInt(KEY_CORNER, v.coerceIn(0, 24)).apply()
    fun setShowShadow(v: Boolean) = prefs.edit().putBoolean(KEY_SHADOW, v).apply()
    fun setActiveCardId(id: String) = prefs.edit().putString(KEY_ACTIVE_CARD, id).apply()

    // ── 快捷卡片 ──────────────────────────────────────────────
    data class QuickCard(
        val id: String,
        val title: String,
        val subtitle: String = "",
        val icon: String = "⊡",          // emoji 或单字符
        val packageName: String = "",     // 非空则点击跳转
        val command: String = "",         // "time"|"battery"|"cpu"|"memory"|"custom"
        val accentHex: String = "#1A73E8",
    )

    fun loadCards(): List<QuickCard> {
        val raw = prefs.getString(KEY_CARDS, null) ?: return defaultCards()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                QuickCard(
                    id          = o.optString("id", "card_$i"),
                    title       = o.optString("title", "卡片"),
                    subtitle    = o.optString("subtitle", ""),
                    icon        = o.optString("icon", "⊡"),
                    packageName = o.optString("packageName", ""),
                    command     = o.optString("command", ""),
                    accentHex   = o.optString("accentHex", "#1A73E8"),
                )
            }
        } catch (_: Exception) { defaultCards() }
    }

    fun saveCards(cards: List<QuickCard>) {
        val arr = JSONArray()
        cards.take(MAX_CARDS).forEach { c ->
            arr.put(JSONObject().apply {
                put("id",          c.id)
                put("title",       c.title)
                put("subtitle",    c.subtitle)
                put("icon",        c.icon)
                put("packageName", c.packageName)
                put("command",     c.command)
                put("accentHex",   c.accentHex)
            })
        }
        prefs.edit().putString(KEY_CARDS, arr.toString()).apply()
    }

    private fun defaultCards(): List<QuickCard> = listOf(
        QuickCard("time",    "时间",   "系统时钟",  "⏱", command = "time",    accentHex = "#1A73E8"),
        QuickCard("battery", "电池",   "电量状态",  "🔋", command = "battery", accentHex = "#188038"),
        QuickCard("memory",  "内存",   "RAM 使用",  "📊", command = "memory",  accentHex = "#E37400"),
    )

    companion object {
        const val PREFS = "floatingwindow_state"
        const val MAX_CARDS = 8
        private const val KEY_W           = "width_dp"
        private const val KEY_H           = "height_dp"
        private const val KEY_X           = "x"
        private const val KEY_Y           = "y"
        private const val KEY_OPACITY     = "opacity"
        private const val KEY_DTAP        = "double_tap_max"
        private const val KEY_CORNER      = "corner_radius"
        private const val KEY_SHADOW      = "show_shadow"
        private const val KEY_CARDS       = "quick_cards"
        private const val KEY_ACTIVE_CARD = "active_card"
    }
}
