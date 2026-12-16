package com.console.framework.core.ipc

import com.console.framework.api.AuditEntry
import com.console.framework.api.AuditLog
import com.console.framework.api.Capability
import com.console.framework.api.ConsoleException
import com.console.framework.api.IpcBroker
import com.console.framework.api.ModuleRegistry
import com.console.framework.api.PolicyEngine
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import java.util.ArrayDeque

/**
 * IPC 代理（02 §6）：imports/exports 校验、payload ≤1MiB、超时 5s、
 * 限流 10 次/秒/模块对、每次调用写审计。
 */
class IpcBrokerImpl(
    private val registry: ModuleRegistry,
    private val policy: PolicyEngine,
    private val audit: AuditLog,
    private val dispatcher: suspend (targetId: String, method: String, payload: ByteArray) -> ByteArray,
    private val clock: () -> Long = System::currentTimeMillis,
) : IpcBroker {

    private val rateMutex = Mutex()
    private val recent = HashMap<Pair<String, String>, ArrayDeque<Long>>()

    override suspend fun call(fromId: String, targetId: String, method: String, payload: ByteArray): ByteArray {
        val from = registry.get(fromId)
            ?: deny(fromId, targetId, method, "unknown caller")
        val target = registry.get(targetId)
            ?: deny(fromId, targetId, method, "unknown target")
        if (payload.size > MAX_PAYLOAD) deny(fromId, targetId, method, "payload too large")
        if (targetId !in from.ipcImports) deny(fromId, targetId, method, "import not declared")
        if (method !in target.ipcExports) deny(fromId, targetId, method, "method not exported")
        if (!policy.isGranted(fromId, Capability.IPC_CALL)) deny(fromId, targetId, method, "ipc.call not granted")
        if (!allowRate(fromId, targetId)) deny(fromId, targetId, method, "rate limited")

        audit.append(AuditEntry(fromId, Capability.IPC_CALL.id, "$targetId.$method", -1, clock(), "invoked"))
        return try {
            withTimeout(TIMEOUT_MS) { dispatcher(targetId, method, payload) }
        } catch (e: TimeoutCancellationException) {
            throw ConsoleException.Timeout("ipc timeout: $targetId.$method")
        } catch (e: ConsoleException) {
            throw e
        } catch (e: Exception) {
            throw ConsoleException.InternalError(e.message ?: "ipc internal error")
        }
    }

    private suspend fun deny(fromId: String, targetId: String, method: String, reason: String): Nothing {
        audit.append(AuditEntry(fromId, Capability.IPC_CALL.id, "$targetId.$method", -1, clock(), "denied: $reason"))
        throw ConsoleException.Denied("ipc denied: $reason")
    }

    private suspend fun allowRate(fromId: String, targetId: String): Boolean = rateMutex.withLock {
        val now = clock()
        val q = recent.getOrPut(fromId to targetId) { ArrayDeque() }
        while (q.isNotEmpty() && now - q.first() > 1000L) q.removeFirst()
        if (q.size >= RATE_PER_SEC) return false
        q.addLast(now)
        true
    }

    companion object {
        const val MAX_PAYLOAD = 1 shl 20 // 1 MiB
        const val TIMEOUT_MS = 5000L
        const val RATE_PER_SEC = 10
    }
}
