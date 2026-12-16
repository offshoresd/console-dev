package com.console.framework.api;

import com.console.framework.api.IResultCallback;

/**
 * 外部模块 APK 与控制台框架之间的 Binder 契约（01 §3.1 / 02 §6）。
 * 身份校验由服务端用 Binder.getCallingUid() 映射，不信任任何参数里的模块 id。
 */
interface IConsoleService {
    int getApiVersion();

    void invokeCapability(String moduleToken, String capability, String action, in byte[] args, IResultCallback callback);

    byte[] callModule(String fromToken, String targetId, String method, in byte[] payload);

    void registerListener(IResultCallback callback);

    void unregisterListener(IResultCallback callback);
}
