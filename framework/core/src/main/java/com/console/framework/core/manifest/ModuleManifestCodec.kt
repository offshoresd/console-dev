package com.console.framework.core.manifest

import com.console.framework.api.Capability
import com.console.framework.api.ModuleManifest
import com.console.framework.api.ModuleRuntimeType
import org.json.JSONArray
import org.json.JSONObject

/** ModuleManifest ↔ JSON（持久化与 .fmod manifest.json 共用）。 */
object ModuleManifestCodec {

    fun toJson(m: ModuleManifest): JSONObject {
        val o = JSONObject()
        o.put("id", m.id)
        o.put("name", m.name)
        o.put("version", m.version)
        o.put("packageName", m.packageName)
        o.put("entry", m.entry)
        o.put("runtime", m.runtime.wire)
        o.put("hidden", m.hidden)
        o.put("capabilities", JSONArray(m.capabilities.map { it.id }))
        o.put("permissions", JSONArray(m.permissions))
        o.put("ipc", JSONObject().put("exports", JSONArray(m.ipcExports)).put("imports", JSONArray(m.ipcImports)))
        o.put("minFrameworkVersion", m.minFrameworkVersion)
        o.put("unmanagedNetwork", m.unmanagedNetwork)
        return o
    }

    fun fromJson(o: JSONObject): ModuleManifest {
        val caps = mutableListOf<Capability>()
        o.optJSONArray("capabilities")?.let { arr ->
            for (i in 0 until arr.length()) {
                Capability.fromId(arr.optString(i))?.let { caps.add(it) }
            }
        }
        val exports = mutableListOf<String>()
        val imports = mutableListOf<String>()
        o.optJSONObject("ipc")?.let { ipc ->
            ipc.optJSONArray("exports")?.let { a -> for (i in 0 until a.length()) exports.add(a.optString(i)) }
            ipc.optJSONArray("imports")?.let { a -> for (i in 0 until a.length()) imports.add(a.optString(i)) }
        }
        return ModuleManifest(
            id = o.optString("id"),
            name = o.optString("name"),
            version = o.optString("version"),
            packageName = o.optString("packageName"),
            entry = o.optString("entry"),
            runtime = ModuleRuntimeType.fromWire(o.optString("runtime")) ?: ModuleRuntimeType.BUILTIN,
            hidden = o.optBoolean("hidden", false),
            capabilities = caps,
            permissions = o.optStringList("permissions"),
            ipcExports = exports,
            ipcImports = imports,
            minFrameworkVersion = o.optString("minFrameworkVersion", "1.0.0"),
            unmanagedNetwork = o.optBoolean("unmanagedNetwork", false),
        )
    }

    private fun JSONObject.optStringList(key: String): List<String> {
        val out = mutableListOf<String>()
        optJSONArray(key)?.let { a -> for (i in 0 until a.length()) out.add(a.optString(i)) }
        return out
    }
}
