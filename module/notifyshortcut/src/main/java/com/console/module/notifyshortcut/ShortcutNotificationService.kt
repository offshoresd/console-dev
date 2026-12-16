package com.console.module.notifyshortcut

import android.Manifest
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
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 常驻通知实现（03 §3）。
 * 直接通过 NotificationManager 发布 ongoing 通知，不依赖前台服务，
 * 避免 Android 12+ 从后台启动 FGS 的限制导致宿主“启动”失败。
 */
class ShortcutNotificationService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        stopSelf(startId)
        return START_NOT_STICKY
    }

    companion object {
        private val runningState = MutableStateFlow(false)
        val running = runningState.asStateFlow()

        fun hasNotificationPermission(context: Context): Boolean = Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        fun isRunning(context: Context): Boolean = try {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm?.activeNotifications?.any { it.id == NOTIFICATION_ID } == true
        } catch (_: Throwable) {
            false
        }

        fun refreshRunning(context: Context) {
            runningState.value = isRunning(context)
        }

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notifyshortcut_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                )
                ch.setShowBadge(false)
                nm.createNotificationChannel(ch)
            }
        }

        private fun buildNotification(
            context: Context,
            entries: List<NotificationShortcutEntry>,
        ): android.app.Notification {
            val main = entries.firstOrNull()
            val b = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_shortcut)
                .setContentTitle(context.getString(R.string.notifyshortcut_notification_title))
                .setContentText(main?.title)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setAutoCancel(false)
                .setShowWhen(false)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            if (main != null) b.setContentIntent(proxyIntent(context, main.packageName, main.requestCode))
            for (e in entries.filter { it.requestCode in 1..3 }) {
                b.addAction(0, e.title, proxyIntent(context, e.packageName, e.requestCode))
            }
            return b.build()
        }

        /** 显式 PendingIntent 指向透明代理 Activity（规避 Android 12+ trampoline 限制）。 */
        private fun proxyIntent(context: Context, packageName: String, requestCode: Int): PendingIntent {
            val i = Intent(context, ShortcutLaunchProxyActivity::class.java)
                .putExtra(ShortcutLaunchProxyActivity.EXTRA_PACKAGE, packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return PendingIntent.getActivity(
                context,
                requestCode,
                i,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }

        fun requestStart(context: Context, entries: List<NotificationShortcutEntry>): Boolean {
            if (entries.isEmpty() || !hasNotificationPermission(context)) return false
            return try {
                ensureChannel(context)
                NotificationManagerCompat.from(context)
                    .notify(NOTIFICATION_ID, buildNotification(context, entries))
                runningState.value = true
                true
            } catch (_: Throwable) {
                false
            }
        }

        fun requestStop(context: Context): Boolean = try {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
            runningState.value = false
            true
        } catch (_: Throwable) {
            false
        }

        const val NOTIFICATION_ID = 0x51A1
        const val CHANNEL_ID = "com.console.module.notifyshortcut.channel"
    }
}
