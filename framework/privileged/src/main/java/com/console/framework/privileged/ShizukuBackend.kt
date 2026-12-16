package com.console.framework.privileged

import android.content.Context
import android.content.pm.PackageManager
import android.os.IBinder
import com.console.framework.api.OpResult
import com.console.framework.api.PackageBrief
import com.console.framework.api.PackageFilter
import com.console.framework.api.PrivilegeBackendId
import com.console.framework.api.PrivilegedBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import java.lang.reflect.Method

/**
 * Shizuku 后端（01 §4.3）：ADB/无线调试激活，免 root。
 * 仅通过 Shizuku Binder 调用白名单系统服务接口，不执行任意 shell。
 * 系统服务接口是隐藏 API 类，这里用反射访问（类加载在 Shizuku 的 binder 代理侧）。
 */
class ShizukuBackend(private val context: Context) : PrivilegedBackend {

    override val id: PrivilegeBackendId = PrivilegeBackendId.SHIZUKU

    override suspend fun isAvailable(): Boolean = try {
        Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
    }

    override suspend fun getVersion(): String? = try {
        Shizuku.getVersion().toString()
    } catch (_: Throwable) {
        null
    }

    private fun interfaceObject(service: String, stubClass: String): Any? = try {
        val binder: IBinder = ShizukuBinderWrapper(SystemServiceHelper.getSystemService(service))
        val stub = Class.forName(stubClass)
        stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder)
    } catch (_: Throwable) {
        null
    }

    private fun ipm(): Any? = interfaceObject("package", "android.content.pm.IPackageManager\$Stub")
    private fun am(): Any? = interfaceObject("activity", "android.app.IActivityManager\$Stub")

    private fun callByName(target: Any, name: String, args: Array<Any?>): Any? {
        val candidates: List<Method> = target.javaClass.methods
            .filter { it.name == name && it.parameterCount == args.size && !it.isBridge }
        if (candidates.isEmpty()) throw NoSuchMethodException(name)
        var last: Throwable? = null
        for (m in candidates) {
            try {
                return m.invoke(target, *args)
            } catch (t: Throwable) {
                last = t
            }
        }
        throw last ?: NoSuchMethodException(name)
    }

    private fun guarded(block: () -> Any?): OpResult = try {
        block()
        OpResult.Ok
    } catch (t: Throwable) {
        OpResult.Failed(t.javaClass.simpleName, t.message ?: "")
    }

    override suspend fun listPackages(filter: PackageFilter): List<PackageBrief> =
        withContext(Dispatchers.IO) {
            // 应用清单使用包管理器可见范围即可（不依赖隐藏 API）
            NormalBackend(context).listPackages(filter)
        }

    override suspend fun forceStop(packageName: String): OpResult = guarded {
        val p = ipm()
        var handled = false
        if (p != null) {
            try {
                callByName(p, "forceStopPackage", arrayOf(packageName, 0))
                handled = true
            } catch (_: Throwable) {
            }
        }
        if (!handled) {
            val a = am() ?: throw IllegalStateException("shizuku unavailable")
            callByName(a, "forceStopPackage", arrayOf(packageName, 0))
        }
    }

    override suspend fun uninstall(packageName: String, keepData: Boolean): OpResult = guarded {
        val p = ipm() ?: throw IllegalStateException("shizuku unavailable")
        callByName(p, "deletePackage", arrayOf(packageName, null, 0))
    }

    override suspend fun enablePackage(packageName: String): OpResult = guarded {
        val p = ipm() ?: throw IllegalStateException("shizuku unavailable")
        callByName(p, "setApplicationEnabledSetting", arrayOf(packageName, 0, 0, 0, null))
    }

    override suspend fun disablePackage(packageName: String, userHidden: Boolean): OpResult = guarded {
        val p = ipm() ?: throw IllegalStateException("shizuku unavailable")
        callByName(p, "setApplicationEnabledSetting", arrayOf(packageName, 2, 0, 0, null))
    }

    override suspend fun grantPermission(packageName: String, permission: String): OpResult = guarded {
        val p = ipm() ?: throw IllegalStateException("shizuku unavailable")
        callByName(p, "grantRuntimePermission", arrayOf(packageName, permission, 0))
    }

    override suspend fun revokePermission(packageName: String, permission: String): OpResult = guarded {
        val p = ipm() ?: throw IllegalStateException("shizuku unavailable")
        callByName(p, "revokeRuntimePermission", arrayOf(packageName, permission, 0, null))
    }

    override suspend fun setAppOp(packageName: String, op: String, mode: Int): OpResult =
        OpResult.Failed("NOT_IMPLEMENTED", "appops 通过 Shizuku 的 IAppOpsService 调用需设备侧验证")

    override suspend fun setApplicationHidden(packageName: String, hidden: Boolean): OpResult = guarded {
        val p = ipm() ?: throw IllegalStateException("shizuku unavailable")
        callByName(p, "setApplicationHiddenSettingAsUser", arrayOf(packageName, hidden, 0))
    }

    override suspend fun setUninstallBlocked(packageName: String, blocked: Boolean): OpResult =
        OpResult.Failed("NOT_IMPLEMENTED", "uninstall blocked 需 Dhizuku / Device Owner")

    override suspend fun setPackagesSuspended(packages: List<String>, suspended: Boolean): OpResult =
        OpResult.Failed("NOT_IMPLEMENTED", "packages suspend 需 Dhizuku / Device Owner")

    override suspend fun setPermissionPolicy(policy: Int): OpResult =
        OpResult.Failed("NOT_IMPLEMENTED", "permission policy 需 Dhizuku / Device Owner")

    override suspend fun isDeviceOwnerActive(): Boolean = false
}
