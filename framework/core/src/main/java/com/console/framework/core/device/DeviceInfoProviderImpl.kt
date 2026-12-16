package com.console.framework.core.device

import android.app.ActivityManager
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.Display
import com.console.framework.api.BackendMode
import com.console.framework.api.BatteryInfo
import com.console.framework.api.ConsoleStatus
import com.console.framework.api.DeviceIdentity
import com.console.framework.api.DeviceInfoProvider
import com.console.framework.api.DeviceInfoSnapshot
import com.console.framework.api.DhizukuStatus
import com.console.framework.api.DisplayInfo
import com.console.framework.api.HardwareInfo
import com.console.framework.api.LocaleInfo
import com.console.framework.api.PermissionGrant
import com.console.framework.api.PermissionMatrix
import com.console.framework.api.PermissionState
import com.console.framework.api.RootConfidence
import com.console.framework.api.RootMethod
import com.console.framework.api.RootStatus
import com.console.framework.api.ShizukuStatus
import com.console.framework.api.StorageInfo
import com.console.framework.api.SystemVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.TimeZone

/**
 * DeviceInfoProvider 实现（06）：静态字段一次读取缓存；battery/内存/时间每次采；
 * shizuku/dhizuku/permission/console 由 app 注入回调（core 禁止 import 具体类）。
 */
