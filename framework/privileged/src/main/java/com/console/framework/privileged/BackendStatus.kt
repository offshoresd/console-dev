package com.console.framework.privileged

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.pm.PackageManager
import com.console.framework.api.BackendMode
import com.console.framework.api.DhizukuStatus
import com.console.framework.api.PermissionState
import com.console.framework.api.ShizukuStatus
import rikka.shizuku.Shizuku

/** 给 DeviceInfoProvider 提供 Shizuku / Dhizuku 只读状态（06 §3.9/§3.10）。 */
object BackendStatus {

    private const val SHIZUKU_PKG = "moe.shizuku.privileged.api"
    private const val DHIZUKU_PKG = "com.rosan.dhizuku"

    fun shizukuStatus(context: Context): ShizukuStatus {
        val pm = context.packageManager
        val installed = try {
            pm.getPackageInfo(SHIZUKU_PKG, 0) != null
        } catch (_: Throwable) {
            false
        }
        val versionCode: Int? = try {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(SHIZUKU_PKG, 0).versionCode
        } catch (_: Throwable) {
            null
        }
        val alive = try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
        val permission = try {
            if (!alive) PermissionState.UNKNOWN
            else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                PermissionState.GRANTED
            } else PermissionState.DENIED
        } catch (_: Throwable) {
            PermissionState.UNKNOWN
        }
        return ShizukuStatus(
            installed = installed,
            versionCode = versionCode,
            binderAlive = alive,
            permission = permission,
            mode = BackendMode.UNKNOWN,
        )
    }

    fun dhizukuStatus(context: Context): DhizukuStatus {
        val installed = try {
            context.packageManager.getPackageInfo(DHIZUKU_PKG, 0) != null
        } catch (_: Throwable) {
            false
        }
        val active = try {
            context.getSystemService(DevicePolicyManager::class.java)
                ?.isDeviceOwnerApp(context.packageName) == true
        } catch (_: Throwable) {
            false
        }
        return DhizukuStatus(
            installed = installed,
            versionCode = null,
            deviceOwnerActive = active,
            delegatedScopes = emptyList(),
        )
    }
}
