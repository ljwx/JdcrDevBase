# iOS / Xcode 开发文档

这组文档面向从 Android 转到 iOS 的开发者。阅读重点是理解 Xcode 的构建、运行和调试模型，而不是只记操作按钮。

## 推荐阅读顺序

1. [Android 与 iOS 概念对照](02-Android与iOS概念对照.md)
2. [Xcode 基础入门手册](01-Xcode基础入门手册.md)
3. [项目目录结构与找代码指南](05-项目目录结构与找代码指南.md)
4. [真机运行与代码签名](03-真机运行与代码签名.md)
5. [日志、断点与调试](04-日志断点与调试.md)

## 各文档解决什么问题

| 文档 | 主要内容 |
| --- | --- |
| Android 与 iOS 概念对照 | Project、Target、Scheme、生命周期、线程、依赖与产物的原理映射 |
| Xcode 基础入门手册 | 工程启动、CocoaPods、常用操作、Build Settings、Simulator、错误排查 |
| 项目目录结构与找代码指南 | 当前仓库目录、SDK 与 Example 边界、页面/网络/Bridge/资源查找方法 |
| 真机运行与代码签名 | 为什么模拟器能跑但真机不能、架构、证书、Profile、Capability |
| 日志、断点与调试 | Logger、日志过滤、LLDB、崩溃、内存、卡顿与 Instruments |

## 当前 toolssdk-ios 工程的最短启动方式

```bash
cd /Users/tianzhaoming/developer/apple/project/toolssdk-ios/Example
pod install
open toolssdk.xcworkspace
```

在 Xcode 顶部选择 `toolssdk_Example` Scheme 和可用 iPhone Simulator，然后按 `Command + R`。

有 CocoaPods 的工程必须打开 `.xcworkspace`，不要打开 `.xcodeproj`。

## 当前真机状态

当前工程源码和二进制依赖具备真机 arm64 能力，但这台 Mac 目前没有有效的 iOS Development 签名身份，也没有连接或配对的 iPhone。因此当前可以直接跑 Simulator，配置 Apple Developer 账号、证书和设备后即可继续验证真机。
