package com.console.module.floatingwindow

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import androidx.core.app.NotificationCompat
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 悬浮窗前台服务（04 §3）：TYPE_APPLICATION_OVERLAY 直角窗口；
 * 仅标题栏拖动；右下角手柄缩放（最小 160×200dp）；最小化 48dp 悬浮球；
 * 双击标题栏最大化/还原；坐标与尺寸全部 clamp 后持久化。
 */
class FloatingWindowService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var store: FloatingWindowStore
    private var root: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var minimized = false
    private var maximized = false
    private var savedMaxBounds: IntArray? = null
    private var lastMoveAt = 0L
    private var titleTapAt = 0L

    private val touchSlop: Int by lazy { ViewConfiguration.get(this).scaledTouchSlop }

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WindowManager::class.java)
        store = FloatingWindowStore(this)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_HIDE -> {
                hideEverything()
                return START_NOT_STICKY
            }
        }
        if (!android.provider.Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION_ID, buildNotification())
        when (intent?.action) {
            ACTION_MINIMIZE -> if (root != null) enterMinimized()
            ACTION_EXPAND -> if (root != null) leaveMinimized()
            else -> showWindow()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        clampCurrent()
    }

    override fun onDestroy() {
        detach()
        super.onDestroy()
    }

    // ---------- window ----------

    private fun showWindow() {
        if (root != null) {
            clampCurrent()
            store.setShowing(true)
            return
        }
        minimized = false
        maximized = false
        val w = dp(store.widthDp())
        val h = dp(store.heightDp())
        val lp = buildParams(w, h)
        attach(buildWindowView(), lp)
        store.setShowing(true)
        store.setMinimized(false)
    }

    private fun buildParams(w: Int, h: Int): WindowManager.LayoutParams {
        val (sw, sh) = screenSize()
        val lp = WindowManager.LayoutParams(
            w.coerceIn(dp(MIN_W), minOf(dp(MAX_W), sw)),
            h.coerceIn(dp(MIN_H), minOf(dp(MAX_H), sh)),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = store.x().coerceIn(0, (sw - lp.width).coerceAtLeast(0))
        lp.y = store.y().coerceIn(0, (sh - lp.height).coerceAtLeast(0))
        return lp
    }

    private fun buildWindowView(): View {
        val container = FrameLayout(this)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#202124"))
                setStroke(dp(1), Color.parseColor("#5F6368"))
                cornerRadius = 0f
            }
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#292A2D"))
            setPadding(dp(10), 0, dp(2), 0)
        }
        val title = TextView(this).apply {
            text = getString(R.string.floatingwindow_title)
            setTextColor(Color.parseColor("#E8EAED"))
            textSize = 14f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        bar.addView(title, LinearLayout.LayoutParams(0, dp(44), 1f))

        bar.addView(barButton("—") { enterMinimized() }, LinearLayout.LayoutParams(dp(44), dp(44)))
        bar.addView(barButton("□") { toggleMaximize() }, LinearLayout.LayoutParams(dp(44), dp(44)))
        bar.addView(barButton("×") { hideEverything() }, LinearLayout.LayoutParams(dp(44), dp(44)))
        attachDrag(bar)

        column.addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44)))

        val content = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#17181A"))
        }
        content.addView(
            TextClock(this).apply {
                format24Hour = "HH:mm:ss"
                format12Hour = "HH:mm:ss a"
                textSize = 28f
                gravity = Gravity.CENTER
                typeface = Typeface.MONOSPACE
                setTextColor(Color.parseColor("#81C995"))
            },
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT),
        )
        column.addView(content, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        container.addView(column, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        // 右下角缩放手柄（24dp 视觉）
        val handle = View(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#5F6368"))
            }
        }
        container.addView(
            handle,
            FrameLayout.LayoutParams(dp(24), dp(24), Gravity.END or Gravity.BOTTOM),
        )
        attachResize(handle)
        return container
    }

    private fun barButton(label: String, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#E8EAED"))
            textSize = 16f
            setOnClickListener { onClick() }
        }

    private fun buildBallView(): View {
        val ball = TextView(this).apply {
            text = "T"
            gravity = Gravity.CENTER
            textSize = 16f
            setTextColor(Color.parseColor("#FFFFFF"))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#1A73E8"))
            }
        }
        return ball
    }

    private fun attach(v: View, lp: WindowManager.LayoutParams) {
        detach()
        try {
            wm.addView(v, lp)
            root = v
            params = lp
        } catch (_: Throwable) {
            root = null
            params = null
            stopSelf()
        }
    }

    private fun detach() {
        val r = root
        if (r != null) {
            try {
                wm.removeView(r)
            } catch (_: Throwable) {
            }
        }
        root = null
        params = null
    }

    private fun hideEverything() {
        detach()
        store.setShowing(false)
        store.setMinimized(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun enterMinimized() {
        if (root == null) return
        minimized = true
        maximized = false
        store.setMinimized(true)
        val size = dp(48)
        val lp = params ?: buildParams(size, size)
        val (sw, sh) = screenSize()
        lp.width = size
        lp.height = size
        lp.x = lp.x.coerceIn(0, (sw - size).coerceAtLeast(0))
        lp.y = lp.y.coerceIn(0, (sh - size).coerceAtLeast(0))
        attach(buildBallView(), lp)
        val r = root
        if (r != null) attachBallTouch(r)
    }

    private fun leaveMinimized() {
        if (root == null) return
        minimized = false
        store.setMinimized(false)
        val w = dp(store.widthDp())
        val h = dp(store.heightDp())
        val lp = params ?: buildParams(w, h)
        val (sw, sh) = screenSize()
        lp.width = w.coerceIn(dp(MIN_W), minOf(dp(MAX_W), sw))
        lp.height = h.coerceIn(dp(MIN_H), minOf(dp(MAX_H), sh))
        lp.x = lp.x.coerceIn(0, (sw - lp.width).coerceAtLeast(0))
        lp.y = lp.y.coerceIn(0, (sh - lp.height).coerceAtLeast(0))
        attach(buildWindowView(), lp)
    }

    private fun attachBallTouch(ball: View) {
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var downAt = 0L
        var moved = false
        ball.setOnTouchListener { _, ev ->
            val lp = params ?: return@setOnTouchListener false
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    startX = lp.x
                    startY = lp.y
                    downAt = SystemClock.uptimeMillis()
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downRawX
                    val dy = ev.rawY - downRawY
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) moved = true
                    if (moved) moveTo((startX + dx).toInt(), (startY + dy).toInt())
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val dur = SystemClock.uptimeMillis() - downAt
                    if (!moved) {
                        if (dur >= 500L) hideEverything() else leaveMinimized()
                    } else {
                        savePosition()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun attachDrag(bar: View) {
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        bar.setOnTouchListener { _, ev ->
            val lp = params ?: return@setOnTouchListener false
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    startX = lp.x
                    startY = lp.y
                    moved = false
                    lastMoveAt = 0L
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downRawX
                    val dy = ev.rawY - downRawY
                    if (!moved && (abs(dx) > touchSlop || abs(dy) > touchSlop)) moved = true
                    if (moved) {
                        val now = SystemClock.uptimeMillis()
                        if (now - lastMoveAt >= 16L) {
                            lastMoveAt = now
                            moveTo((startX + dx).toInt(), (startY + dy).toInt())
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) {
                        savePosition()
                    } else if (store.doubleTapMax()) {
                        val now = SystemClock.uptimeMillis()
                        if (now - titleTapAt <= 300L) {
                            titleTapAt = 0L
                            toggleMaximize()
                        } else {
                            titleTapAt = now
                        }
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun attachResize(handle: View) {
        var downRawX = 0f
        var downRawY = 0f
        var startW = 0
        var startH = 0
        handle.setOnTouchListener { _, ev ->
            val lp = params ?: return@setOnTouchListener false
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    startW = lp.width
                    startH = lp.height
                    lastMoveAt = 0L
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val now = SystemClock.uptimeMillis()
                    if (now - lastMoveAt >= 16L) {
                        lastMoveAt = now
                        val (sw, sh) = screenSize()
                        val nw = (startW + (ev.rawX - downRawX)).toInt()
                            .coerceIn(dp(MIN_W), minOf(dp(MAX_W), sw))
                        val nh = (startH + (ev.rawY - downRawY)).toInt()
                            .coerceIn(dp(MIN_H), minOf(dp(MAX_H), sh))
                        lp.width = nw
                        lp.height = nh
                        lp.x = lp.x.coerceIn(0, (sw - nw).coerceAtLeast(0))
                        lp.y = lp.y.coerceIn(0, (sh - nh).coerceAtLeast(0))
                        updateLayout()
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    store.saveBounds(pxToDp(lp.width), pxToDp(lp.height))
                    true
                }
                else -> false
            }
        }
    }

    private fun toggleMaximize() {
        val lp = params ?: return
        val (sw, sh) = screenSize()
        if (!maximized) {
            savedMaxBounds = intArrayOf(lp.width, lp.height, lp.x, lp.y)
            lp.width = sw
            lp.height = sh
            lp.x = 0
            lp.y = 0
            maximized = true
        } else {
            val b = savedMaxBounds
            if (b != null) {
                lp.width = b[0]
                lp.height = b[1]
                lp.x = b[2]
                lp.y = b[3]
            }
            maximized = false
        }
        updateLayout()
    }

    private fun moveTo(x: Int, y: Int) {
        val lp = params ?: return
        val (sw, sh) = screenSize()
        lp.x = x.coerceIn(0, (sw - lp.width).coerceAtLeast(0))
        lp.y = y.coerceIn(0, (sh - lp.height).coerceAtLeast(0))
        updateLayout()
    }

    private fun updateLayout() {
        val r = root ?: return
        val lp = params ?: return
        try {
            wm.updateViewLayout(r, lp)
        } catch (_: Throwable) {
        }
    }

    private fun savePosition() {
        val lp = params ?: return
        store.savePosition(lp.x, lp.y)
    }

    private fun clampCurrent() {
        if (root == null) return
        val lp = params ?: return
        val (sw, sh) = screenSize()
        lp.width = lp.width.coerceIn(dp(MIN_W), minOf(dp(MAX_W), sw))
        lp.height = lp.height.coerceIn(dp(MIN_H), minOf(dp(MAX_H), sh))
        lp.x = lp.x.coerceIn(0, (sw - lp.width).coerceAtLeast(0))
        lp.y = lp.y.coerceIn(0, (sh - lp.height).coerceAtLeast(0))
        updateLayout()
    }

    private fun screenSize(): Pair<Int, Int> {
        val dm = resources.displayMetrics
        return dm.widthPixels to dm.heightPixels
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()
    private fun pxToDp(px: Int): Int = (px / resources.displayMetrics.density).roundToInt()

    // ---------- notification ----------

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.floatingwindow_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                )
            )
        }
    }

    private fun buildNotification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_window)
        .setContentTitle(getString(R.string.floatingwindow_title))
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setShowWhen(false)
        .setContentIntent(
            PendingIntent.getActivity(
                this,
                0,
                packageManager.getLaunchIntentForPackage(packageName),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        )
        .build()

    companion object {
        const val ACTION_SHOW = "com.console.module.floatingwindow.action.SHOW"
        const val ACTION_MINIMIZE = "com.console.module.floatingwindow.action.MINIMIZE"
        const val ACTION_EXPAND = "com.console.module.floatingwindow.action.EXPAND"
        const val ACTION_HIDE = "com.console.module.floatingwindow.action.HIDE"
        const val NOTIFICATION_ID = 0x52A1
        const val CHANNEL_ID = "com.console.module.floatingwindow.channel"
        const val MIN_W = 160
        const val MAX_W = 1024
        const val MIN_H = 200
        const val MAX_H = 2048
    }
}
