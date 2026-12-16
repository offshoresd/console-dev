package com.console.framework.core

import com.console.framework.api.ModuleBundle
import com.console.framework.api.ModuleState
import com.console.framework.api.StartResult
import com.console.framework.api.StopResult
import com.console.framework.api.UninstallResult
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 模块生命周期编排（01 §3.2 状态机 / §8 安装卸载 / §14.1 串行化）。 */
class ModuleManager(private val core: ConsoleCore) {

    private val mutex = Mutex()

    suspend fun enable(moduleId: String): Boolean = mutex.withLock {
        val state = core.registry.getState(moduleId)
        return try {
            when (state) {
                ModuleState.ENABLED -> true
                ModuleState.VERIFIED, ModuleState.DISABLED -> {
                    core.registry.setState(moduleId, ModuleState.ENABLED)
                    true
                }
                else -> false
            }
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun start(moduleId: String): StartResult = mutex.withLock {
        val state = core.registry.getState(moduleId)
        if (state == ModuleState.RUNNING) return StartResult.AlreadyRunning
        if (!state.canStart || core.policy.isKillSwitchActive()) return StartResult.NotEnabled
        val manifest = core.registry.get(moduleId) ?: return StartResult.Failed("UNKNOWN_MODULE")
        val runtime = core.runtimeRegistry.forManifest(manifest)
            ?: return StartResult.Failed("NO_RUNTIME")
        runtime.start(moduleId)
    }

    suspend fun stop(moduleId: String): StopResult = mutex.withLock {
        val manifest = core.registry.get(moduleId) ?: return StopResult.Failed("UNKNOWN_MODULE")
        val runtime = core.runtimeRegistry.forManifest(manifest)
            ?: return StopResult.Failed("NO_RUNTIME")
        runtime.stop(moduleId)
    }

    suspend fun disable(moduleId: String): Boolean = mutex.withLock {
        val manifest = core.registry.get(moduleId) ?: return false
        if (core.registry.getState(moduleId) == ModuleState.RUNNING) {
            core.runtimeRegistry.forManifest(manifest)?.stop(moduleId)
        }
        if (core.registry.getState(moduleId) == ModuleState.RUNNING) return false
        try {
            core.registry.setState(moduleId, ModuleState.DISABLED)
            true
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun uninstall(moduleId: String, keepData: Boolean): UninstallResult = mutex.withLock {
        val manifest = core.registry.get(moduleId) ?: return UninstallResult.Failed("UNKNOWN_MODULE")
        val runtime = core.runtimeRegistry.forManifest(manifest)
            ?: return UninstallResult.Failed("NO_RUNTIME")
        try {
            if (manifest.runtime != com.console.framework.api.ModuleRuntimeType.BUILTIN &&
                manifest.runtime != com.console.framework.api.ModuleRuntimeType.EXTERNAL_APK) {
                return UninstallResult.Failed("UNSUPPORTED_RUNTIME")
            }
            if (manifest.runtime == com.console.framework.api.ModuleRuntimeType.EXTERNAL_APK) {
                return UninstallResult.Failed("USE_SYSTEM_UNINSTALL")
            }
            if (manifest.runtime == com.console.framework.api.ModuleRuntimeType.BUILTIN) {
                return UninstallResult.Failed("BUILTIN_DISABLE_ONLY")
            }
            val state = core.registry.getState(moduleId)
            if (state == ModuleState.RUNNING) {
                runtime.stop(moduleId)
            }
            val afterStop = core.registry.getState(moduleId)
            if (afterStop != ModuleState.UNINSTALLING) {
                core.registry.setState(moduleId, ModuleState.UNINSTALLING)
            }
            val result = runtime.uninstall(moduleId, keepData)
            if (result is UninstallResult.Uninstalled) {
                core.registry.setState(moduleId, ModuleState.REMOVED)
                core.policy.revokeAll(moduleId)
                core.registry.unregister(moduleId)
            }
            result
        } catch (t: Throwable) {
            UninstallResult.Failed(t.javaClass.simpleName)
        }
    }

    /** 把已注册（REGISTERED/INSTALLED）的打包模块安装注册后激活。 */
    suspend fun installBundled(moduleId: String): Boolean = mutex.withLock {
        val manifest = core.registry.get(moduleId) ?: return false
        if (manifest.runtime != com.console.framework.api.ModuleRuntimeType.BUILTIN) return false
        core.runtimeRegistry.forManifest(manifest) ?: return false
        if (core.registry.getState(moduleId) == ModuleState.UNKNOWN ||
            core.registry.getState(moduleId) == ModuleState.INSTALLED
        ) {
            if (core.registry.getState(moduleId) == ModuleState.UNKNOWN) {
                core.registry.setState(moduleId, ModuleState.INSTALLED)
            }
            core.registry.setState(moduleId, ModuleState.VERIFIED)
        }
        if (core.registry.getState(moduleId) == ModuleState.VERIFIED) {
            core.registry.setState(moduleId, ModuleState.ENABLED)
        }
        // 默认授予声明能力（安装确认等价步骤）与 files.sandbox.rw
        core.policy.grantDefault(moduleId, manifest.capabilities)
        for (c in manifest.capabilities) core.policy.authorize(moduleId, c)
        return true
    }
}
