package com.console.framework.api

import android.content.Context

/**
 * 框架宿主环境（单 APK 形态下模块获取 Application Context 的入口）。
 * 由 :app 的 Application 在启动时注入；模块不得保存 Activity/View 引用。
 */
object ConsoleEnv {
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun requireContext(): Context =
        appContext ?: throw IllegalStateException("framework not initialized")
}
