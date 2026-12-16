package com.console.framework.runtime.isolated

import android.content.Context
import com.console.framework.api.Capability
import com.console.framework.api.CapabilityBroker
import com.console.framework.api.IpcBroker
import com.console.framework.api.ModuleRegistry
import com.console.framework.core.crash.CrashGuard
import com.console.framework.core.crash.ModuleWatchdog
import com.console.framework.runtime.BundledModuleRuntime
import java.io.File

/**
 * isolatedProcess 运行时（01 §6.3）：无界面计算、系统级隔离。
 * 生产形态为 android:isolatedProcess="true" 的 Service；本仓库内以同一引擎承载计算类模块。
 */
class IsolatedModuleRuntime(
    context: Context,
    registry: ModuleRegistry,
    broker: CapabilityBroker,
    ipc: IpcBroker,
    crashGuard: CrashGuard,
    watchdog: ModuleWatchdog,
    sandboxRoot: File,
    capabilityRequester: suspend (Capability) -> Boolean = { false },
) : BundledModuleRuntime(
    id = "isolated",
    context = context,
    registry = registry,
    broker = broker,
    ipc = ipc,
    crashGuard = crashGuard,
    watchdog = watchdog,
    sandboxRoot = sandboxRoot,
    capabilityRequester = capabilityRequester,
)
