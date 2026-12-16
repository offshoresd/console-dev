package com.console.framework.core.registry

import com.console.framework.api.ModuleFilter
import com.console.framework.api.ModuleManifest
import com.console.framework.api.ModuleRegistry
import com.console.framework.api.ModuleState
import com.console.framework.core.manifest.ModuleManifestCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 模块注册表（01 §3.1）。内存索引 + JSON 落盘（重启恢复）。
 * 所有状态变更经同一 Mutex 串行化（01 §14.1）。
 */
class ModuleRegistryImpl(private val storeFile: File? = null) : ModuleRegistry {

    private val mutex = Mutex()
    private val manifests = LinkedHashMap<String, ModuleManifest>()
    private val states = HashMap<String, ModuleState>()

    init {
        loadFromDisk()
    }

    override suspend fun register(manifest: ModuleManifest) = mutex.withLock {
        manifests[manifest.id] = manifest
        if (!states.containsKey(manifest.id)) states[manifest.id] = ModuleState.INSTALLED
        persistLocked()
    }

    override suspend fun unregister(moduleId: String) = mutex.withLock {
        manifests.remove(moduleId)
        states.remove(moduleId)
        persistLocked()
    }

    override suspend fun get(moduleId: String): ModuleManifest? = mutex.withLock { manifests[moduleId] }

    override suspend fun list(filter: ModuleFilter): List<ModuleManifest> = mutex.withLock {
        manifests.values.filter { m ->
            (filter.includeHidden || !m.hidden) &&
                (filter.state == null || states[m.id] == filter.state) &&
                (filter.runtime == null || m.runtime == filter.runtime) &&
                (filter.query.isNullOrBlank() || m.id.contains(filter.query!!, true) || m.name.contains(filter.query!!, true))
        }
    }

    override suspend fun setState(moduleId: String, state: ModuleState) = mutex.withLock {
        val current = states[moduleId] ?: ModuleState.UNKNOWN
        if (!current.canTransitionTo(state)) {
            throw IllegalArgumentException("非法状态迁移: $moduleId $current -> $state")
        }
        states[moduleId] = state
        persistLocked()
    }

    override suspend fun getState(moduleId: String): ModuleState = mutex.withLock {
        states[moduleId] ?: ModuleState.UNKNOWN
    }

    /** 内部：强制设置状态（仅熔断/卸载清理等内部路径使用，仍要过迁移表）。 */
    suspend fun forceState(moduleId: String, state: ModuleState) = setState(moduleId, state)

    private fun persistLocked() {
        val file = storeFile ?: return
        try {
            val arr = JSONArray()
            for (m in manifests.values) {
                arr.put(JSONObject().put("manifest", ModuleManifestCodec.toJson(m)).put("state", states[m.id]?.name ?: "UNKNOWN"))
            }
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(JSONObject().put("modules", arr).toString())
            tmp.renameTo(file)
        } catch (_: Exception) {
            // 落盘失败不阻断内存状态（下次变更再试）
        }
    }

    private fun loadFromDisk() {
        val file = storeFile ?: return
        try {
            if (!file.exists()) return
            val root = JSONObject(file.readText())
            val arr = root.optJSONArray("modules") ?: return
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val m = ModuleManifestCodec.fromJson(o.optJSONObject("manifest") ?: continue)
                manifests[m.id] = m
                states[m.id] = try {
                    ModuleState.valueOf(o.optString("state", "UNKNOWN"))
                } catch (_: Exception) {
                    ModuleState.UNKNOWN
                }
            }
        } catch (_: Exception) {
            manifests.clear()
            states.clear()
        }
    }
}
