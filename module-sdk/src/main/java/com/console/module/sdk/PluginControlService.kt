package com.console.module.sdk

import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Binder
import android.os.IBinder
import com.console.framework.api.IModuleService

/**
 * Bound control plane for an independently installed plugin. Unbinding does not stop its feature.
 * Hooks run on Binder threads; start/stop report whether the operation was accepted, not whether
 * Android has finished starting or stopping a separate foreground service.
 */
abstract class PluginControlService : Service() {
    private val control = object : IModuleService.Stub() {
        override fun start(): Boolean = fromHost { startPlugin() }
        override fun stop(): Boolean = fromHost {
            PluginBaseActivity.closeActivities()
            stopPlugin()
        }
        override fun ping(): Boolean = fromHost { true }
        override fun call(method: String?, payload: ByteArray?): ByteArray = fromHost {
            if (method.isNullOrEmpty()) byteArrayOf() else callPlugin(method, payload ?: byteArrayOf())
        }
    }

    final override fun onBind(intent: Intent?): IBinder = control

    protected abstract fun startPlugin(): Boolean
    protected abstract fun stopPlugin(): Boolean
    protected open fun callPlugin(method: String, payload: ByteArray): ByteArray = byteArrayOf()

    private fun <T> fromHost(block: () -> T): T {
        val callerUid = Binder.getCallingUid()
        val hostUid = try {
            packageManager.getPackageUid(HOST_PACKAGE, 0)
        } catch (_: PackageManager.NameNotFoundException) {
            throw SecurityException("Console host package is missing")
        }
        // Manifest permission gates binding; verify each caller in case a binder was forwarded.
        if (callerUid != hostUid ||
            packageManager.checkSignatures(packageName, HOST_PACKAGE) != PackageManager.SIGNATURE_MATCH
        ) {
            throw SecurityException("Plugin control is restricted to the same-signed Console host")
        }
        val token = Binder.clearCallingIdentity()
        return try {
            block()
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    private companion object {
        const val HOST_PACKAGE = "com.console.app"
    }
}
