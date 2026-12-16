package com.console.module.notifyshortcut

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 常驻通知前台服务（03 §3）：foregroundServiceType=specialUse；低重要性、
 * ongoing、onlyAlertOnce、silent、autoCancel=false、showWhen=false；
 * 通知 ID 固定 0x51A1，渠道 ID com.console.module.notifyshortcut.channel。
 */
class ShortcutNotificationService : Service() {

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val entries = ShortcutStore(this).load()
        startForeground(NOTIFICATION_ID, buildNotification(entries))
        if (entries.isEmpty() || !hasNotificationPermission(this)) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        runningState.value = true
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        runningState.value = false
        super.onDestroy()
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notifyshortcut_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            )
            ch.setShowBadge(false)
            nm.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(entries: List<NotificationShortcutEntry>): Notification {
        val main = entries.firstOrNull()
        val b = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shortcut)
            .setContentTitle(getString(R.string.notifyshortcut_notification_title))
            .setContentText(main?.title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setAutoCancel(false)
            .setShowWhen(false)
        if (main != null) b.setContentIntent(proxyIntent(main.packageName, main.requestCode))

        for (e in entries.filter { it.requestCode in 1..3 }) {
            b.addAction(0, e.title, proxyIntent(e.packageName, e.requestCode))
        }
        return b.build()
    }

    /** 显式 PendingIntent 指向透明代理 Activity（规避 Android 12+ trampoline 限制）。 */
    private fun proxyIntent(packageName: String, requestCode: Int): PendingIntent {
        val i = Intent(this, ShortcutLaunchProxyActivity::class.java)
            .putExtra(ShortcutLaunchProxyActivity.EXTRA_PACKAGE, packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(
            this,
            requestCode,
            i,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    companion object {
        private val runningState = MutableStateFlow(false)
        val running = runningState.asStateFlow()

        fun hasNotificationPermission(context: Context): Boolean = Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        fun requestStart(context: Context, entries: List<NotificationShortcutEntry>): Boolean {
            if (entries.isEmpty() || !hasNotificationPermission(context)) return false
            return try {
                context.startForegroundService(Intent(context, ShortcutNotificationService::class.java)) != null
            } catch (_: IllegalStateException) {
                false
            } catch (_: SecurityException) {
                false
            }
        }

        fun requestStop(context: Context): Boolean = try {
            context.stopService(Intent(context, ShortcutNotificationService::class.java))
            true // Stopping an already stopped service is also a success.
        } catch (_: SecurityException) {
            false
        }

        const val NOTIFICATION_ID = 0x51A1
        const val CHANNEL_ID = "com.console.module.notifyshortcut.channel"
    }
}
