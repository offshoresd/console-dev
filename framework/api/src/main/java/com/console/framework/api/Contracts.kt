package com.console.framework.api

/** 模块运行时统一抽象（01 §3.1）。 */
interface ModuleRuntime {
    val id: String
    suspend fun install(bundle: ModuleBundle): InstallResult
    suspend fun start(moduleId: String): StartResult
    suspend fun stop(moduleId: String): StopResult
    suspend fun uninstall(moduleId: String, keepData: Boolean): UninstallResult
    suspend fun call(moduleId: String, method: String, payload: ByteArray): ByteArray
}

interface ModuleRegistry {
    suspend fun register(manifest: ModuleManifest)
    suspend fun unregister(moduleId: String)
    suspend fun get(moduleId: String): ModuleManifest?
    suspend fun list(filter: ModuleFilter = ModuleFilter.DEFAULT): List<ModuleManifest>
    suspend fun setState(moduleId: String, state: ModuleState)
    suspend fun getState(moduleId: String): ModuleState
}

interface CapabilityBroker {
    suspend fun check(moduleId: String, capability: Capability): Boolean
    suspend fun <T> invoke(moduleId: String, capability: Capability, action: String, args: Map<String, Any?>): T
}

interface PolicyEngine {
    suspend fun authorize(moduleId: String, capability: Capability): Boolean
    suspend fun revoke(moduleId: String, capability: Capability)
    suspend fun revokeAll(moduleId: String)
    suspend fun isGranted(moduleId: String, capability: Capability): Boolean
    suspend fun emergencyStopAll()
}

interface IpcBroker {
    suspend fun call(fromId: String, targetId: String, method: String, payload: ByteArray): ByteArray
}

/** 审计日志（01 §10）。 */
data class AuditEntry(
    val moduleId: String?,
    val capability: String?,
    val action: String,
    val uid: Int,
    val timestamp: Long,
    val result: String,
    val hash: String = "",
)

interface AuditLog {
    suspend fun append(entry: AuditEntry)
    suspend fun query(moduleId: String?, from: Long, to: Long): List<AuditEntry>
}
