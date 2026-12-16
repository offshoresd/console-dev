package com.console.framework.privileged

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import com.console.framework.api.OpResult
import com.console.framework.api.PackageBrief
import com.console.framework.api.PackageFilter
import com.console.framework.api.PrivilegeBackendId
import com.console.framework.api.PrivilegedBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 控制台内置 DeviceAdminReceiver（01 §4.4）。 */
class ConsoleDeviceAdminReceiver : DeviceAdminReceiver()

/**
 * Dhizuku 后端（01 §4.4）：Device Owner 激活，免 root。
 * 用系统 DevicePolicyManager 的 Device Owner 权限实现隐藏/禁用/暂停/权限策略；
 * 不自动成为设备所有者，必须用户主动走 dpm set-device-owner 流程。
 */
class DhizukuBackend(private val context: Context) : PrivilegedBackend {

    override val id: PrivilegeBackendId = PrivilegeBackendId.DHIZUKU

    private val dpm: DevicePolicyManager? by lazy {
        try {
            context.getSystemService(DevicePolicyManager::class.java)
        } catch (_: Throwable) {
            null
        }
    }

    private val admin: ComponentName by lazy {
        ComponentName(context, ConsoleDeviceAdminReceiver::class.java)
    }

    override suspend fun isAvailable(): Boolean = isDeviceOwnerActive()

    override suspend fun getVersion(): String? = null

    override suspend fun isDeviceOwnerActive(): Boolean = try {
        val d = dpm
        d != null && (d.isDeviceOwnerApp(context.packageName) || d.isAdminActive(admin))
    } catch (_: Throwable) {
        false
    }

    private fun wrap(block: () -> Any?): OpResult {
        return try {
            val d = dpm ?: return OpResult.NotAvailable
            if (!d.isDeviceOwnerApp(context.packageName)) return OpResult.NotAvailable
            block()
            OpResult.Ok
        } catch (t: Throwable) {
            OpResult.Failed(t.javaClass.simpleName, t.message ?: "")
        }
    }

    override suspend fun listPackages(filter: PackageFilter): List<PackageBrief> =
        withContext(Dispatchers.IO) { NormalBackend(context).listPackages(filter) }

    override suspend fun forceStop(packageName: String): OpResult =
        OpResult.Failed("UNSUPPORTED", "Device Owner 不提供强停，使用 setPackagesSuspended")

    override suspend fun uninstall(packageName: String, keepData: Boolean): OpResult =
        OpResult.Failed("UNSUPPORTED", "Device Owner 不提供卸载，使用隐藏/暂停")

    override suspend fun enablePackage(packageName: String): OpResult = wrap {
        dpm?.setApplicationHidden(admin, packageName, false)
    }

    override suspend fun disablePackage(packageName: String, userHidden: Boolean): OpResult = wrap {
        dpm?.setApplicationHidden(admin, packageName, true)
    }

    override suspend fun grantPermission(packageName: String, permission: String): OpResult = wrap {
        dpm?.setPermissionGrantState(
            admin, packageName, permission,
            DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED,
        )
    }

    override suspend fun revokePermission(packageName: String, permission: String): OpResult = wrap {
        dpm?.setPermissionGrantState(
            admin, packageName, permission,
            DevicePolicyManager.PERMISSION_GRANT_STATE_DENIED,
        )
    }

    override suspend fun setAppOp(packageName: String, op: String, mode: Int): OpResult =
        OpResult.Failed("UNSUPPORTED", "appops 写需 Shizuku")

    override suspend fun setApplicationHidden(packageName: String, hidden: Boolean): OpResult = wrap {
        dpm?.setApplicationHidden(admin, packageName, hidden)
    }

    override suspend fun setUninstallBlocked(packageName: String, blocked: Boolean): OpResult = wrap {
        dpm?.setUninstallBlocked(admin, packageName, blocked)
    }

    override suspend fun setPackagesSuspended(packages: List<String>, suspended: Boolean): OpResult = wrap {
        dpm?.setPackagesSuspended(admin, packages.toTypedArray(), suspended)
    }

    override suspend fun setPermissionPolicy(policy: Int): OpResult = wrap {
        dpm?.setPermissionPolicy(admin, policy)
    }
}
