# JdcrDevBase

为 Android、iOS 和 JVM 提供协程、偏好存储、日志契约、环境配置和点击节流。Android 另有启动、设备、网络、Activity、剪贴板和键盘工具。

[文档导航](docs/文档导航.md) · [使用指南](docs/使用指南.md) · [架构设计与演进](docs/架构设计与演进.md) · [离线开发百科](docs/开发百科.html) · [SDK 库设计规范](docs/公共规范/SDK库设计规范.md)

下载后用浏览器打开 `docs/开发百科.html`，可离线搜索正文和代码、放大流程图。

Android 默认登记应用上下文并记录启动日志。前后台观察、Activity 跟踪和崩溃记录由宿主按需调用 `JdcrAppUtils.initialize`。恢复服务环境时，首个请求应先 `awaitReady()` 并检查 `failure`。[接入示例](docs/使用指南.md#环境恢复与主动切换)

## 本地集成版

[使用指南](docs/使用指南.md) 给出 `2026.12.20.1` 的最小依赖。应用只需要已发布的项目 Maven 目录。 从源码运行本仓库示例时，默认查找同级 `JdcrDependencies/sdk-repo`，也可用 `-PjdcrRepo=/绝对路径/sdk-repo` 指定。
