package com.console.framework.privileged

import android.content.Context
import android.content.pm.ApplicationInfo
import com.console.framework.api.OpResult
import com.console.framework.api.PackageBrief
import com.console.framework.api.PackageFilter
import com.console.framework.api.PrivilegeBackendId
import com.console.framework.api.PrivilegedBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Normal 后端（01 §4.1）：无需激活，仅本进程、自有文件。
 * 所有特权写操作返回 Denied（不降级、不越权）。
 */
class NormalBackend(private val context: Context) : PrivilegedBackend {

    override val id: PrivilegeBackendId = PrivilegeBackendId.NORMAL

    override suspend fun isAvailable(): Boolean = true

    override suspend fun getVersion(): String = "1.0.0"

    override suspend fun listPackages(filter: PackageFilter): List<PackageBrief> =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val limit = filter.limit.coerceIn(1, 500)
            val q = filter.query
            pm.getInstalledPackages(0).asSequence()
                .filter { pkg ->
                    val sys = ((pkg.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM) != 0
                    (filter.includeSystem || !sys) &&
                        (q.isNullOrBlank() || pkg.packageName.contains(q, true))
                }
                .take(limit)
                .map { pkg ->
                    PackageBrief(
                        packageName = pkg.packageName,
                        label = pkg.applicationInfo?.loadLabel(pm)?.toString(),
                        versionName = pkg.versionName,
                        isSystem = ((pkg.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM) != 0,
                    )
                }
                .toList()
        }

    private val denied = OpResult.Denied

    override suspend fun forceStop(packageName: String): OpResult = denied
    override suspend fun uninstall(packageName: String, keepData: Boolean): OpResult = denied
    override suspend fun enablePackage(packageName: String): OpResult = denied
    override suspend fun disablePackage(packageName: String, userHidden: Boolean): OpResult = denied
    override suspend fun grantPermission(packageName: String, permission: String): OpResult = denied
    override suspend fun revokePermission(packageName: String, permission: String): OpResult = denied
    override suspend fun setAppOp(packageName: String, op: String, mode: Int): OpResult = denied
    override suspend fun setApplicationHidden(packageName: String, hidden: Boolean): OpResult = denied
    override suspend fun setUninstallBlocked(packageName: String, blocked: Boolean): OpResult = denied
    override suspend fun setPackagesSuspended(packages: List<String>, suspended: Boolean): OpResult = denied
    override suspend fun setPermissionPolicy(policy: Int): OpResult = denied
    override suspend fun isDeviceOwnerActive(): Boolean = false
}
