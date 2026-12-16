package com.console.framework.core.audit

import com.console.framework.api.AuditEntry
import com.console.framework.api.AuditLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * 审计日志（01 §10 / §14.5）：append-only + SHA-256 本地 hash 链；
 * 批量落盘（每 50 条或 5s），禁止主线程写盘。
 */
class AuditLogImpl(private val file: File? = null) : AuditLog {

    private val mutex = Mutex()
    private var lastHash: String = GENESIS
    private val buffer = ArrayList<AuditEntry>()
    private var lastFlushAt: Long = 0L

    init {
        loadLastHash()
    }

    override suspend fun append(entry: AuditEntry) {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val chained = entry.copy(hash = chainHash(lastHash, entry))
                lastHash = chained.hash
                buffer.add(chained)
                val now = System.currentTimeMillis()
                if (buffer.size >= 50 || now - lastFlushAt >= 5000) flushLocked(now)
            }
        }
    }

    override suspend fun query(moduleId: String?, from: Long, to: Long): List<AuditEntry> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                flushLocked(System.currentTimeMillis())
                val lines = ArrayList<String>()
                file?.let { f ->
                    if (f.exists()) {
                        f.forEachLine { lines.add(it) }
                    }
                }
                lines.mapNotNull { fromLine(it) }
                    .filter { (moduleId == null || it.moduleId == moduleId) && it.timestamp in from..to }
            }
        }

    private fun flushLocked(now: Long) {
        if (buffer.isEmpty()) return
        val f = file
        if (f != null) {
            try {
                f.parentFile?.mkdirs()
                val sb = StringBuilder()
                for (e in buffer) sb.append(toLine(e)).append('\n')
                f.appendText(sb.toString())
            } catch (_: Exception) {
            }
        }
        buffer.clear()
        lastFlushAt = now
    }

    private fun loadLastHash() {
        val f = file ?: return
        try {
            if (!f.exists()) return
            var lastLine: String? = null
            f.forEachLine { if (it.isNotBlank()) lastLine = it }
            lastLine?.let { fromLine(it)?.hash }?.let { if (it.isNotEmpty()) lastHash = it }
        } catch (_: Exception) {
        }
    }

    private fun chainHash(prev: String, e: AuditEntry): String {
        val material = "$prev|${e.moduleId ?: ""}|${e.capability ?: ""}|${e.action}|${e.uid}|${e.timestamp}|${e.result}"
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(material.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    private fun toLine(e: AuditEntry): String {
        val o = JSONObject()
        o.put("moduleId", e.moduleId ?: JSONObject.NULL)
        o.put("capability", e.capability ?: JSONObject.NULL)
        o.put("action", e.action)
        o.put("uid", e.uid)
        o.put("timestamp", e.timestamp)
        o.put("result", e.result)
        o.put("hash", e.hash)
        return o.toString()
    }

    private fun fromLine(line: String): AuditEntry? = try {
        val o = JSONObject(line)
        AuditEntry(
            moduleId = if (o.isNull("moduleId")) null else o.optString("moduleId"),
            capability = if (o.isNull("capability")) null else o.optString("capability"),
            action = o.optString("action"),
            uid = o.optInt("uid"),
            timestamp = o.optLong("timestamp"),
            result = o.optString("result"),
            hash = o.optString("hash"),
        )
    } catch (_: Exception) {
        null
    }

    companion object {
        private const val GENESIS = "genesis"
    }
}
