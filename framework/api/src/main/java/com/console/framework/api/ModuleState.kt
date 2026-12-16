package com.console.framework.api

/**
 * 模块状态机（01 §3.2）。
 *
 * UNKNOWN→INSTALLED→VERIFIED→ENABLED→RUNNING→STOPPED→DISABLED→UNINSTALLING→REMOVED
 */
enum class ModuleState {
    UNKNOWN,
    INSTALLED,
    VERIFIED,
    ENABLED,
    RUNNING,
    STOPPED,
    DISABLED,
    UNINSTALLING,
    REMOVED;

    /** 状态迁移表（严格按 01 §3.2 的箭头）。 */
    fun canTransitionTo(next: ModuleState): Boolean = when (this) {
        UNKNOWN -> next == INSTALLED
        INSTALLED -> next == VERIFIED
        VERIFIED -> next == ENABLED || next == UNINSTALLING
        ENABLED -> next == RUNNING || next == DISABLED || next == UNINSTALLING
        RUNNING -> next == STOPPED || next == DISABLED
        STOPPED -> next == RUNNING || next == ENABLED || next == DISABLED || next == UNINSTALLING
        DISABLED -> next == ENABLED || next == UNINSTALLING
        UNINSTALLING -> next == REMOVED
        REMOVED -> false
    }

    /** 仅 ENABLED 可 start（01 §3.2 状态约束）。 */
    val canStart: Boolean get() = this == ENABLED
    val isTerminal: Boolean get() = this == REMOVED
}
