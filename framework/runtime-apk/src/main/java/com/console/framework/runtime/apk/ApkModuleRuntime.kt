package com.console.framework.runtime.apk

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
 * external_apk 主路径运行时（01 §6.1）。
 * 本仓库以单 APK 打包模块，运行时引擎见 BundledModuleRuntime；
 * 运行时 id 固定 "apk"，类加载/崩溃看护与文档语义一致。
 */
class ApkModuleRuntime(
    context: Context,
    registry: ModuleRegistry,
    broker: CapabilityBroker,
    ipc: IpcBroker,
    crashGuard: CrashGuard,
    watchdog: ModuleWatchdog,
    sandboxRoot: File,
    capabilityRequester: suspend (Capability) -> Boolean = { false },
) : BundledModuleRuntime(
    id = "apk",
    context = context,
    registry = registry,
    broker = broker,
    ipc = ipc,
    crashGuard = crashGuard,
    watchdog = watchdog,
    sandboxRoot = sandboxRoot,
    capabilityRequester = capabilityRequester,
)
