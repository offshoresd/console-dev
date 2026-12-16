package com.console.module.notifyshortcut

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class NotificationShortcutEntry(
    val requestCode: Int,
    val packageName: String,
    val title: String,
)

/** 条目持久化到模块私有 SharedPreferences("notifyshortcut_prefs")（03 §3.6）。 */
class ShortcutStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): List<NotificationShortcutEntry> = try {
        val raw = prefs.getString(KEY_ENTRIES, null)
        val arr = JSONArray(raw ?: "[]")
        val out = ArrayList<NotificationShortcutEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val e = NotificationShortcutEntry(
                requestCode = o.optInt("requestCode", -1),
                packageName = o.optString("packageName"),
                title = o.optString("title"),
            )
            if (e.requestCode in 0..3 && e.packageName.isNotEmpty()) out.add(e)
        }
        normalize(out.sortedBy { it.requestCode }.distinctBy { it.packageName })
    } catch (_: org.json.JSONException) {
        emptyList()
    }

    fun save(entries: List<NotificationShortcutEntry>) {
        val arr = JSONArray()
        for (e in entries.take(MAX_ENTRIES)) {
            arr.put(
                JSONObject()
                    .put("requestCode", e.requestCode)
                    .put("packageName", e.packageName)
                    .put("title", e.title)
            )
        }
        prefs.edit().putString(KEY_ENTRIES, arr.toString()).apply()
    }

    /** 归一化 requestCode：列表下标即槽位（0 主入口，1–3 按钮）。 */
    fun normalize(entries: List<NotificationShortcutEntry>): List<NotificationShortcutEntry> =
        entries.take(MAX_ENTRIES).mapIndexed { index, e -> e.copy(requestCode = index) }

    companion object {
        const val PREFS = "notifyshortcut_prefs"
        private const val KEY_ENTRIES = "entries"
        const val MAX_ENTRIES = 4
    }
}