class DeviceInfoProviderImpl(
    private val context: Context,
    private val shizukuStatus: suspend () -> ShizukuStatus = { ShizukuStatus(installed = false) },
    private val dhizukuStatus: suspend () -> DhizukuStatus = { DhizukuStatus(installed = false) },
    private val consoleStatus: suspend () -> ConsoleStatus =
        { ConsoleStatus(0, emptyMap(), "1.0.0", false) },
    private val clock: () -> Long = System::currentTimeMillis,
) : DeviceInfoProvider {

    private data class StaticPart(
        val device: DeviceIdentity,
        val system: SystemVersion,
        val hardware: HardwareInfo,
        val storage: StorageInfo,
        val display: DisplayInfo,
        val locale: LocaleInfo,
        val rootStatus: RootStatus,
    )

    @Volatile
    private var cached: StaticPart? = null

    override suspend fun snapshot(): DeviceInfoSnapshot = withContext(Dispatchers.IO) {
        val s = cached ?: readStatic().also { cached = it }
        DeviceInfoSnapshot(
            device = s.device,
            system = s.system,
            hardware = readVolatileHardware(s.hardware),
            storage = s.storage,
            battery = readBattery(),
            display = readDisplay(s.display),
            locale = s.locale,
            rootStatus = s.rootStatus,
            shizuku = safeShizuku(),
            dhizuku = safeDhizuku(),
            permissions = readPermissions(),
            console = safeConsole(),
            sampledAt = clock(),
        )
    }

    /** 手动全量重采（06 §4 手动刷新）。 */
    suspend fun refresh(): DeviceInfoSnapshot {
        cached = null
        return snapshot()
    }

    private val scope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.Default
    )

    override fun subscribe(listener: (DeviceInfoSnapshot) -> Unit): AutoCloseable {
        val job = scope.launch {
            while (isActive) {
                try {
                    listener(snapshot())
                } catch (_: Throwable) {
                }
                delay(1000L)
            }
        }
        return AutoCloseable { job.cancel() }
    }

    private suspend fun safeShizuku(): ShizukuStatus = try {
        shizukuStatus()
    } catch (_: Throwable) {
        ShizukuStatus(installed = false, permission = PermissionState.UNKNOWN, mode = BackendMode.UNKNOWN)
    }

    private suspend fun safeDhizuku(): DhizukuStatus = try {
        dhizukuStatus()
    } catch (_: Throwable) {
        DhizukuStatus(installed = false)
    }

    private suspend fun safeConsole(): ConsoleStatus = try {
        consoleStatus()
    } catch (_: Throwable) {
        ConsoleStatus(0, emptyMap(), "1.0.0", false)
    }

    private fun readStatic(): StaticPart {
        val locale = Locale.getDefault()
        val tz = TimeZone.getDefault()
        val dm = context.resources.displayMetrics
        return StaticPart(
            device = DeviceIdentity(
                manufacturer = Build.MANUFACTURER,
                brand = Build.BRAND,
                model = Build.MODEL,
                device = Build.DEVICE,
                product = Build.PRODUCT,
                board = Build.BOARD,
                hardware = Build.HARDWARE,
            ),
            system = SystemVersion(
                androidVersion = Build.VERSION.RELEASE,
                sdkInt = Build.VERSION.SDK_INT,
                securityPatch = Build.VERSION.SECURITY_PATCH ?: "",
                buildId = Build.ID,
                buildDisplay = Build.DISPLAY,
                buildTags = Build.TAGS ?: "",
                buildType = Build.TYPE,
                fingerprint = Build.FINGERPRINT,
            ),
            hardware = HardwareInfo(
                cpuAbis = Build.SUPPORTED_ABIS.toList(),
                abi32 = Build.SUPPORTED_32_BIT_ABIS.toList(),
                abi64 = Build.SUPPORTED_64_BIT_ABIS.toList(),
                kernelVersion = System.getProperty("os.version") ?: "",
                coreCount = Runtime.getRuntime().availableProcessors(),
                memTotal = 0L,
                memAvailable = 0L,
            ),
            storage = readStorage(),
            display = DisplayInfo(
                width = dm.widthPixels,
                height = dm.heightPixels,
                densityDpi = dm.densityDpi,
                density = dm.density,
                refreshRate = readRefreshRate(),
            ),
            locale = LocaleInfo(
                language = locale.language,
                country = locale.country,
                timeZoneId = tz.id,
                utcOffsetMs = tz.getOffset(clock()),
            ),
            rootStatus = detectRoot(),
        )
    }

    private fun readStorage(): StorageInfo = try {
        val path = android.os.Environment.getDataDirectory().path
        val stat = android.os.StatFs(path)
        StorageInfo(
            totalBytes = stat.totalBytes.coerceAtLeast(0L),
            availableBytes = stat.availableBytes.coerceAtLeast(0L),
        )
    } catch (_: Throwable) {
        StorageInfo(0L, 0L)
    }

    private fun readVolatileHardware(base: HardwareInfo): HardwareInfo {
        return try {
            val am = context.getSystemService(ActivityManager::class.java)
            val mi = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(mi)
            base.copy(memTotal = mi.totalMem, memAvailable = mi.availMem)
        } catch (_: Throwable) {
            base
        }
    }

    private fun readRefreshRate(): Float = try {
        val dm = context.getSystemService(DisplayManager::class.java)
        dm?.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate ?: 60f
    } catch (_: Throwable) {
        60f
    }

    private fun readDisplay(base: DisplayInfo): DisplayInfo =
        try {
            base.copy(refreshRate = readRefreshRate())
        } catch (_: Throwable) {
            base
        }

    private fun readBattery(): BatteryInfo = try {
        val level = context.getSystemService(BatteryManager::class.java)
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val intent: Intent? =
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        BatteryInfo(
            level = level,
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL,
            temperature = (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f,
            voltage = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0,
        )
    } catch (_: Throwable) {
        BatteryInfo(level = -1, charging = false, temperature = 0f, voltage = 0)
    }

    private fun readPermissions(): PermissionMatrix {
        val runtime = LinkedHashMap<String, PermissionGrant>()
        val rtPerms = listOf(
            "android.permission.POST_NOTIFICATIONS",
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.CAMERA",
            "android.permission.RECORD_AUDIO",
        )
        for (p in rtPerms) {
            runtime[p] = when (context.checkSelfPermission(p)) {
                PackageManager.PERMISSION_GRANTED -> PermissionGrant.GRANTED
                else -> PermissionGrant.DENIED
            }
        }
        val special = LinkedHashMap<String, PermissionGrant>()
        special["overlay"] = grant(Settings.canDrawOverlays(context))
        special["notification"] = grant(
            context.checkSelfPermission("android.permission.POST_NOTIFICATIONS") ==
                PackageManager.PERMISSION_GRANTED
        )
        special["usage_stats"] = grant(checkUsageStats())
        special["accessibility"] = grant(checkAccessibility())
        special["battery_optimization"] = grant(
            (context.getSystemService(PowerManager::class.java))?.isIgnoringBatteryOptimizations(
                context.packageName
            ) == true
        )
        special["device_admin"] = grant(
            (context.getSystemService(android.app.admin.DevicePolicyManager::class.java))
                ?.isAdminActive(
                    android.content.ComponentName(
                        context,
                        "com.console.framework.privileged.ConsoleDeviceAdminReceiver"
                    )
                ) == true
        )
        val appOps = LinkedHashMap<String, Int>()
        try {
            val aom = context.getSystemService(AppOpsManager::class.java)
            if (aom != null) {
                appOps["RUN_ANY_IN_BACKGROUND"] = checkOpNoThrowCompat(
                    aom, AppOpsManager.OPSTR_RUN_ANY_IN_BACKGROUND
                )
            }
        } catch (_: Throwable) {
        }
        return PermissionMatrix(runtime, special, appOps)
    }

    private fun grant(ok: Boolean): PermissionGrant =
        if (ok) PermissionGrant.GRANTED else PermissionGrant.DENIED

    private fun checkOpNoThrowCompat(aom: AppOpsManager, op: String): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            aom.unsafeCheckOpNoThrow(op, context.applicationInfo.uid, context.packageName)
        } else {
            @Suppress("DEPRECATION")
            aom.checkOpNoThrow(op, context.applicationInfo.uid, context.packageName)
        }
    }

    private fun checkUsageStats(): Boolean = try {
        val aom = context.getSystemService(AppOpsManager::class.java)
        if (aom == null) false else
            checkOpNoThrowCompat(aom, AppOpsManager.OPSTR_GET_USAGE_STATS) == AppOpsManager.MODE_ALLOWED
    } catch (_: Throwable) {
        false
    }

    private fun checkAccessibility(): Boolean = try {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        enabled.contains(context.packageName)
    } catch (_: Throwable) {
        false
    }

    /** 只读启发式 root 检测（06 §3.8）：只读属性与路径，不执行、不修改。 */
    private fun detectRoot(): RootStatus {
        val hints = ArrayList<String>()
        val suPaths = listOf(
            "/system/bin/su", "/system/xbin/su", "/sbin/su",
            "/su/bin/su", "/data/local/su", "/data/adb/su",
        )
        for (p in suPaths) {
            try {
                if (File(p).exists()) hints.add(p)
            } catch (_: Throwable) {
            }
        }
        val magisk = exists("/data/adb/magisk")
        val kernelsu = exists("/data/adb/ksu")
        val apatch = exists("/data/adb/apd")
        if (magisk) hints.add("/data/adb/magisk")
        if (kernelsu) hints.add("/data/adb/ksu")
        if (apatch) hints.add("/data/adb/apd")

        val secure = readProp("ro.secure")
        val debuggable = readProp("ro.debuggable")
        if (secure == "0") hints.add("ro.secure=0")
        if (debuggable == "1") hints.add("ro.debuggable=1")
        if ((Build.TAGS ?: "").contains("test-keys")) hints.add("test-keys")

        val method = when {
            magisk -> RootMethod.MAGISK
            kernelsu -> RootMethod.KERNELSU
            apatch -> RootMethod.APATCH
            hints.isNotEmpty() -> RootMethod.SU_BINARY
            else -> RootMethod.NONE
        }
        val confidence = when {
            method == RootMethod.MAGISK || method == RootMethod.KERNELSU || method == RootMethod.APATCH -> RootConfidence.HIGH
            hints.any { it.startsWith("/") } -> RootConfidence.MEDIUM
            hints.isNotEmpty() -> RootConfidence.LOW
            else -> RootConfidence.NONE
        }
        return RootStatus(
            detected = hints.isNotEmpty(),
            method = method,
            confidence = confidence,
            rawHints = hints,
        )
    }

    private fun exists(path: String): Boolean = try {
        File(path).exists()
    } catch (_: Throwable) {
        false
    }

    private fun readProp(name: String): String? = try {
        val p = ProcessBuilder("getprop", name).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText().trim()
        p.waitFor()
        out.ifEmpty { null }
    } catch (_: Throwable) {
        null
    }
}
