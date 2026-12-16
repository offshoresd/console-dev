package com.console.app

import android.app.Application
import com.console.framework.api.Capability
import com.console.framework.api.ConsoleEnv
import com.console.framework.api.ConsoleStatus
import com.console.framework.api.ModuleFilter
import com.console.framework.api.ModuleManifest
import com.console.framework.api.ModuleRuntimeType
import com.console.framework.api.ModuleState
import com.console.framework.core.ConsoleCore
import com.console.framework.core.device.DeviceInfoProviderImpl
import com.console.framework.core.host.SystemHostApis
import com.console.framework.privileged.BackendStatus
import com.console.framework.privileged.DhizukuBackend
import com.console.framework.privileged.NormalBackend
import com.console.framework.privileged.PrivilegeRouterImpl
import com.console.framework.privileged.ShizukuBackend
import com.console.framework.runtime.BuiltinModuleRuntime
import com.console.framework.runtime.apk.ApkModuleRuntime
import com.console.framework.runtime.isolated.IsolatedModuleRuntime
import com.console.framework.runtime.shadow.ShadowModuleRuntime
import kotlinx.coroutines.launch

/**
 * 控制台 Application：装配 ConsoleCore、特权路由、运行时与内置模块。
 * 免 root 红线：不调用 su/root shell；特权仅 Shizuku / Dhizuku 后端。
 */
class ConsoleApplication : Application() {

    lateinit var core: ConsoleCore
        private set

    lateinit var apkRuntime: ApkModuleRuntime
        private set

    override fun onCreate() {
        super.onCreate()
        ConsoleEnv.init(this)

        val router = PrivilegeRouterImpl(
            listOf(NormalBackend(this), ShizukuBackend(this), DhizukuBackend(this))
        )

        val deviceInfo = DeviceInfoProviderImpl(
            context = this,
            shizukuStatus = { BackendStatus.shizukuStatus(this) },
            dhizukuStatus = { BackendStatus.dhizukuStatus(this) },
            consoleStatus = {
                if (::core.isInitialized) {
                    ConsoleStatus(
                        moduleCount = core.registry.list(ModuleFilter(includeHidden = true)).size,
                        backendMatrix = router.availableMatrix(),
                        policyVersion = POLICY_VERSION,
                        killSwitch = core.policy.isKillSwitchActive(),
                    )
                } else {
                    ConsoleStatus(0, emptyMap(), POLICY_VERSION, false)
                }
            },
        )

        val hostHandlers = SystemHostApis(this, deviceInfo).handlers()
        core = ConsoleCore(this, deviceInfo, hostHandlers)
        core.privilegeRouter = router

        val capabilityRequester: suspend (Capability) -> Boolean = { false }
        apkRuntime = ApkModuleRuntime(this, core.registry, core.crashGuard, core.watchdog, core.scope)
        core.runtimeRegistry.register(apkRuntime)
        core.runtimeRegistry.register(
            ShadowModuleRuntime(
                this, core.registry, core.broker, core.ipc, core.crashGuard,
                core.watchdog, core.modulesDir, capabilityRequester,
            )
        )
        core.runtimeRegistry.register(
            IsolatedModuleRuntime(
                this, core.registry, core.broker, core.ipc, core.crashGuard,
                core.watchdog, core.modulesDir, capabilityRequester,
            )
        )
        core.runtimeRegistry.register(
            BuiltinModuleRuntime(
                this, core.registry, core.broker, core.ipc, core.crashGuard,
                core.watchdog, core.modulesDir, capabilityRequester,
            )
        )

        core.launchWatchdog()
        refreshModules()
    }

