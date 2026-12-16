package com.console.framework.core.manifest

import com.console.framework.api.Capability
import com.console.framework.api.FrameworkVersion
import com.console.framework.api.InstallRejection
import com.console.framework.api.ModuleManifest
import com.console.framework.api.ModuleRuntimeType
import org.json.JSONObject

sealed interface ManifestValidation {
    data class Valid(val manifest: ModuleManifest) : ManifestValidation
    data class Invalid(val rejection: InstallRejection, val detail: String) : ManifestValidation
}

/** 校验上下文（来自注册表/系统 Manifest 的已知信息）。 */
data class ValidationContext(
    val existingIds: Set<String> = emptySet(),
    val existingPackages: Set<String> = emptySet(),
    val availableModuleIds: Set<String> = emptySet(),
    /** 模块 AndroidManifest 中实际声明的权限集合；null 表示未知（跳过第 4 步）。 */
    val declaredPermissions: Set<String>? = null,
    val frameworkVersion: String = FrameworkVersion.CURRENT,
) {
    companion object {
        val EMPTY = ValidationContext()
    }
}

/**
 * 02 §2.2 字段约束与 §2.3 校验顺序（签名校验由 Ed25519Verifier 先行完成）。
 */
object ModuleManifestValidator {

    private val ID_REGEX = Regex("^[a-z][a-z0-9-]{1,63}$")
    private val VERSION_REGEX = Regex("^\\d+\\.\\d+\\.\\d+$")
    private val PACKAGE_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")
    private val ENTRY_REGEX = Regex("^[a-zA-Z_][a-zA-Z0-9_]*(\\.[a-zA-Z_][a-zA-Z0-9_]*)+$")
    private val METHOD_REGEX = Regex("^[a-z][a-zA-Z0-9]{0,63}$")
    private val PERMISSION_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_.]*$")
    private const val PACKAGE_PREFIX = "com.console.module."

    /** 解析 JSON 文本并校验。 */
    fun parse(json: String, context: ValidationContext = ValidationContext.EMPTY): ManifestValidation {
        val obj = try {
            JSONObject(json)
        } catch (e: Exception) {
            return ManifestValidation.Invalid(InstallRejection.INVALID_MANIFEST, "JSON 解析失败")
        }
        // 02 §2.3 第 3 步：能力必须全部是已知枚举且非保留项（不静默降级）
        obj.optJSONArray("capabilities")?.let { arr ->
            for (i in 0 until arr.length()) {
                val raw = arr.optString(i)
                val cap = Capability.fromId(raw)
                    ?: return ManifestValidation.Invalid(InstallRejection.INVALID_CAPABILITY, "未知能力: $raw")
                if (cap.isReserved) {
                    return ManifestValidation.Invalid(InstallRejection.INVALID_CAPABILITY, "模块不可申请保留能力: $raw")
                }
            }
        }
        val manifest = try {
            readManifest(obj)
        } catch (e: Exception) {
            return ManifestValidation.Invalid(InstallRejection.INVALID_MANIFEST, e.message ?: "字段读取失败")
        }
        return validate(manifest, context)
    }

    private fun readManifest(obj: JSONObject): ModuleManifest {
        val id = obj.optString("id")
        val name = obj.optString("name")
        val version = obj.optString("version")
        val packageName = obj.optString("packageName")
        val entry = obj.optString("entry")
        val runtimeWire = obj.optString("runtime")
        val runtime = ModuleRuntimeType.fromWire(runtimeWire) ?: ModuleRuntimeType.BUILTIN
        val caps = mutableListOf<Capability>()
        val capArr = obj.optJSONArray("capabilities")
        if (capArr != null) {
            for (i in 0 until capArr.length()) {
                val raw = capArr.optString(i)
                caps.add(Capability.fromId(raw) ?: Capability.TIME_SYSTEM)
            }
        }
        val perms = mutableListOf<String>()
        val perArr = obj.optJSONArray("permissions")
        if (perArr != null) {
            for (i in 0 until perArr.length()) perms.add(perArr.optString(i))
        }
        val ipc = obj.optJSONObject("ipc")
        val exports = mutableListOf<String>()
        val imports = mutableListOf<String>()
        if (ipc != null) {
            ipc.optJSONArray("exports")?.let { a ->
                for (i in 0 until a.length()) exports.add(a.optString(i))
            }
            ipc.optJSONArray("imports")?.let { a ->
                for (i in 0 until a.length()) imports.add(a.optString(i))
            }
        }
        return ModuleManifest(
            id = id,
            name = name,
            version = version,
            packageName = packageName,
            entry = entry,
            runtime = runtime,
            hidden = obj.optBoolean("hidden", false),
            capabilities = caps,
            permissions = perms,
            ipcExports = exports,
            ipcImports = imports,
            minFrameworkVersion = obj.optString("minFrameworkVersion", FrameworkVersion.CURRENT),
            unmanagedNetwork = obj.optBoolean("unmanagedNetwork", false),
        )
    }

    /**
     * 按 02 §2.3 顺序校验：
     * 2 重复 → 3 InvalidCapability → 4 PermissionMismatch → 5 MissingDependency → 6 Inconsistent → 通过。
     */
    fun validate(manifest: ModuleManifest, context: ValidationContext): ManifestValidation {
        // 字段范围
        if (!ID_REGEX.matches(manifest.id)) {
            return ManifestValidation.Invalid(InstallRejection.INVALID_MANIFEST, "id 非法")
        }
        if (manifest.name.isEmpty() || manifest.name.length > 64) {
            return ManifestValidation.Invalid(InstallRejection.INVALID_MANIFEST, "name 长度 1-64")
        }
        if (!VERSION_REGEX.matches(manifest.version)) {
            return ManifestValidation.Invalid(InstallRejection.INVALID_MANIFEST, "version 非 SemVer")
        }
        if (!PACKAGE_REGEX.matches(manifest.packageName) || !manifest.packageName.startsWith(PACKAGE_PREFIX)) {
            return ManifestValidation.Invalid(InstallRejection.INVALID_MANIFEST, "packageName 非法或前缀不符")
        }
        if (!ENTRY_REGEX.matches(manifest.entry)) {
            return ManifestValidation.Invalid(InstallRejection.INVALID_MANIFEST, "entry 非法")
        }
        if (!VERSION_REGEX.matches(manifest.minFrameworkVersion)) {
            return ManifestValidation.Invalid(InstallRejection.INVALID_MANIFEST, "minFrameworkVersion 非 SemVer")
        }
        if (compareVersion(manifest.minFrameworkVersion, context.frameworkVersion) > 0) {
            return ManifestValidation.Invalid(InstallRejection.FRAMEWORK_TOO_OLD, "minFrameworkVersion 高于当前框架版本")
        }
        // 2. 重复
        if (manifest.id in context.existingIds || manifest.packageName in context.existingPackages) {
            return ManifestValidation.Invalid(InstallRejection.DUPLICATE, "id 或 packageName 冲突")
        }
        // 3. 能力未知
        val rawCaps = manifest.capabilities
        if (rawCaps.isEmpty() && manifest.entry.isNotEmpty()) {
            // 允许空能力（无能力模块）
        }
        for (c in rawCaps) {
            if (c.isReserved) {
                return ManifestValidation.Invalid(InstallRejection.INVALID_CAPABILITY, "模块不可申请 ${c.id}")
            }
        }
        // 4. 权限未声明
        val declared = context.declaredPermissions
        if (declared != null) {
            for (p in manifest.permissions) {
                if (!PERMISSION_REGEX.matches(p)) {
                    return ManifestValidation.Invalid(InstallRejection.INVALID_MANIFEST, "权限名非法: $p")
                }
                if (p !in declared) {
                    return ManifestValidation.Invalid(InstallRejection.PERMISSION_MISMATCH, "权限未在 Manifest 声明: $p")
                }
            }
            if (manifest.unmanagedNetwork && "android.permission.INTERNET" !in declared) {
                return ManifestValidation.Invalid(InstallRejection.INCONSISTENT, "unmanagedNetwork=true 但未声明 INTERNET")
            }
        }
        // 5. 依赖不存在
        for (imp in manifest.ipcImports) {
            if (imp !in context.availableModuleIds) {
                return ManifestValidation.Invalid(InstallRejection.MISSING_DEPENDENCY, "依赖模块不存在: $imp")
            }
        }
        // 导出方法名范围
        for (m in manifest.ipcExports) {
            if (!METHOD_REGEX.matches(m)) {
                return ManifestValidation.Invalid(InstallRejection.INVALID_MANIFEST, "export 方法名非法: $m")
            }
        }
        return ManifestValidation.Valid(manifest)
    }

    /** SemVer 主/次/修订比较。 */
    fun compareVersion(a: String, b: String): Int {
        val pa = a.split(".").map { it.toIntOrNull() ?: 0 }
        val pb = b.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until 3) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }
}
