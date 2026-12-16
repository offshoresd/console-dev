# 全能控制台 Console（console-dev）

按 `/root/workspace/console-dev/docs`（00–10）实现的免 root 模块化 Android 控制台。

## 模块结构（01 §2）
- :app — 控制台壳（Compose 主界面）
- :framework:api — 公开契约（能力枚举 27 项、状态机、接口、AIDL）
- :framework:core — 注册表/策略/审计/能力代理/IPC/崩溃看护/DeviceInfoProvider
- :framework:runtime + runtime-apk / runtime-shadow / runtime-isolated — 模块运行时
- :framework:privileged — normal / shizuku / dhizuku 特权后端
- :framework:admin — 管理 UI（首页/详情/设置/管理员页）
- :module-sdk — 模块 SDK（compileOnly，别名到 api.sdk）
- :module:deviceinfo / notifyshortcut / floatingwindow / timeterminal — 四个模块

## 构建（GitHub Actions）
push 到 main 自动运行 Actions → 构建 `:app:assembleDebug` → Artifacts 里下载 APK。

本地构建（需 JDK 17 + Android SDK 35）：
```
gradle :app:assembleDebug
```

## 文档位置
`/root/workspace/console-dev/docs/`（开发期间副本）；原始文档位于
`/sdcard/Download/DSH-Go/控制台开发文档/`。