    /** 打包内置/业务模块清单（01/03/04/05/06）。 */
    private fun bundledManifests(): List<ModuleManifest> = listOf(
        ModuleManifest(
            id = "deviceinfo",
            name = "设备信息",
            version = "1.0.0",
            packageName = "com.console.module.deviceinfo",
            entry = "com.console.module.deviceinfo.DeviceInfoModule",
            runtime = ModuleRuntimeType.BUILTIN,
            capabilities = listOf(Capability.DEVICE_INFO, Capability.APPS_QUERY),
            permissions = listOf("android.permission.QUERY_ALL_PACKAGES"),
            ipcExports = listOf("snapshot", "subscribe"),
        ),
        ModuleManifest(
            id = "notifyshortcut",
            name = "通知栏快捷入口",
            version = "1.0.0",
            packageName = "com.console.module.notifyshortcut",
            entry = "com.console.module.notifyshortcut.PluginActivity",
            runtime = ModuleRuntimeType.EXTERNAL_APK,
            capabilities = listOf(
                Capability.NOTIFICATIONS_POST, Capability.APPS_QUERY, Capability.APPS_LAUNCH,
            ),
            permissions = listOf(
                "android.permission.POST_NOTIFICATIONS",
                "android.permission.FOREGROUND_SERVICE",
                "android.permission.FOREGROUND_SERVICE_SPECIAL_USE",
            ),
            ipcExports = listOf("query"),
        ),
        ModuleManifest(
            id = "floatingwindow",
            name = "悬浮窗口",
            version = "1.0.0",
            packageName = "com.console.module.floatingwindow",
            entry = "com.console.module.floatingwindow.PluginActivity",
            runtime = ModuleRuntimeType.EXTERNAL_APK,
            capabilities = listOf(
                Capability.OVERLAY_SHOW, Capability.NOTIFICATIONS_POST, Capability.TIME_SYSTEM,
            ),
            permissions = listOf(
                "android.permission.SYSTEM_ALERT_WINDOW",
                "android.permission.FOREGROUND_SERVICE",
                "android.permission.FOREGROUND_SERVICE_SPECIAL_USE",
                "android.permission.POST_NOTIFICATIONS",
            ),
            ipcExports = listOf("query", "hide"),
        ),
        ModuleManifest(
            id = "timeterminal",
            name = "时间终端",
            version = "1.0.0",
            packageName = "com.console.module.timeterminal",
            entry = "com.console.module.timeterminal.PluginActivity",
            runtime = ModuleRuntimeType.EXTERNAL_APK,
            capabilities = listOf(
                Capability.TIME_SYSTEM, Capability.DEVICE_INFO,
                Capability.CLIPBOARD_WRITE, Capability.FILES_MANAGE,
            ),
            permissions = emptyList(),
            ipcExports = listOf("open", "snapshot"),
        ),
        ModuleManifest(
            id = "pinnedshortcut",
            name = "桌面快捷方式",
            version = "1.0.0",
            packageName = "com.console.module.pinnedshortcut",
            entry = "com.console.module.pinnedshortcut.PluginActivity",
            runtime = ModuleRuntimeType.EXTERNAL_APK,
            capabilities = listOf(Capability.APPS_QUERY, Capability.APPS_LAUNCH),
            permissions = emptyList(),
            ipcExports = listOf("pin", "list"),
        ),
        ModuleManifest(
            id = "applauncher",
            name = "应用启动器",
            version = "1.0.0",
            packageName = "com.console.module.applauncher",
            entry = "com.console.module.applauncher.PluginActivity",
            runtime = ModuleRuntimeType.EXTERNAL_APK,
            capabilities = listOf(Capability.APPS_QUERY, Capability.APPS_LAUNCH),
            permissions = emptyList(),
            ipcExports = listOf("list", "launch"),
        ),
    )

    fun refreshModules() {
        val manifests = bundledManifests()
        core.scope.launch {
            for (m in manifests) {
                try {
                    if (m.runtime == ModuleRuntimeType.EXTERNAL_APK) {
                        val version = apkRuntime.verifiedVersion(m)
                        if (version == null) {
                            if (core.registry.get(m.id) != null) {
                                apkRuntime.stop(m.id)
                                core.registry.unregister(m.id)
                            }
                            continue
                        }
                        core.registry.register(m.copy(version = version))
                        when (core.registry.getState(m.id)) {
                            ModuleState.INSTALLED -> {
                                core.registry.setState(m.id, ModuleState.VERIFIED)
                                core.registry.setState(m.id, ModuleState.ENABLED)
                            }
                            ModuleState.VERIFIED -> core.registry.setState(m.id, ModuleState.ENABLED)
                            else -> Unit
                        }
                    } else {
                        if (core.registry.get(m.id) == null) core.registry.register(m)
                        if (core.registry.getState(m.id) != ModuleState.DISABLED) core.installBundled(m.id)
                    }
                } catch (_: Throwable) {
                }
            }
        }
    }

    companion object {
        const val POLICY_VERSION = "1.0.0"
    }
}
