package com.console.framework.api

/** 模块运行时形态（02 §1 / 01 §6）。 */
enum class ModuleRuntimeType(val wire: String) {
    EXTERNAL_APK("external_apk"),
    SHADOW("shadow"),
    ISOLATED("isolated"),
    BUILTIN("builtin");

    companion object {
        fun fromWire(value: String): ModuleRuntimeType? =
            entries.firstOrNull { it.wire == value }
    }
}

/**
 * 模块清单（02 §2.2 精确字段）。
 * 字段范围校验在 core 的 ModuleManifestValidator 中实现。
 */
data class ModuleManifest(
    val id: String,
    val name: String,
    val version: String,
    val packageName: String,
    val entry: String,
    val runtime: ModuleRuntimeType,
    val hidden: Boolean = false,
    val capabilities: List<Capability> = emptyList(),
    val permissions: List<String> = emptyList(),
    val ipcExports: List<String> = emptyList(),
    val ipcImports: List<String> = emptyList(),
    val minFrameworkVersion: String = FrameworkVersion.CURRENT,
    val unmanagedNetwork: Boolean = false,
)

object FrameworkVersion {
    const val CURRENT = "1.0.0"
}

/** 模块包（.fmod 解包后的内存表示）。 */
data class ModuleBundle(
    val manifest: ModuleManifest,
    val apkPath: String? = null,
    val pluginPath: String? = null,
    val assetsDir: String? = null,
    val signature: ByteArray? = null,
)

/** 模块列表过滤（01 §3.1）。 */
data class ModuleFilter(
    val includeHidden: Boolean = false,
    val state: ModuleState? = null,
    val runtime: ModuleRuntimeType? = null,
    val query: String? = null,
) {
    companion object {
        val DEFAULT = ModuleFilter()
    }
}
