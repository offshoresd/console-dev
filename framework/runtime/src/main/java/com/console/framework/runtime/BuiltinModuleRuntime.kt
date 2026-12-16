package com.console.framework.runtime

import android.content.Context
import com.console.framework.api.Capability
import com.console.framework.api.CapabilityBroker
import com.console.framework.api.IpcBroker
import com.console.framework.api.ModuleRegistry
import com.console.framework.core.crash.CrashGuard
import com.console.framework.core.crash.ModuleWatchdog
import java.io.File

/** builtin 运行时（01 §6.4）：仅控制面与 deviceinfo 等核心模块，同进程。 */
class BuiltinModuleRuntime(
    context: Context,
    registry: ModuleRegistry,
    broker: CapabilityBroker,
    ipc: IpcBroker,
    crashGuard: CrashGuard,
    watchdog: ModuleWatchdog,
    sandboxRoot: File,
    capabilityRequester: suspend (Capability) -> Boolean = { false },
) : BundledModuleRuntime(
    id = "builtin",
    context = context,
    registry = registry,
    broker = broker,
    ipc = ipc,
    crashGuard = crashGuard,
    watchdog = watchdog,
    sandboxRoot = sandboxRoot,
    capabilityRequester = capabilityRequester,
)
