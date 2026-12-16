package com.console.framework.api

/**
 * 能力枚举（01 §5.1 / 07 §5）。
 *
 * 文档写「固定 24 项」，但 01 §5.1 表格实际枚举 27 个 id，本实现以表格 id 为准（见 notes/02-文档差异记录.md）。
 */
enum class Capability(val id: String, val sensitivity: CapabilitySensitivity) {
    TIME_SYSTEM("time.system", CapabilitySensitivity.NORMAL),
    DEVICE_INFO("device.info", CapabilitySensitivity.NORMAL),
    CLIPBOARD_READ("clipboard.read", CapabilitySensitivity.NORMAL),
    CLIPBOARD_WRITE("clipboard.write", CapabilitySensitivity.MEDIUM),
    FILES_SANDBOX_RW("files.sandbox.rw", CapabilitySensitivity.MEDIUM),
    FILES_PICK("files.pick", CapabilitySensitivity.MEDIUM),
    FILES_MANAGE("files.manage", CapabilitySensitivity.HIGH),
    NETWORK_HTTP("network.http", CapabilitySensitivity.HIGH),
    NETWORK_RAW("network.raw", CapabilitySensitivity.HIGH),
    APPS_QUERY("apps.query", CapabilitySensitivity.MEDIUM),
    APPS_LAUNCH("apps.launch", CapabilitySensitivity.MEDIUM),
    APPS_FORCE_STOP("apps.force_stop", CapabilitySensitivity.HIGH),
    APPS_UNINSTALL("apps.uninstall", CapabilitySensitivity.HIGH),
    NOTIFICATIONS_POST("notifications.post", CapabilitySensitivity.MEDIUM),
    OVERLAY_SHOW("overlay.show", CapabilitySensitivity.MEDIUM),
    USAGE_STATS("usage_stats", CapabilitySensitivity.HIGH),
    ACCESSIBILITY_SERVICE("accessibility.service", CapabilitySensitivity.HIGH),
    CONTACTS("contacts", CapabilitySensitivity.HIGH),
    SMS("sms", CapabilitySensitivity.HIGH),
    LOCATION("location", CapabilitySensitivity.HIGH),
    CAMERA("camera", CapabilitySensitivity.HIGH),
    MIC("mic", CapabilitySensitivity.HIGH),
    VIBRATE("vibrate", CapabilitySensitivity.NORMAL),
    WAKE_LOCK("wake_lock", CapabilitySensitivity.NORMAL),
    SCHEDULE("schedule", CapabilitySensitivity.NORMAL),
    IPC_CALL("ipc.call", CapabilitySensitivity.HIGH),
    FRAMEWORK_MANAGE("framework.manage", CapabilitySensitivity.RESERVED);

    val isReserved: Boolean get() = sensitivity == CapabilitySensitivity.RESERVED
    val requiresAdmin: Boolean get() = sensitivity == CapabilitySensitivity.HIGH

    companion object {
        private val byId: Map<String, Capability> = entries.associateBy { it.id }
        val ALL_IDS: List<String> = entries.map { it.id }
        fun fromId(id: String): Capability? = byId[id]
        fun isKnown(id: String): Boolean = byId.containsKey(id)
    }
}

enum class CapabilitySensitivity { NORMAL, MEDIUM, HIGH, RESERVED }
