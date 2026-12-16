package com.console.framework.core.crash

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 看门狗心跳表（01 §7 / 08 §5.8）：心跳 30s，超时 90s 判定假死。
 */
class ModuleWatchdog(
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()
    private val heartbeats = HashMap<String, Long>()

    suspend fun heartbeat(moduleId: String) = mutex.withLock {
        heartbeats[moduleId] = clock()
    }

    suspend fun remove(moduleId: String) = mutex.withLock {
        heartbeats.remove(moduleId)
    }

    /** 返回超时（假死）的模块 id 列表。 */
    suspend fun timedOut(): List<String> = mutex.withLock {
        val now = clock()
        heartbeats.filterValues { now - it > CrashGuard.WATCHDOG_TIMEOUT_MS }.keys.toList()
    }

    suspend fun lastHeartbeat(moduleId: String): Long? = mutex.withLock { heartbeats[moduleId] }
}
