package com.console.framework.api

/** 设备信息快照（06 §3 精确字段）。 */

data class DeviceIdentity(
    val manufacturer: String,
    val brand: String,
    val model: String,
    val device: String,
    val product: String,
    val board: String,
    val hardware: String,
)

data class SystemVersion(
    val androidVersion: String,
    val sdkInt: Int,
    val securityPatch: String,
    val buildId: String,
    val buildDisplay: String,
    val buildTags: String,
    val buildType: String,
    val fingerprint: String,
)

data class HardwareInfo(
    val cpuAbis: List<String>,
    val abi32: List<String>,
    val abi64: List<String>,
    val kernelVersion: String,
    val coreCount: Int,
    val memTotal: Long,
    val memAvailable: Long,
)

data class StorageInfo(val totalBytes: Long, val availableBytes: Long)

data class BatteryInfo(
    val level: Int,
    val charging: Boolean,
    val temperature: Float,
    val voltage: Int,
)

data class DisplayInfo(
    val width: Int,
    val height: Int,
    val densityDpi: Int,
    val density: Float,
    val refreshRate: Float,
)

data class LocaleInfo(
    val language: String,
    val country: String,
    val timeZoneId: String,
    val utcOffsetMs: Int,
)

enum class RootMethod { NONE, SU_BINARY, MAGISK, KERNELSU, APATCH, UNKNOWN }
enum class RootConfidence { NONE, LOW, MEDIUM, HIGH }

data class RootStatus(
    val detected: Boolean,
    val method: RootMethod,
    val confidence: RootConfidence,
    val rawHints: List<String>,
)

enum class PermissionState { GRANTED, DENIED, UNKNOWN }
enum class BackendMode { ADB, ROOT, UNKNOWN }
enum class PermissionGrant { GRANTED, DENIED, NOT_REQUESTED }

data class ShizukuStatus(
    val installed: Boolean,
    val versionCode: Int? = null,
    val binderAlive: Boolean = false,
    val permission: PermissionState = PermissionState.UNKNOWN,
    val mode: BackendMode = BackendMode.UNKNOWN,
)

data class DhizukuStatus(
    val installed: Boolean,
    val versionCode: Int? = null,
    val deviceOwnerActive: Boolean = false,
    val delegatedScopes: List<String> = emptyList(),
)

data class PermissionMatrix(
    val runtime: Map<String, PermissionGrant>,
    val special: Map<String, PermissionGrant>,
    val appOps: Map<String, Int>,
)

data class ConsoleStatus(
    val moduleCount: Int,
    val backendMatrix: Map<PrivilegeBackendId, Boolean>,
    val policyVersion: String,
    val killSwitch: Boolean,
)

data class DeviceInfoSnapshot(
    val device: DeviceIdentity,
    val system: SystemVersion,
    val hardware: HardwareInfo,
    val storage: StorageInfo,
    val battery: BatteryInfo,
    val display: DisplayInfo,
    val locale: LocaleInfo,
    val rootStatus: RootStatus,
    val shizuku: ShizukuStatus,
    val dhizuku: DhizukuStatus,
    val permissions: PermissionMatrix,
    val console: ConsoleStatus,
    val sampledAt: Long,
    val stale: Boolean = false,
)

interface DeviceInfoProvider {
    suspend fun snapshot(): DeviceInfoSnapshot
    fun subscribe(listener: (DeviceInfoSnapshot) -> Unit): AutoCloseable
}
