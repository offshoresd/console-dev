package com.console.framework.core.host

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.console.framework.api.Capability
import com.console.framework.api.DeviceInfoProvider
import com.console.framework.core.capability.CapabilityHandler

/**
 * 框架侧能力代理的默认 handler（01 §5）：time.system / device.info /
 * clipboard.read/write / vibrate。模块不能直接碰这些系统 API，统一走这里。
 */
class SystemHostApis(
    private val context: Context,
    private val deviceInfo: DeviceInfoProvider,
) {
    fun handlers(): Map<Capability, CapabilityHandler> = mapOf(
        Capability.TIME_SYSTEM to CapabilityHandler { _, _, action, _ ->
            when (action) {
                "now", "nowMillis" -> System.currentTimeMillis()
                "zoneId" -> java.util.TimeZone.getDefault().id
                "offsetMs" -> java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis())
                else -> System.currentTimeMillis()
            }
        },
        Capability.DEVICE_INFO to CapabilityHandler { _, _, _, _ -> deviceInfo.snapshot() },
        Capability.CLIPBOARD_WRITE to CapabilityHandler { _, _, _, args ->
            val text = args["text"]?.toString() ?: ""
            if (text.length > 4096) throw IllegalArgumentException("copy text too long")
            val cm = context.getSystemService(ClipboardManager::class.java)
            cm?.setPrimaryClip(ClipData.newPlainText("console", text))
            true
        },
        Capability.CLIPBOARD_READ to CapabilityHandler { _, _, _, _ ->
            val cm = context.getSystemService(ClipboardManager::class.java)
            cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString() ?: ""
        },
        Capability.VIBRATE to CapabilityHandler { _, _, _, args ->
            val ms = (args["ms"] as? Number)?.toLong()?.coerceIn(1L, 500L) ?: 12L
            val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Vibrator::class.java)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            }
            true
        },
    )
}
