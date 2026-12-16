package com.console.framework.api

/** 特权后端标识（01 §4.1）。 */
enum class PrivilegeBackendId(val wire: String) {
    NORMAL("normal"),
    SHIZUKU("shizuku"),
    DHIZUKU("dhizuku");

    companion object {
        fun fromWire(value: String): PrivilegeBackendId? = entries.firstOrNull { it.wire == value }
    }
}

data class PackageFilter(
    val includeSystem: Boolean = false,
    val query: String? = null,
    val limit: Int = 200,
)

data class PackageBrief(
    val packageName: String,
    val label: String? = null,
    val versionName: String? = null,
    val isSystem: Boolean = false,
)

/** 路由到后端的特权操作（op 名称 + 字符串参数）。 */
data class PrivilegedOperation(
    val op: String,
    val params: Map<String, String> = emptyMap(),
)

/** 特权后端契约（01 §4.2 精确接口）。 */
interface PrivilegedBackend {
    val id: PrivilegeBackendId

    suspend fun isAvailable(): Boolean
    suspend fun getVersion(): String?

    // 包与应用管理
    suspend fun listPackages(filter: PackageFilter): List<PackageBrief>
    suspend fun forceStop(packageName: String): OpResult
    suspend fun uninstall(packageName: String, keepData: Boolean): OpResult
    suspend fun enablePackage(packageName: String): OpResult
    suspend fun disablePackage(packageName: String, userHidden: Boolean): OpResult

    // 权限
    suspend fun grantPermission(packageName: String, permission: String): OpResult
    suspend fun revokePermission(packageName: String, permission: String): OpResult
    suspend fun setAppOp(packageName: String, op: String, mode: Int): OpResult

    // 设备策略（仅 Dhizuku）
    suspend fun setApplicationHidden(packageName: String, hidden: Boolean): OpResult
    suspend fun setUninstallBlocked(packageName: String, blocked: Boolean): OpResult
    suspend fun setPackagesSuspended(packages: List<String>, suspended: Boolean): OpResult
    suspend fun setPermissionPolicy(policy: Int): OpResult
    suspend fun isDeviceOwnerActive(): Boolean
}

interface PrivilegeRouter {
    val backends: Map<PrivilegeBackendId, PrivilegedBackend>
    suspend fun <T> execute(backend: PrivilegeBackendId, op: PrivilegedOperation): T
    suspend fun availableMatrix(): Map<PrivilegeBackendId, Boolean>
}
