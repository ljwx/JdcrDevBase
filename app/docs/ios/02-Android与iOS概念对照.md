# Android 与 iOS 概念对照

这份文档帮助 Android 开发者建立 iOS 心智模型。表格中的概念是“用途接近”，不是实现完全相同。

## 1. 工程和构建

| Android | iOS / Xcode | 关键差异 |
| --- | --- | --- |
| Gradle Project | Workspace / Project | Workspace 可以组合业务 Project 和 Pods Project |
| Gradle Module | Target | Target 直接定义 App、Framework、Test Bundle 等产品 |
| Build Variant | Scheme + Build Configuration | Scheme 还控制 Run、Test、Profile、Archive |
| `build.gradle(.kts)` | Build Settings、Build Phases、`.xcconfig` | 配置来源可以层层覆盖 |
| `settings.gradle` | Workspace 和 Project 引用 | Xcode 通常由 IDE 或依赖工具维护 |
| Maven Repository | CocoaPods Specs / Swift Package Registry | Specs 通常只是元数据，不是源码本身 |
| APK / AAB | `.app` / `.ipa` | `.app` 是 Bundle 目录，不是单一压缩文件 |
| Application ID | Bundle Identifier | 同时参与安装标识、签名和系统能力 |
| `minSdk` | Deployment Target | 低于该系统版本不能安装 |
| `compileSdk` | Base SDK | 通常跟随当前 Xcode SDK |

Xcode 的主线可以记成：

```text
Workspace
  -> Project
    -> Target
      -> Scheme 选择如何 Build / Run / Test / Archive
        -> Build Configuration 提供 Debug / Release 等配置
```

### 为什么 CocoaPods 工程必须打开 Workspace

执行 `pod install` 后通常产生：

```text
业务工程.xcodeproj
Pods/Pods.xcodeproj
业务工程.xcworkspace
```

`.xcworkspace` 同时引用业务工程和 Pods 工程。只打开 `.xcodeproj` 类似于只打开 App Module，却没有把依赖工程放进完整构建图，容易出现 `No such module`、头文件找不到或链接失败。

## 2. 编译和链接

Android 开发者容易把 iOS 构建错误都理解为“编译失败”，但 iOS 中最好分层判断：

```text
依赖解析：找到哪个版本、从哪里下载
工程集成：Target 是否正确依赖 Pods / Framework
编译：每个源文件转成目标文件
链接：把目标文件、静态库、动态 Framework 组合成产品
签名：证明 App 身份、开发者、设备和权限
安装：设备系统校验并写入 App
运行：加载动态库、初始化并进入生命周期
```

典型错误对应关系：

| 错误 | 所在层 |
| --- | --- |
| `Unable to find a specification` | 依赖解析 |
| `No such module` | 工程集成或依赖尚未构建 |
| Swift 类型错误 | 编译 |
| `Undefined symbols` | 链接 |
| `building for iOS Simulator, but linking ... iOS` | 平台切片/链接 |
| `No profiles for ... were found` | 签名 |
| 启动时 `dyld` 找不到 Framework | 嵌入或运行时加载 |

## 3. 依赖模型

### CocoaPods

```text
Podfile：版本约束和集成规则
Podfile.lock：解析后的精确版本
Podspec：一个 Pod 的源码、平台、资源和依赖描述
Specs Repo/CDN：用于查找 Podspec
Pods/Pods.xcodeproj：生成的依赖工程
```

`pod install` 类似遵循锁文件进行 Gradle Sync；`pod update` 更接近主动更新依赖版本，不应作为普通重试命令。

### Swift Package Manager

SPM 集成在 Xcode 中，概念上更接近 Gradle 原生依赖。新项目常优先使用 SPM，但旧项目和公司私有 SDK 仍可能大量使用 CocoaPods。

## 4. 源码与资源

Android 中把文件放到 `src/main` 通常就属于 Module；Xcode 的文件引用和磁盘文件并不完全等价。

一个文件是否参与构建，要检查：

```text
文件是否在 Project Navigator 中
File Inspector 的 Target Membership 是否勾选
Build Phases > Compile Sources / Copy Bundle Resources 是否包含
```

