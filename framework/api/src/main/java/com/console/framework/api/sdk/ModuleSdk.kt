package com.console.framework.api.sdk

import android.os.Bundle
import com.console.framework.api.Capability
import java.io.File

/** 模块生命周期入口（02 §3）。 */
interface ModuleEntry {
    fun onCreate(context: ModuleContext)
    fun onStart()
    fun onStop()
    fun onDestroy()
}

/** 模块 IPC 导出实现（02 §6：exports 声明的方法由此接口分发）。 */
interface ModuleIpc {
    suspend fun onIpc(method: String, payload: ByteArray): ByteArray
}

/** 模块上下文（02 §3）。 */
interface ModuleContext {
    val moduleId: String
    val version: String
    val capabilities: Set<Capability>

    /** 调用框架 HostApi 能力；参数为 Bundle，返回序列化结果。 */
    suspend fun <T> host(capability: Capability, action: String, args: Bundle): T

    /** 调用其它模块导出方法。 */
    suspend fun callModule(targetId: String, method: String, payload: ByteArray): ByteArray

    /** 请求临时敏感能力（用户确认），返回是否授予。 */
    suspend fun requestCapability(capability: Capability): Boolean

    /** 获取模块私有沙箱目录。 */
    fun sandboxDir(): File
}
