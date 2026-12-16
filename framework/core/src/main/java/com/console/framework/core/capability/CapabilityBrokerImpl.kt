package com.console.framework.core.capability

import com.console.framework.api.AuditEntry
import com.console.framework.api.AuditLog
import com.console.framework.api.Capability
import com.console.framework.api.CapabilityBroker
import com.console.framework.api.ConsoleException
import com.console.framework.api.ModuleRegistry
import com.console.framework.api.ModuleState
import com.console.framework.api.PolicyEngine
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

/** 单个能力的具体实现（time.system / clipboard.write / device.info …）。 */
fun interface CapabilityHandler {
    suspend fun handle(
        moduleId: String,
        capability: Capability,
        action: String,
        args: Map<String, Any?>,
    ): Any?
}

/**
 * 能力代理（01 §5.2）：每次 invoke 前校验
 * 模块存在 → 状态 ENABLED/RUNNING → 能力已授权 → 未命中 kill switch → 有 handler。
 * 未授权返回 Denied 并写审计。
 */
class CapabilityBrokerImpl(
    private val registry: ModuleRegistry,
    private val policy: PolicyEngine,
    private val audit: AuditLog,
    private val handlers: Map<Capability, CapabilityHandler>,
    private val killSwitchActive: suspend () -> Boolean = { false },
    private val uidProvider: () -> Int = { -1 },
) : CapabilityBroker {

    override suspend fun check(moduleId: String, capability: Capability): Boolean {
        if (capability.isReserved) return false
        if (killSwitchActive()) return false
        if (registry.get(moduleId) == null) return false
        val state = registry.getState(moduleId)
        if (state != ModuleState.ENABLED && state != ModuleState.RUNNING) return false
        if (!policy.isGranted(moduleId, capability)) return false
        return handlers.containsKey(capability)
    }

    @Suppress("UNCHECKED_CAST")
    override suspend fun <T> invoke(
        moduleId: String,
        capability: Capability,
        action: String,
        args: Map<String, Any?>,
    ): T {
        val allowed = check(moduleId, capability)
        audit.append(
            AuditEntry(
                moduleId = moduleId,
                capability = capability.id,
                action = action,
                uid = uidProvider(),
                timestamp = System.currentTimeMillis(),
                result = if (allowed) "allowed" else "denied",
            )
        )
        if (!allowed) throw ConsoleException.Denied("capability denied: ${capability.id}")
        val handler = handlers[capability] ?: throw ConsoleException.Denied("no handler: ${capability.id}")
        return try {
            withTimeout(DEFAULT_TIMEOUT_MS) { handler.handle(moduleId, capability, action, args) } as T
        } catch (e: TimeoutCancellationException) {
            throw ConsoleException.Timeout("capability timeout: ${capability.id}")
        } catch (e: ConsoleException) {
            throw e
        } catch (e: Exception) {
            throw ConsoleException.InternalError(e.message ?: "internal error")
        }
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 5000L
    }
}
