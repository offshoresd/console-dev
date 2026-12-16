package com.console.framework.core

import android.content.Context
import com.console.framework.api.Capability
import com.console.framework.api.DeviceInfoProvider
import com.console.framework.api.ModuleState
import com.console.framework.api.PrivilegeRouter
import com.console.framework.core.audit.AuditLogImpl
import com.console.framework.core.capability.CapabilityBrokerImpl
import com.console.framework.core.capability.CapabilityHandler
import com.console.framework.core.crash.CrashGuard
import com.console.framework.core.crash.ModuleWatchdog
import com.console.framework.core.device.DeviceInfoProviderImpl
import com.console.framework.core.ipc.IpcBrokerImpl
import com.console.framework.core.policy.PolicyEngineImpl
import com.console.framework.core.registry.ModuleRegistryImpl
import com.console.framework.core.runtime.RuntimeRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * 框架内核装配（01 §11 实施顺序 1）：注册表、策略、审计、能力代理、IPC、
 * 崩溃看护、运行时注册表。特权路由由 app 注入（core 不依赖 privileged）。
 */
class ConsoleCore(
    context: Context,
    val deviceInfo: DeviceInfoProvider,
    hostHandlers: Map<Capability, CapabilityHandler>,
) {
    val appContext: Context = context.applicationContext
    val modulesDir: File = File(appContext.filesDir, "modules")
    private val frameworkDir = File(appContext.filesDir, "framework")

    val registry = ModuleRegistryImpl(File(frameworkDir, "registry.json"))
    val audit = AuditLogImpl(File(frameworkDir, "audit.ndjson"))
    val policy = PolicyEngineImpl(File(frameworkDir, "policy.json"))

    val crashGuard = CrashGuard(registry)
    val watchdog = ModuleWatchdog()
    val runtimeRegistry = RuntimeRegistry()

    @Volatile
    var privilegeRouter: PrivilegeRouter? = null

    val broker: CapabilityBrokerImpl = CapabilityBrokerImpl(
        registry = registry,
        policy = policy,
        audit = audit,
        handlers = hostHandlers,
        killSwitchActive = { policy.isKillSwitchActive() },
    )

    val ipc: IpcBrokerImpl by lazy {
        IpcBrokerImpl(
            registry = registry,
            policy = policy,
            audit = audit,
            dispatcher = { targetId, method, payload ->
                val manifest = registry.get(targetId)
                    ?: throw IllegalStateException("target missing")
                val runtime = runtimeRegistry.forManifest(manifest)
                    ?: throw IllegalStateException("runtime missing")
                runtime.call(targetId, method, payload)
            },
        )
    }

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val manager by lazy { ModuleManager(this) }

    suspend fun enable(moduleId: String): Boolean = manager.enable(moduleId)
    suspend fun start(moduleId: String) = manager.start(moduleId)
    suspend fun stop(moduleId: String) = manager.stop(moduleId)
    suspend fun disable(moduleId: String): Boolean = manager.disable(moduleId)
    suspend fun uninstall(moduleId: String, keepData: Boolean) = manager.uninstall(moduleId, keepData)
    suspend fun installBundled(moduleId: String): Boolean = manager.installBundled(moduleId)

    /** 全局 kill switch（01 §7.4）：撤销全部令牌、停止所有模块。 */
    suspend fun emergencyStopAll() {
        policy.emergencyStopAll()
        val all = registry.list(com.console.framework.api.ModuleFilter(includeHidden = true))
        for (m in all) {
            if (registry.getState(m.id) == ModuleState.RUNNING) {
                try {
                    stop(m.id)
                } catch (_: Throwable) {
                }
            }
        }
    }

    fun launchWatchdog() {
        scope.launch {
            while (true) {
                kotlinx.coroutines.delay(CrashGuard.HEARTBEAT_MS)
                val dead = watchdog.timedOut()
                for (id in dead) {
                    try {
                        stop(id)
                    } catch (_: Throwable) {
                    }
                }
            }
        }
    }

    /** 已安装模块数（供 deviceinfo ConsoleStatus）。 */
    suspend fun moduleCount(): Int = registry.list(com.console.framework.api.ModuleFilter(includeHidden = true)).size

    /** 把内置/打包模块推进到 VERIFIED→ENABLED（安装确认后的等价步骤）。 */
    suspend fun activateBundled(moduleId: String) {
        if (registry.get(moduleId) == null) return
        when (registry.getState(moduleId)) {
            ModuleState.INSTALLED -> {
                registry.setState(moduleId, ModuleState.VERIFIED)
                registry.setState(moduleId, ModuleState.ENABLED)
            }
            ModuleState.VERIFIED -> registry.setState(moduleId, ModuleState.ENABLED)
            ModuleState.DISABLED -> registry.setState(moduleId, ModuleState.ENABLED)
            else -> Unit
        }
    }
}
