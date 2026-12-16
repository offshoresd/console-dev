package com.console.framework.core.crash

import com.console.framework.api.ModuleRegistry
import com.console.framework.api.ModuleState
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 崩溃熔断（07 §2 / 01 §7.2）：60s 内 3 次启动崩溃 → 自动 DISABLED，保留数据。
 */
class CrashGuard(
    private val registry: ModuleRegistry,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()
    private val crashes = HashMap<String, MutableList<Long>>()

    /** 记录一次崩溃；返回是否已熔断（true = 模块被置为 DISABLED）。 */
    suspend fun recordCrash(moduleId: String): Boolean = mutex.withLock {
        val now = clock()
        val list = crashes.getOrPut(moduleId) { mutableListOf() }
        list.add(now)
        list.removeAll { now - it > WINDOW_MS }
        if (list.size >= THRESHOLD) {
            crashes.remove(moduleId)
            try {
                registry.setState(moduleId, ModuleState.DISABLED)
            } catch (_: Exception) {
            }
            return true
        }
        false
    }

    /** 指数退避：1→2→4→8→16s（上限 16s）。 */
    fun backoffMs(attempt: Int): Long {
        val safe = attempt.coerceIn(1, 5)
        return (1L shl (safe - 1)).coerceAtMost(16) * 1000L
    }

    suspend fun clear(moduleId: String) = mutex.withLock {
        crashes.remove(moduleId)
    }

    companion object {
        const val THRESHOLD = 3
        const val WINDOW_MS = 60_000L
        const val WATCHDOG_TIMEOUT_MS = 90_000L
        const val HEARTBEAT_MS = 30_000L
    }
}
