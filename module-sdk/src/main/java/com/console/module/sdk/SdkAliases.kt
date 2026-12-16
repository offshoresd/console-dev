package com.console.module.sdk

/**
 * SDK 契约别名：真正定义在 :framework:api（保持 core 只依赖 api 的依赖方向约束），
 * 模块通过 compileOnly 的 :module-sdk 引用同一组类型。
 */
typealias ModuleEntry = com.console.framework.api.sdk.ModuleEntry
typealias ModuleContext = com.console.framework.api.sdk.ModuleContext
