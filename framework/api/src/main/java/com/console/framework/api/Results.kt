package com.console.framework.api

/** 安装拒绝原因（02 §2.3 校验顺序）。 */
enum class InstallRejection {
    SIGNATURE_INVALID,
    DUPLICATE,
    INVALID_CAPABILITY,
    PERMISSION_MISMATCH,
    MISSING_DEPENDENCY,
    INCONSISTENT,
    INVALID_MANIFEST,
    FRAMEWORK_TOO_OLD,
    UNMANAGED_NETWORK_DENIED,
}

sealed interface InstallResult {
    data class Installed(val moduleId: String) : InstallResult
    data class Rejected(val reason: InstallRejection, val detail: String = "") : InstallResult
    data class Failed(val code: String, val message: String = "") : InstallResult
}

sealed interface StartResult {
    data object Started : StartResult
    data object AlreadyRunning : StartResult
    data object NotEnabled : StartResult
    data object PermissionRequired : StartResult
    data class Failed(val code: String) : StartResult
}

sealed interface StopResult {
    data object Stopped : StopResult
    data object AlreadyStopped : StopResult
    data class Failed(val code: String) : StopResult
}

sealed interface UninstallResult {
    data object Uninstalled : UninstallResult
    data class Failed(val code: String) : UninstallResult
}

sealed interface OpResult {
    data object Ok : OpResult
    data object NotAvailable : OpResult
    data object Denied : OpResult
    data object PermissionRequired : OpResult
    data class Failed(val code: String, val message: String = "") : OpResult
}
