package com.console.framework.runtime.shadow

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
 * shadow 插件运行时（01 §6.2）：同一进程、仅逻辑隔离，UI 必须标注「受信模块」。
 */
class ShadowModuleRuntime(
    context: Context,
    registry: ModuleRegistry,
    broker: CapabilityBroker,
    ipc: IpcBroker,
    crashGuard: CrashGuard,
    watchdog: ModuleWatchdog,
    sandboxRoot: File,
    capabilityRequester: suspend (Capability) -> Boolean = { false },
) : BundledModuleRuntime(
    id = "shadow",
    context = context,
    registry = registry,
    broker = broker,
    ipc = ipc,
    crashGuard = crashGuard,
    watchdog = watchdog,
    sandboxRoot = sandboxRoot,
    capabilityRequester = capabilityRequester,
)
