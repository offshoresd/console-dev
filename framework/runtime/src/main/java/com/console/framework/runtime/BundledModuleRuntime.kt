package com.console.framework.runtime

import android.content.Context
import com.console.framework.api.Capability
import com.console.framework.api.CapabilityBroker
import com.console.framework.api.IpcBroker
import com.console.framework.api.ModuleBundle
import com.console.framework.api.ModuleManifest
import com.console.framework.api.ModuleRegistry
import com.console.framework.api.ModuleRuntime
import com.console.framework.api.ModuleState
import com.console.framework.api.StartResult
import com.console.framework.api.StopResult
import com.console.framework.api.InstallResult
import com.console.framework.api.UninstallResult
import com.console.framework.core.crash.CrashGuard
import com.console.framework.core.crash.ModuleWatchdog
import com.console.framework.core.host.ModuleHost
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * 单 APK 内打包模块的运行时基类（apk / shadow / isolated 共用执行引擎，子类只给出 id）。
 * 真实外部 APK 的独立进程/独立 UID 语义在 external_apk 运行时里以「类加载隔离 + 崩溃看护」模拟；
 * 后续可替换为 Binder 远程模块（IConsoleService.aidl 已就位）。
 */
abstract class BundledModuleRuntime(
    final override val id: String,
    protected val context: Context,
    protected val registry: ModuleRegistry,
    protected val broker: CapabilityBroker,
    protected val ipc: IpcBroker,
    protected val crashGuard: CrashGuard,
    protected val watchdog: ModuleWatchdog,
    protected val sandboxRoot: File,
    protected val capabilityRequester: suspend (Capability) -> Boolean = { false },
) : ModuleRuntime {

    private val mutex = Mutex()
    private val hosts = HashMap<String, ModuleHost>()

    override suspend fun install(bundle: ModuleBundle): InstallResult = mutex.withLock {
        val m = bundle.manifest
        registry.register(m)
        InstallResult.Installed(m.id)
    }

    override suspend fun start(moduleId: String): StartResult = mutex.withLock {
        val manifest: ModuleManifest = registry.get(moduleId)
            ?: return StartResult.Failed("UNKNOWN_MODULE")
        val state = registry.getState(moduleId)
        if (state == ModuleState.RUNNING) return StartResult.AlreadyRunning
        if (state != ModuleState.ENABLED) return StartResult.NotEnabled
        if (hosts.containsKey(moduleId)) return StartResult.AlreadyRunning

        val sandbox = File(sandboxRoot, "$moduleId/data").apply { mkdirs() }
        val host = ModuleHost(
            moduleId = moduleId,
            version = manifest.version,
            capabilities = manifest.capabilities.toSet(),
            broker = broker,
            ipc = ipc,
            sandbox = sandbox,
            capabilityRequester = capabilityRequester,
            onCrash = { crashGuard.recordCrash(moduleId) },
        )
        return try {
            host.startEntry(manifest.entry)
            hosts[moduleId] = host
            registry.setState(moduleId, ModuleState.RUNNING)
            watchdog.heartbeat(moduleId)
            StartResult.Started
        } catch (t: Throwable) {
            crashGuard.recordCrash(moduleId)
            StartResult.Failed(t.javaClass.simpleName)
        }
    }

    override suspend fun stop(moduleId: String): StopResult = mutex.withLock {
        val host = hosts.remove(moduleId)
        if (host == null) {
            val st = registry.getState(moduleId)
            if (st == ModuleState.RUNNING) {
                registry.setState(moduleId, ModuleState.STOPPED)
                return StopResult.Stopped
            }
            return StopResult.AlreadyStopped
        }
        try {
            host.stopEntry()
            watchdog.remove(moduleId)
            if (registry.getState(moduleId) == ModuleState.RUNNING) {
                registry.setState(moduleId, ModuleState.STOPPED)
            }
            StopResult.Stopped
        } catch (t: Throwable) {
            StopResult.Failed(t.javaClass.simpleName)
        }
    }

    override suspend fun uninstall(moduleId: String, keepData: Boolean): UninstallResult = mutex.withLock {
        try {
            val st = registry.getState(moduleId)
            if (st == ModuleState.RUNNING) {
                hosts.remove(moduleId)?.stopEntry()
                watchdog.remove(moduleId)
            }
            if (!keepData) {
                File(sandboxRoot, "$moduleId/data").deleteRecursively()
            }
            UninstallResult.Uninstalled
        } catch (t: Throwable) {
            UninstallResult.Failed(t.javaClass.simpleName)
        }
    }

    override suspend fun call(moduleId: String, method: String, payload: ByteArray): ByteArray = mutex.withLock {
        val host = hosts[moduleId] ?: throw IllegalStateException("module not running: $moduleId")
        host.dispatchIpc(method, payload)
    }

    suspend fun heartbeat(moduleId: String) {
        watchdog.heartbeat(moduleId)
    }

    suspend fun isRunning(moduleId: String): Boolean = mutex.withLock { hosts.containsKey(moduleId) }
}
