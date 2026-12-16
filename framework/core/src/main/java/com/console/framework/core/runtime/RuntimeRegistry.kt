package com.console.framework.core.runtime

import com.console.framework.api.ModuleManifest
import com.console.framework.api.ModuleRuntime
import com.console.framework.api.ModuleRuntimeType

/** 运行时注册表：按模块 Manifest 的 runtime 形态找运行时（01 §6）。 */
class RuntimeRegistry {
    private val runtimes = LinkedHashMap<String, ModuleRuntime>()

    fun register(runtime: ModuleRuntime) {
        runtimes[runtime.id] = runtime
    }

    fun unregister(id: String) {
        runtimes.remove(id)
    }

    fun byId(id: String): ModuleRuntime? = runtimes[id]

    fun forManifest(manifest: ModuleManifest): ModuleRuntime? {
        val id = when (manifest.runtime) {
            ModuleRuntimeType.EXTERNAL_APK -> "apk"
            ModuleRuntimeType.SHADOW -> "shadow"
            ModuleRuntimeType.ISOLATED -> "isolated"
            ModuleRuntimeType.BUILTIN -> "builtin"
        }
        return runtimes[id] ?: runtimes["builtin"]
    }

    fun all(): Map<String, ModuleRuntime> = runtimes.toMap()
}
