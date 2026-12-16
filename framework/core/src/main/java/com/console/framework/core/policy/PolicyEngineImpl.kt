package com.console.framework.core.policy

import com.console.framework.api.Capability
import com.console.framework.api.PolicyEngine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File

/**
 * 策略引擎（01 §3.1 / §5）：能力默认拒绝（deny-by-default）。
 * 默认授予能力只有 files.sandbox.rw（01 §5.1 表格「授予」）。
 */
class PolicyEngineImpl(
    private val storeFile: File? = null,
    /** kill switch 触发时回调（停止全部模块/撤销令牌）。 */
    private val onEmergencyStop: suspend () -> Unit = {},
) : PolicyEngine {

    private val mutex = Mutex()
    private val grants = HashMap<String, MutableSet<Capability>>()
    private var killSwitch: Boolean = false

    init {
        loadFromDisk()
    }

    override suspend fun authorize(moduleId: String, capability: Capability): Boolean = mutex.withLock {
        if (killSwitch) return false
        if (capability.isReserved) return false
        grants.getOrPut(moduleId) { mutableSetOf() }.add(capability)
        persistLocked()
        true
    }

    override suspend fun revoke(moduleId: String, capability: Capability) = mutex.withLock {
        grants[moduleId]?.remove(capability)
        persistLocked()
    }

    override suspend fun revokeAll(moduleId: String) = mutex.withLock {
        grants.remove(moduleId)
        persistLocked()
    }

    override suspend fun isGranted(moduleId: String, capability: Capability): Boolean = mutex.withLock {
        if (killSwitch) return false
        grants[moduleId]?.contains(capability) ?: false
    }

    override suspend fun emergencyStopAll() {
        mutex.withLock {
            killSwitch = true
            grants.clear()
            persistLocked()
        }
        onEmergencyStop()
    }

    suspend fun clearKillSwitch() = mutex.withLock {
        killSwitch = false
        persistLocked()
    }

    suspend fun isKillSwitchActive(): Boolean = mutex.withLock { killSwitch }

    /** 安装时授予默认能力（files.sandbox.rw 默认授予，01 §5.1）。 */
    suspend fun grantDefault(moduleId: String, capabilities: List<Capability>) = mutex.withLock {
        val set = grants.getOrPut(moduleId) { mutableSetOf() }
        for (c in capabilities) {
            if (c == Capability.FILES_SANDBOX_RW) set.add(c)
        }
        persistLocked()
    }

    private fun persistLocked() {
        val file = storeFile ?: return
        try {
            val obj = JSONObject()
            obj.put("killSwitch", killSwitch)
            val g = JSONObject()
            for ((id, set) in grants) {
                g.put(id, org.json.JSONArray(set.map { it.id }))
            }
            obj.put("grants", g)
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(obj.toString())
            tmp.renameTo(file)
        } catch (_: Exception) {
        }
    }

    private fun loadFromDisk() {
        val file = storeFile ?: return
        try {
            if (!file.exists()) return
            val obj = JSONObject(file.readText())
            killSwitch = obj.optBoolean("killSwitch", false)
            val g = obj.optJSONObject("grants") ?: return
            for (id in g.keys()) {
                val arr = g.optJSONArray(id) ?: continue
                val set = mutableSetOf<Capability>()
                for (i in 0 until arr.length()) {
                    Capability.fromId(arr.optString(i))?.let { set.add(it) }
                }
                grants[id] = set
            }
        } catch (_: Exception) {
            grants.clear()
            killSwitch = false
        }
    }
}