Asset Catalog（`.xcassets`）接近 Android Resources 的图片和颜色管理，但访问方式、分辨率策略和编译过程不同。

## 5. UI 与生命周期

| Android | UIKit | 说明 |
| --- | --- | --- |
| Activity | UIViewController | 用途接近，但生命周期和系统重建模型不同 |
| Fragment | Child UIViewController | 并非每个局部 View 都需要 Controller |
| View | UIView | UIKit UI 基础对象 |
| XML Layout | Storyboard / XIB | 都是可视化布局资源 |
| Compose | SwiftUI | 声明式 UI，但状态与生命周期 API 不同 |
| RecyclerView | UITableView / UICollectionView | UICollectionView 更通用 |
| Intent | URL Scheme / Universal Link / Coordinator 自定义路由 | iOS 没有完全等价的统一 Intent 系统 |

UIViewController 常见回调：

```text
viewDidLoad：View 首次加载完成，通常一次
viewWillAppear：每次即将显示
viewDidAppear：已经显示
viewWillDisappear：即将消失
viewDidDisappear：已经消失
deinit：对象真正释放
```

关键区别：ViewController 不可见不代表已销毁。Navigation Controller、闭包、Timer、Notification 或 Delegate 都可能继续持有它。

## 6. 内存管理

Android 主要依赖 GC；Swift/Objective-C 主要使用 ARC 引用计数。

```text
strong：默认强引用，引用计数增加
weak：不增加引用计数，对象释放后自动变 nil
unowned：不增加引用计数，但对象释放后访问会崩溃
```

常见循环引用：

```text
对象强持有闭包
闭包又强捕获对象 self
```

典型处理：

```swift
service.load { [weak self] result in
    self?.render(result)
}
```

但不要机械使用 `weak`。如果任务语义要求执行期间持有对象，错误的弱引用会让逻辑静默消失。先判断所有权，再决定捕获方式。

## 7. 线程与异步

Android Main Looper 对应 iOS Main Thread。UIKit 更新通常必须在主线程。

| Android | iOS |
| --- | --- |
| Coroutine | Swift Concurrency `async/await` |
| `Dispatchers.Main` | `@MainActor` / Main DispatchQueue |
| Executor / HandlerThread | DispatchQueue / OperationQueue |
| Flow | AsyncSequence / Combine Publisher |

示例：

```swift
@MainActor
func updateUI(with model: Model) {
    titleLabel.text = model.title
}
```

取消是协作式的。Task 被 cancel 后，业务代码仍要检查取消状态或调用会响应取消的异步 API。

## 8. 权限和系统能力

Android 权限通常由 Manifest + Runtime Permission 构成。iOS 常见组合是：

```text
Info.plist Usage Description
运行时授权 API
Signing & Capabilities 中的 Entitlement（部分能力）
Provisioning Profile 授权
```

例如相机权限缺少 `NSCameraUsageDescription` 时，App 可能直接崩溃，而不是普通返回权限拒绝。

## 9. 签名

Android Debug Keystore 通常自动生成。iOS 真机安装需要：

```text
Bundle ID / App ID
Apple Development Certificate + 本机私钥
Provisioning Profile
设备 UDID
Entitlements
```

所以“模拟器能跑、真机不能跑”通常不是业务代码问题，而是平台产物或签名授权问题。详见《真机运行与代码签名》。

## 10. 调试工具映射

| Android | iOS |
| --- | --- |
| Logcat | Xcode Console / Console.app / `log stream` |
| ADB | `simctl` / `devicectl` |
| Layout Inspector | Debug View Hierarchy |
| Memory Profiler | Memory Graph / Allocations |
| CPU Profiler | Instruments Time Profiler |
| StrictMode 线索 | Main Thread Checker / Thread Performance Checker |
| LeakCanary | Memory Graph / Leaks / 自定义泄漏检测 |

最有效的迁移方式不是寻找每个 Android API 的一一对应物，而是先判断它解决的是构建、生命周期、状态、线程、资源、权限还是调试问题，再使用 iOS 对应机制。
