package com.console.framework.api

/** 框架内部异常映射（01 §15.5：禁止异常穿透 Binder，统一映射为密封结果）。 */
sealed class ConsoleException(message: String) : Exception(message) {
    class Denied(message: String = "denied") : ConsoleException(message)
    class Timeout(message: String = "timeout") : ConsoleException(message)
    class InternalError(message: String = "internal error") : ConsoleException(message)
    class InvalidArgument(message: String) : ConsoleException(message)
}
