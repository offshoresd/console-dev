package com.console.framework.core.host

import android.os.Bundle
import com.console.framework.api.Capability
import com.console.framework.api.CapabilityBroker
import com.console.framework.api.IpcBroker
import com.console.framework.api.sdk.ModuleContext
import com.console.framework.api.sdk.ModuleEntry
import com.console.framework.api.sdk.ModuleIpc
import java.io.File

/**
 * ModuleContext 的框架实现（02 §3）：host() 走能力代理，callModule() 走 IPC 代理，
 * sandboxDir() 为 files/modules/<id>/data/。
 */
class ModuleHost(
    override val moduleId: String,
    override val version: String,
    override val capabilities: Set<Capability>,
    private val broker: CapabilityBroker,
    private val ipc: IpcBroker,
    private val sandbox: File,
    private val capabilityRequester: suspend (Capability) -> Boolean = { false },
    private val onCrash: suspend (Throwable) -> Unit = {},
) : ModuleContext {

    private var entry: ModuleEntry? = null
    private var started = false

    @Suppress("UNCHECKED_CAST")
    override suspend fun <T> host(capability: Capability, action: String, args: Bundle): T {
        val map = HashMap<String, Any?>()
        for (key in args.keySet()) map[key] = args.get(key)
        return broker.invoke(moduleId, capability, action, map)
    }

    override suspend fun callModule(targetId: String, method: String, payload: ByteArray): ByteArray =
        ipc.call(moduleId, targetId, method, payload)

    override suspend fun requestCapability(capability: Capability): Boolean = capabilityRequester(capability)

    override fun sandboxDir(): File {
        if (!sandbox.exists()) sandbox.mkdirs()
        return sandbox
    }

    fun isStarted(): Boolean = started

    fun currentEntry(): ModuleEntry? = entry

    suspend fun startEntry(className: String) {
        if (started) return
        try {
            val cls = Class.forName(className)
            val instance = cls.getDeclaredConstructor().newInstance()
            if (instance !is ModuleEntry) throw IllegalStateException("entry 未实现 ModuleEntry: $className")
            instance.onCreate(this)
            instance.onStart()
            entry = instance
            started = true
        } catch (t: Throwable) {
            onCrash(t)
            throw t
        }
    }

    suspend fun stopEntry() {
        if (!started) return
        try {
            entry?.onStop()
            entry?.onDestroy()
        } finally {
            entry = null
            started = false
        }
    }

    suspend fun dispatchIpc(method: String, payload: ByteArray): ByteArray {
        val e = entry
        if (e is ModuleIpc) return e.onIpc(method, payload)
        return ByteArray(0)
    }
}
