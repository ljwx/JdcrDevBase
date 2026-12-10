# Xcode 基础入门手册：Android 开发者转 iOS

这份手册面向已经熟悉 Android Studio、Gradle、ADB 和 Logcat，但刚开始使用 Xcode 的开发者。重点不只是“点哪里”，还会解释 Xcode 为什么这样工作，以及遇到问题时应该判断哪一层。

示例命令会结合当前工程：

```text
/Users/tianzhaoming/developer/apple/project/toolssdk-ios
```

---

## 1. 先建立 Android 与 iOS 的概念映射

下面的映射不是完全等价，但能帮助快速建立心智模型。

| Android | iOS / Xcode | 说明 |
| --- | --- | --- |
| Android Studio | Xcode | IDE、构建、调试、签名和设备管理入口 |
| Gradle Project | Xcode Workspace / Project | Workspace 可以组合多个 Project |
| Gradle Module | Target | Target 决定构建什么产品以及使用哪些源码、资源和配置 |
| Build Variant | Scheme + Build Configuration | Scheme 决定构建哪些 Target、用什么配置以及执行什么动作 |
| `build.gradle` | Project Build Settings、`.xcconfig`、依赖配置 | Xcode 配置大量存放在 `project.pbxproj` |
| Maven Repository | CocoaPods Specs Repo / Swift Package Registry | 用于查找依赖版本和下载地址 |
| Gradle Dependency | CocoaPods / Swift Package | 当前工程主要使用 CocoaPods |
| APK / AAB | `.app` / `.ipa` | `.app` 是应用目录；`.ipa` 本质上是可分发的归档包 |
| Application ID | Bundle Identifier | 例如 `cn.codemao.toolssdk` |
| `minSdk` | Deployment Target | 应用支持的最低系统版本 |
| `compileSdk` | Base SDK | 编译时使用的 SDK，通常跟随当前 Xcode |
| Keystore | Certificate + Private Key | iOS 签名身份由证书和本机私钥组成 |
| 应用签名配置 | Certificate + Provisioning Profile + Entitlements | 真机安装前必须由系统校验 |
| Emulator | Simulator | iOS Simulator 不是完整硬件虚拟机，更接近为 Mac 平台重新编译应用 |
| ADB | `xcrun simctl` / `xcrun devicectl` | 分别管理模拟器和较新的真机工作流 |
| Logcat | Xcode Console / Console.app / Unified Logging | 推荐使用 `Logger` 输出结构化日志 |
| Activity / Fragment | UIViewController / SwiftUI View | 生命周期模型不同，不能机械一一对应 |
| XML Layout / Compose | Storyboard/XIB / SwiftUI / 代码布局 | 当前工程同时包含 XIB 和代码布局 |
| R8 / ProGuard | 编译优化、Strip、链接器 | iOS 没有完全等价的常规配置文件 |
| ANR | Main Thread 卡顿、Watchdog 终止 | iOS 主线程长期阻塞时可能被系统终止 |

最重要的区别是：Android 的很多配置围绕 Gradle Module 和 Variant；Xcode 的核心组合是 `Workspace -> Project -> Target -> Scheme -> Build Configuration`。

---

## 2. Xcode 的五个核心概念

### 2.1 Workspace

扩展名是 `.xcworkspace`。

Workspace 是多个 Xcode Project 的容器。使用 CocoaPods 后，Workspace 通常包含：

```text
业务工程：toolssdk.xcodeproj
依赖工程：Pods/Pods.xcodeproj
```

因此有 CocoaPods 时必须打开 `.xcworkspace`：

```bash
open Example/toolssdk.xcworkspace
```

如果错误地打开 `.xcodeproj`，Xcode 只能看到业务工程，看不到 Pods 工程。典型后果：

```text
No such module 'XXX'
'XXX/XXX.h' file not found
Undefined symbols
```

可以把 Workspace 理解成 Android Studio 中“同时包含 App Module 和所有依赖工程的完整工作区”。

### 2.2 Project

扩展名是 `.xcodeproj`，核心配置文件是：

```text
project.pbxproj
```

Project 保存文件引用、Target、Build Phase、Build Settings 等信息。它不是源码目录本身，而是 Xcode 如何组织和构建源码的描述。

注意：把文件复制进工程目录，不代表文件已经加入 Target；要检查右侧 File Inspector 中的 Target Membership。

### 2.3 Target

Target 表示一个可构建产品，例如：

```text
iOS App
Framework
Unit Test Bundle
UI Test Bundle
App Extension
Resource Bundle
```

同一个 Project 可以包含多个 Target。每个 Target 都有自己的：

- 源码和资源集合。
- Bundle Identifier。
- Build Settings。
- Build Phases。
- Signing & Capabilities。
- Deployment Target。

它最接近 Gradle Module，但 Xcode 的一个源码文件可以同时属于多个 Target。

### 2.4 Scheme

Scheme 描述“这次要怎么工作”，包含：

```text
Build：构建哪些 Target
Run：运行哪个产品，使用 Debug 还是 Release
Test：执行哪些测试
Profile：使用哪个配置启动 Instruments
Analyze：执行静态分析
Archive：如何生成归档
```

Xcode 顶部工具栏左侧显示的通常就是：

```text
Scheme > Destination
toolssdk_Example > iPhone 16 Pro
```

Android 的 Build Variant 主要选配置；Xcode 的 Scheme 同时控制构建关系和 Run/Test/Profile/Archive 行为，所以范围更大。

### 2.5 Build Configuration

常见配置是：

```text
Debug：便于调试，优化较少，通常包含更多日志
Release：用于发布，优化较多，调试信息和行为可能不同
```

团队还可以增加 `Test`、`Staging`、`PreRelease` 等配置，并通过 `.xcconfig` 管理环境差异。

不要把 Debug/Release 直接等同于测试/生产环境。环境地址最好由明确配置控制，Scheme 只是选择配置的入口。

---

## 3. Build、Run、Test、Archive 到底做了什么

### Build

Build 的核心阶段通常包括：

```text
解析依赖
编译 Swift / Objective-C / C / C++
处理资源、Storyboard、XIB、Asset Catalog
链接静态库和动态 Framework
复制资源与动态库
生成并签名产品
```

常见快捷键：

```text
Command + B：Build
Command + Shift + K：Clean Build Folder
```

### Run

`Command + R` 不只是启动，它一般会：

```text
Build -> 安装到 Destination -> 启动 App -> 附加调试器
```

如果只想重新附加到已经运行的进程，可以使用：

```text
Debug > Attach to Process by PID or Name
```

### Test

`Command + U` 构建并执行 Scheme 中启用的单元测试和 UI 测试。

### Archive

Archive 面向真机平台生成可分发归档。它不是“更正式的 Build”，而是后续导出 `.ipa`、上传 TestFlight 或 App Store 的入口。

```text
Product > Archive
```

Simulator Destination 下通常不能执行正式 Archive，需要选择真机或 `Any iOS Device (arm64)`。

---

## 4. 当前 toolssdk-ios 工程怎么跑起来

### 4.1 安装依赖

```bash
cd /Users/tianzhaoming/developer/apple/project/toolssdk-ios/Example
pod install
```

成功标志类似：

```text
Pod installation complete!
```

当前工程的 Podfile 使用：

```ruby
source 'https://cdn.cocoapods.org/'
source 'git@gitlab.codemao.cn:mobile-app/ios/ios-codemao-sdk/ios-common-spec-repo.git'
```

公共依赖通过 CocoaPods CDN 查询，公司私有 Specs 和部分源码依赖通过 GitLab SSH 获取。因此本机需要：

- 能访问 GitHub/CocoaPods CDN。
- 能访问公司 GitLab。
- SSH Key 已加入 GitLab 账号。

### 4.2 打开正确文件

```bash
open /Users/tianzhaoming/developer/apple/project/toolssdk-ios/Example/toolssdk.xcworkspace
```

不要打开：

```text
toolssdk.xcodeproj
```

### 4.3 选择运行项

在 Xcode 顶部选择：

```text
Scheme：toolssdk_Example
Destination：一个可用的 iPhone Simulator
```

然后按：

```text
Command + R
```

### 4.4 当前工程的特殊架构设置

Podfile 中存在：

```ruby
config.build_settings["EXCLUDED_ARCHS[sdk=iphonesimulator*]"] = "arm64"
```

这表示只对 Simulator SDK 排除 `arm64`，不是对真机排除 `arm64`。在 Apple Silicon Mac 上，工程因此会生成 x86_64 模拟器应用，并由系统兼容层运行。

为什么这样做？当前工程包含一些较老的“胖 Framework”，同时把真机 arm64 和模拟器 x86_64 放在一个二进制里，却不一定正确提供 Apple Silicon Simulator 所需的 `arm64-simulator` 平台切片。CPU 名称同为 arm64，不代表平台相同：

```text
arm64 + iphoneos        = 真机代码
arm64 + iphonesimulator = Apple Silicon 模拟器代码
```

链接器不仅检查 CPU 架构，也检查目标平台。现代做法是让第三方 SDK 提供 XCFramework，分别存放：

```text
ios-arm64
ios-arm64_x86_64-simulator
```

当前项目通过排除 Simulator arm64，选择旧 SDK 普遍具备的 x86_64 Simulator 切片。长期方案是升级这些第三方 SDK 为正确的 XCFramework，然后移除该排除配置。

### 4.5 命令行构建

查看 Scheme：

```bash
cd /Users/tianzhaoming/developer/apple/project/toolssdk-ios/Example
xcodebuild -workspace toolssdk.xcworkspace -list
```

构建当前示例工程：

```bash
xcodebuild \
  -workspace toolssdk.xcworkspace \
  -scheme toolssdk_Example \
  -configuration Debug \
  -sdk iphonesimulator \
  -destination 'generic/platform=iOS Simulator' \
  CODE_SIGNING_ALLOWED=NO \
  ARCHS=x86_64 \
  ONLY_ACTIVE_ARCH=YES \
  build
```

Xcode 图形界面会根据 Scheme 和 Destination 自动补全多数参数，平时不需要手写完整命令。命令行主要用于 CI 和复现构建问题。

---

## 5. Simulator 与真机的原理

### 5.1 Simulator 不是普通意义上的手机虚拟机

Android Emulator 通常模拟 Android 设备环境。iOS Simulator 更接近：

```text
把 App 针对 iphonesimulator 平台编译
在 macOS 上运行 Simulator runtime
用模拟的 UIKit、系统服务和设备外观提供运行环境
```

因此同一份源码会生成不同平台的二进制：

```text
Debug-iphonesimulator/*.app
Debug-iphoneos/*.app
```

二者不能互换。模拟器 `.app` 不能安装到 iPhone，真机 `.app` 也不能直接当模拟器应用运行。

### 5.2 Simulator 的优势

- 不需要开发证书和 Provisioning Profile。
- 启动、安装和重置速度快。
- 可以快速切换机型、系统版本、语言和位置。
- 适合 UI、普通业务逻辑、网络和大部分基础调试。

### 5.3 Simulator 不能代替真机

以下能力必须或应该在真机验证：

- 相机、麦克风、蓝牙、NFC、传感器。
- 蜂窝网络、一键登录、运营商认证。
- 推送通知、Keychain 和部分系统授权流程。
- Metal/GPU、音视频性能、内存压力、功耗和发热。
- 后台任务、前后台切换、锁屏和系统回收。
- 只包含真机切片的第三方 SDK。
- 最终签名、Entitlements 和系统权限行为。

### 5.4 为什么当前机器现在只能直接跑模拟器

检查结果是：

```text
有效代码签名身份：0
已连接并配对的 Apple 设备：0
```

项目配置了 Automatic Signing 和 Team ID，但“工程里写了 Team”不等于本机已经拥有该团队的证书私钥。

当前依赖中的旧 Framework 包含真机 arm64 切片，所以项目代码并没有禁止真机。现在缺的是运行环境和签名身份，而不是源码能力。

---

## 6. 怎么跑到真机

真机安装需要同时满足四类条件：

```text
设备：iPhone 已连接、解锁、信任并启用 Developer Mode
账号：Xcode 已登录有权限的 Apple ID
签名：本机有有效 Apple Development 证书及对应私钥
描述文件：Provisioning Profile 包含 App ID、证书、设备和权限
```

### 6.1 连接并信任设备

1. 用数据线连接 iPhone，必要时也可在首次配对后启用网络连接。
2. iPhone 解锁并选择“信任此电脑”。
3. 在 Xcode 打开 `Window > Devices and Simulators`。
4. 等待设备完成配对和符号准备。
5. iPhone 根据提示开启 `设置 > 隐私与安全性 > 开发者模式`，重启并确认。

### 6.2 登录 Apple ID

打开：

```text
Xcode > Settings > Accounts
```

添加拥有目标开发团队权限的 Apple ID。公司项目通常需要管理员把账号加入 Apple Developer Team。

### 6.3 配置 Signing & Capabilities

选择：

```text
Project Navigator > toolssdk Project > toolssdk_Example Target > Signing & Capabilities
```

推荐开发阶段先使用：

```text
Automatically manage signing：开启
Team：选择正确公司团队
Bundle Identifier：必须在团队内可用且唯一
```

如果 `cn.codemao.toolssdk` 已被其他 App ID 占用或当前账号无权使用，可以在本地调试时临时改为团队允许的唯一 ID，例如：

```text
cn.codemao.toolssdk.dev.<name>
```

修改 Bundle Identifier 可能影响 URL Scheme、Keychain Group、推送、Associated Domains 等能力，正式环境不要随意改。

### 6.4 选择真机运行

在 Xcode 顶部 Destination 中选择已连接的 iPhone，然后按 `Command + R`。

Xcode 会为真机执行：

```text
使用 iphoneos SDK 编译 arm64
选择或生成 Provisioning Profile
用 Apple Development 身份签名
安装到设备
启动并附加 LLDB
```

### 6.5 签名四要素的原理

可以把签名理解成 iOS 安装时的一组联合证明：

| 元素 | 作用 |
| --- | --- |
| Bundle ID / App ID | 证明“这是哪个应用” |
| Certificate + Private Key | 证明“是谁构建并签名” |
| Device UDID | 证明“开发包允许装到哪些设备” |
| Entitlements | 证明“允许使用哪些系统能力” |

Provisioning Profile 把 App ID、证书、设备和 Entitlements 关联起来。任何一项不匹配，都可能出现签名错误。

Android Debug Keystore 往往由工具自动创建，限制较少；iOS 开发签名直接参与设备安装授权，所以初次配置更显式。

### 6.6 免费账号与公司开发者账号

个人 Apple ID 可以进行有限的本机测试，但证书有效期、设备能力和某些 Capability 会受限制。公司项目应使用公司 Apple Developer Team，尤其涉及：

- Push Notifications。
- Associated Domains。
- App Groups。
- Sign in with Apple。
- TestFlight 和 App Store 发布。

### 6.7 当前工程跑真机时的检查顺序

```text
1. Window > Devices and Simulators 能看到 iPhone
2. Xcode > Settings > Accounts 已登录公司账号
3. Signing & Capabilities 没有红色错误
4. Team 是 R5A35URG47 对应的团队
5. Bundle Identifier 在该团队下可用
6. Destination 选择真实 iPhone，而不是 Simulator
7. Build 日志显示 SDK 是 iphoneos，而不是 iphonesimulator
```

终端检查签名身份：

```bash
security find-identity -v -p codesigning
```

查看连接设备：

```bash
xcrun devicectl list devices
```

---

## 7. Xcode 界面怎么读

### 7.1 左侧 Navigator

可用 `Command + 0` 显示或隐藏整个 Navigator。

| Navigator | 快捷键 | 用途 |
| --- | --- | --- |
| Project | `Command + 1` | 浏览文件、Project、Target 和配置 |
| Source Control | `Command + 2` | 查看仓库和分支 |
| Find | `Command + 3` | 全局文本搜索 |
| Issue | `Command + 5` | 查看编译错误和警告 |
| Test | `Command + 6` | 查看和运行测试 |
| Debug | `Command + 7` | 查看线程、调用栈、CPU 和内存 |
| Breakpoint | `Command + 8` | 管理所有断点 |
| Report | `Command + 9` | 查看历史 Build、Run、Test 日志 |

遇到 Build Failed，先看 Issue Navigator；需要完整编译命令和上下文时，再看 Report Navigator。

### 7.2 中间 Editor

- 单击文件：临时预览。
- 双击文件：稳定打开。
- `Command + Shift + O`：Open Quickly，按文件名、类型或符号跳转。
- `Control + Command + Left/Right`：前后跳转历史位置。
- 按住 Command 点击符号：查看定义或相关操作。
- `Option + Command + Left/Right`：折叠或展开代码块。

### 7.3 右侧 Inspector

可用 `Option + Command + 0` 显示或隐藏。

常用内容：

- File Inspector：文件路径、Target Membership、Localization。
- Quick Help：当前符号的文档。
- Storyboard/XIB 属性和约束。

### 7.4 底部 Debug Area

```text
Command + Shift + Y：显示/隐藏 Debug Area
```

左边通常是变量区，右边是 Console。程序暂停在断点时，可以查看局部变量、线程和调用栈。

---

## 8. 日志：怎么看、怎么筛选

### 8.1 Xcode Console

运行 App 后按：

```text
Command + Shift + Y
```

Console 会混合显示：

```text
应用自己的 print / Logger
系统日志
第三方 SDK 日志
LLDB 命令和输出
崩溃或运行时警告
```

在 Console 底部过滤框输入关键词，例如：

```text
network
websocket
error
请求 ID
接口路径
```

日志太多时，不要只搜 `error`。更有效的是给自己的日志统一设计：

```text
固定 subsystem
按模块设置 category
携带 requestId / sessionId / taskId
错误包含阶段、原因和关键上下文
```

### 8.2 推荐使用 Logger

Swift 推荐使用 Unified Logging，而不是到处 `print`：

```swift
import OSLog

enum AppLog {
    private static let subsystem = Bundle.main.bundleIdentifier ?? "cn.codemao.toolssdk"

    static let network = Logger(subsystem: subsystem, category: "network")
    static let websocket = Logger(subsystem: subsystem, category: "websocket")
    static let database = Logger(subsystem: subsystem, category: "database")
}

AppLog.network.info("request started: \(url.absoluteString, privacy: .public)")
AppLog.network.error("request failed: \(error.localizedDescription, privacy: .public)")
```

常见级别：

| 级别 | 用途 |
| --- | --- |
| `debug` | 高频调试细节，发布环境可能不持久保存 |
| `info` | 正常流程中的重要信息 |
| `notice` | 值得关注但不是错误的状态变化 |
| `warning` | 可恢复异常或风险提示 |
| `error` | 当前操作失败 |
| `fault` | 严重错误、关键不变量被破坏 |

不要输出 Token、密码、手机号、Cookie、完整用户数据等敏感内容。`privacy: .public` 只用于确定可公开的字段。

### 8.3 终端实时看模拟器日志

只看当前 App 进程：

```bash
xcrun simctl spawn booted log stream \
  --level debug \
  --style compact \
  --predicate 'process == "toolssdk_Example"'
```

按 subsystem 和 category 筛选：

```bash
xcrun simctl spawn booted log stream \
  --level debug \
  --style compact \
  --predicate 'subsystem == "cn.codemao.toolssdk" AND category == "network"'
```

再通过 `rg` 过滤关键词：

```bash
xcrun simctl spawn booted log stream \
  --level debug \
  --style compact \
  --predicate 'process == "toolssdk_Example"' \
  | rg --line-buffered -i 'error|failed|timeout|websocket'
```

查看最近五分钟历史日志：

```bash
xcrun simctl spawn booted log show \
  --last 5m \
  --style compact \
  --predicate 'process == "toolssdk_Example"'
```

### 8.4 Console.app

macOS 自带 Console.app，适合：

- 查看未连接 LLDB 时的持续日志。
- 查看真机日志。
- 按 Process、Subsystem、Category 和时间过滤。
- 导出现场日志。

打开 Console.app 后，在左侧选择对应 Simulator 或 iPhone，再用搜索栏限制 App 进程。

### 8.5 Build 日志与运行日志不要混淆

```text
Build 日志：编译器、链接器、脚本、签名过程
Runtime 日志：App 启动后的业务和系统行为
```

Build 失败应优先看 Report Navigator 中最早出现的有效 `error:`，不要只看最后的 `BUILD FAILED`。

---

## 9. 断点与 LLDB

### 9.1 行断点

点击代码编辑器左侧行号区域添加断点。再次点击禁用，拖出编辑器删除。

程序停住后常用操作：

```text
F6：Step Over，执行当前行但不进入函数
F7：Step Into，进入函数
F8：Step Out，执行到当前函数返回
Control + Command + Y：继续运行
```

不同键盘可能需要同时按 `Fn`。

### 9.2 条件断点

右键断点选择 Edit Breakpoint，可设置：

```text
Condition：只有表达式为 true 时暂停
Ignore：忽略前 N 次命中
Action：打印日志、执行 LLDB 命令、播放声音
Automatically continue：执行 Action 后自动继续
```

例如只关注指定任务：

```swift
taskId == "12345"
```

Action + Automatically continue 可以实现不修改源码的 Logpoint。

### 9.3 Exception Breakpoint

在 Breakpoint Navigator 左下角 `+` 添加 Exception Breakpoint。它能让程序在 Objective-C/Swift 异常刚抛出的位置暂停，而不是只看到最后的崩溃入口。

注意：Swift 的普通 `Error` 是正常错误模型，不等于 Objective-C Exception。

### 9.4 Symbolic Breakpoint

当不知道具体源码位置时，可以对函数或符号断点，例如：

```text
UIViewAlertForUnsatisfiableConstraints
```

它适合定位 Auto Layout 冲突发生的位置。

### 9.5 常用 LLDB 命令

在 Xcode Console 的 `(lldb)` 提示符输入：

| 命令 | 用途 |
| --- | --- |
| `po object` | 调用对象描述并输出 |
| `p expression` | 计算基础表达式 |
| `v` | 查看当前作用域变量 |
| `frame variable` | 查看当前栈帧变量 |
| `bt` | 当前线程调用栈 |
| `thread backtrace all` | 所有线程调用栈 |
| `expr value = 1` | 临时修改变量或执行表达式 |
| `continue` / `c` | 继续运行 |
| `next` / `n` | Step Over |
| `step` / `s` | Step Into |
| `finish` | Step Out |

`po` 会执行代码，理论上可能产生副作用。只想安全查看变量时优先使用变量面板、`v` 或 `frame variable`。

---

## 10. 常用调试工具

### 10.1 View Debugger

运行 App 后点击 Debug Bar 中的“Debug View Hierarchy”按钮，可查看三维视图层级、Frame、约束和遮挡关系。

适合定位：

- View 不显示。
- View 被其他层覆盖。
- Frame 或 Safe Area 错误。
- Auto Layout 约束不符合预期。

### 10.2 Memory Graph

点击 Debug Bar 中的 Memory Graph 按钮，查看对象引用关系和潜在循环引用。

Swift 常见泄漏来源：

```swift
someAsyncOperation { [weak self] result in
    self?.handle(result)
}
```

不要机械地给所有闭包加 `weak self`。先判断闭包生命周期和所有权：需要任务期间强持有时，盲目 weak 可能导致逻辑提前失效。

### 10.3 Main Thread Checker

检测在非主线程调用 UIKit。UIKit UI 更新通常需要在主线程：

```swift
DispatchQueue.main.async {
    self.label.text = "done"
}
```

Swift Concurrency 中可以用 `@MainActor` 表达 UI 隔离要求。

### 10.4 Sanitizers

在 `Product > Scheme > Edit Scheme > Run > Diagnostics` 中启用：

| 工具 | 用途 |
| --- | --- |
| Address Sanitizer | 越界、Use-after-free 等内存错误 |
| Thread Sanitizer | 数据竞争 |
| Undefined Behavior Sanitizer | C/C++ 未定义行为 |

Sanitizer 会显著降低运行速度，不要默认全部同时开启。复现对应问题时选择一个使用。

### 10.5 Instruments

```text
Product > Profile
```

常用模板：

| Instrument | 用途 |
| --- | --- |
| Time Profiler | CPU 热点、主线程耗时 |
| Allocations | 内存分配和对象生命周期 |
| Leaks | 泄漏线索 |
| Network | 网络行为 |
| Core Animation | 卡顿和渲染问题 |
| Energy Log | 功耗问题 |

Android Studio Profiler 与 Instruments 目标相似，但 Instruments 更强调为具体问题选择专用采样器。

---

## 11. CocoaPods 的原理与常用操作

### 11.1 Podfile、Podfile.lock 和 Pods

```text
Podfile：声明依赖约束和集成规则
Podfile.lock：记录这次解析出的确切版本
Pods/：下载的源码、二进制和生成的 Pods 工程
Manifest.lock：Pods 当前安装状态
```

它们大致对应：

```text
build.gradle(.kts)
Gradle lockfile
Gradle cache + 生成的依赖工程
```

是否提交 `Podfile.lock` 和 `Pods/` 取决于仓库规范。当前仓库的 `.gitignore` 忽略它们。

### 11.2 `pod install` 与 `pod update`

```bash
pod install
```

优先遵循现有 `Podfile.lock`，用于日常安装和 Podfile 修改后的集成。

```bash
pod update SomePod
```

会在约束范围内重新解析并升级指定依赖。不要把 `pod update` 当作普通修复命令，它可能引入大量版本变化。

Specs 过旧时才考虑：

```bash
pod install --repo-update
```

### 11.3 Specs Repo 与源码 Repo

Specs Repo 存储的是 Pod 元数据：版本、源码地址、依赖关系等；源码 Repo 才是实际代码。

当前工程中：

```text
CocoaPods CDN：查询公共 Podspec
公司 Specs GitLab：查询私有 Podspec
NemoLib/cmtDsBridge GitLab：直接下载指定 commit 的源码
```

所以“Specs 源可用”不代表所有源码仓库都可用，反过来也一样。

### 11.4 常见依赖错误

`Unable to add a source`：

```text
检查源 URL 是否仍有效
公共源优先使用 https://cdn.cocoapods.org/
私有 GitLab 检查 HTTPS 凭据或 SSH Key
```

验证 SSH：

```bash
ssh -T git@gitlab.codemao.cn
```

`No such module` / `header file not found`：

```text
确认 pod install 成功
确认打开的是 .xcworkspace
确认 Scheme 正确
确认对应 Target 已加入依赖
检查 Build Settings 中 Header/Framework Search Paths
```

---

## 12. Build Settings 和 Build Phases

### 12.1 Build Settings

Build Settings 是最终传给编译器、链接器、资源工具和签名工具的配置集合。

配置可能来自多个层级：

```text
Xcode 默认值
Project 配置
Target 配置
.xcconfig
命令行参数
```

越具体的层级通常优先级越高。Xcode 中把显示方式切换为 `Levels`，可以看到某个值来自哪里。

常见设置：

| 设置 | 含义 |
| --- | --- |
| `PRODUCT_BUNDLE_IDENTIFIER` | Bundle Identifier |
| `IPHONEOS_DEPLOYMENT_TARGET` | 最低 iOS 版本 |
| `SWIFT_VERSION` | Swift 语言模式 |
| `OTHER_LDFLAGS` | 额外链接参数 |
| `FRAMEWORK_SEARCH_PATHS` | Framework 查找路径 |
| `HEADER_SEARCH_PATHS` | C/Objective-C 头文件路径 |
| `EXCLUDED_ARCHS` | 排除的 CPU/平台架构 |
| `DEVELOPMENT_TEAM` | 签名团队 |

### 12.2 Build Phases

Build Phases 表示 Target 的构建步骤，常见包括：

```text
Compile Sources
Link Binary With Libraries
Copy Bundle Resources
Embed Frameworks
Run Script
```

类似 Gradle Task 图，但 Build Phases 更直接地绑定在 Target 上。脚本阶段顺序错误、输入输出未声明或重复复制，都可能导致构建问题。

不要随意删除 `[CP]` 开头的 CocoaPods 脚本，它们负责校验锁文件、复制资源和嵌入动态 Framework。

---

## 13. Simulator 常用操作

### Xcode 图形界面

```text
Window > Devices and Simulators：管理设备和模拟器
Device > Rotate Left/Right：旋转
Device > Erase All Content and Settings：完全重置
Features > Location：模拟位置
```

不要把“重置模拟器”当作第一个排错步骤，它会删除模拟器内所有应用和数据。

### 命令行

查看设备：

```bash
xcrun simctl list devices available
```

启动设备：

```bash
xcrun simctl boot <DEVICE_UDID>
xcrun simctl bootstatus <DEVICE_UDID> -b
```

安装和启动：

```bash
xcrun simctl install booted /path/to/App.app
xcrun simctl launch booted cn.codemao.toolssdk
```

停止和卸载：

```bash
xcrun simctl terminate booted cn.codemao.toolssdk
xcrun simctl uninstall booted cn.codemao.toolssdk
```

截图：

```bash
xcrun simctl io booted screenshot /tmp/simulator.png
```

---

## 14. 常用编辑和导航操作

| 操作 | 快捷键 |
| --- | --- |
| Run | `Command + R` |
| Build | `Command + B` |
| Test | `Command + U` |
| Stop | `Command + .` |
| Clean Build Folder | `Command + Shift + K` |
| Open Quickly | `Command + Shift + O` |
| 全局搜索 | `Command + Shift + F` |
| 当前文件搜索 | `Command + F` |
| 跳到定义 | Command 点击符号 |
| 显示/隐藏 Navigator | `Command + 0` |
| 显示 Project Navigator | `Command + 1` |
| 显示 Issue Navigator | `Command + 5` |
| 显示 Debug Navigator | `Command + 7` |
| 显示 Report Navigator | `Command + 9` |
| 显示/隐藏 Debug Area | `Command + Shift + Y` |
| 显示/隐藏 Inspector | `Option + Command + 0` |
| 注释/取消注释 | `Command + /` |
| 重新缩进选中代码 | `Control + I` |
| 重命名符号 | 右键 `Refactor > Rename` |

Xcode 快捷键可能因版本或自定义 Key Bindings 不同，以 `Xcode > Settings > Key Bindings` 为准。

---

## 15. 常见错误：按层排查

遇到问题时，先判断属于哪一层，不要一上来就删缓存。

### 15.1 依赖解析层

症状：

```text
Unable to find a specification
Unable to add a source
Git clone failed
Authentication failed
```

检查：Podfile、Specs 源、网络、Git 权限、SSH Key、版本约束。

### 15.2 工程集成层

症状：

```text
No such module
Header file not found
Pods target 没有被构建
```

检查：是否打开 Workspace、Scheme、Target Membership、Build Phases、`.xcconfig`。

### 15.3 编译层

症状：Swift/Objective-C 语法和类型错误。

先修复日志中最早的有效 error。后续几十个错误可能只是第一个错误的连锁反应。

### 15.4 链接层

症状：

```text
Undefined symbols for architecture arm64
framework not found
building for iOS Simulator, but linking in object file built for iOS
```

检查：依赖是否被 Link、库搜索路径、平台切片、CPU 架构、静态/动态链接方式。

### 15.5 签名层

症状：

```text
Signing requires a development team
No profiles for ... were found
Provisioning profile doesn't include the selected device
Entitlements do not match
```

检查：Apple ID、Team、证书私钥、Bundle ID、设备 UDID、Capabilities。

### 15.6 安装和运行层

症状：已构建但安装失败、启动即退出、动态库找不到。

检查：Destination、签名、设备系统版本、嵌入 Framework、启动日志和崩溃报告。

---

## 16. 当前工程遇到过的两个典型问题

### 16.1 CocoaPods 公共源克隆失败

旧配置：

```ruby
source 'https://github.com/CocoaPods/Specs.git'
```

它要求克隆完整 Specs Git 仓库，体积大且容易受网络影响。现在使用：

```ruby
source 'https://cdn.cocoapods.org/'
```

CDN 按需下载索引和 Podspec，首次查询仍可能有较多请求，但不需要完整克隆历史仓库。

### 16.2 `libarclite` 缺失

错误类似：

```text
SDK does not contain 'libarclite' ... try increasing the minimum deployment target
```

原因不是 CocoaPods 没安装好，而是某些旧 Pod target 仍声明 iOS 8/9。新版 Xcode 已不再携带这些旧版本所需的 ARC 兼容库。

当前 Podfile 的 `post_install` 把所有 Pod target 的 Deployment Target 统一到 iOS 12：

```ruby
target.build_configurations.each do |config|
  config.build_settings['IPHONEOS_DEPLOYMENT_TARGET'] = '12.0'
end
```

关键原理：修改 Pods 工程级配置不一定覆盖每个 Pod Target 自己的配置；要确认最终编译命令中的 deployment target，而不是只看 Podfile 写了什么。

---

## 17. 崩溃和卡顿怎么开始定位

### 启动崩溃

```text
1. 看 Xcode Console 最后的 exception / signal
2. 看 Debug Navigator 中崩溃线程
3. 展开调用栈，找到第一帧业务代码
4. 添加 Exception Breakpoint 后重现
5. 检查动态库加载、资源和初始化顺序
```

### 运行中崩溃

常见信号：

```text
EXC_BAD_ACCESS：非法内存访问，常见于 Objective-C/C/C++ 或错误的非托管指针
SIGABRT：主动终止，常见于断言、未捕获异常
Fatal error：Swift 主动触发，例如强制解包 nil、数组越界
```

### UI 卡顿

```text
1. 暂停程序，查看主线程当前调用栈
2. 检查同步网络、文件 IO、大量 JSON/图片处理
3. 用 Time Profiler 采样
4. 检查锁竞争和主线程等待
```

iOS 中 UI 主线程对应 Android Main Looper。网络、磁盘、大图处理和长循环都不应阻塞它。

### Watchdog 终止

App 在启动、切后台或响应系统事件时长时间阻塞，可能被系统 Watchdog 直接终止。它不一定表现为普通语言异常，要结合设备日志和崩溃报告判断。

---

## 18. UIKit 生命周期与 Android 的主要差异

UIKit 常见层级：

```text
UIApplication / AppDelegate
Scene / SceneDelegate（多窗口项目）
UIWindow
UIViewController
UIView
```

UIViewController 常见生命周期：

```text
viewDidLoad：View 首次加载完成，通常只调用一次
viewWillAppear：每次即将显示
viewDidAppear：已经显示
viewWillDisappear：即将消失
viewDidDisappear：已经消失
deinit：对象释放
```

它与 Activity/Fragment 生命周期不完全对应：

- ViewController 消失不代表对象立即销毁。
- Navigation Controller 可能继续持有栈中的 ViewController。
- 闭包、Timer、Notification、Delegate 可能形成额外持有关系。
- iOS 不通过系统重建 Activity 来常规处理旋转，布局和 trait 变化模型不同。

排查“页面退出后仍在工作”时，重点检查对象所有权、取消任务、移除监听和 `deinit` 是否执行。

---

## 19. 权限、Info.plist 与 Capability

Android 常在 Manifest 声明权限，并在运行时请求危险权限。iOS 通常分两部分：

```text
Info.plist Usage Description：告诉用户为什么需要权限
运行时 API：真正触发授权弹窗
```

例如访问相机需要 `NSCameraUsageDescription`。缺失时可能在调用权限 API 时直接崩溃，而不只是返回拒绝。

部分系统能力还需要在 `Signing & Capabilities` 添加 Entitlement，例如：

- Push Notifications。
- Background Modes。
- Associated Domains。
- App Groups。
- Keychain Sharing。

Entitlement 会参与签名校验，因此 Simulator 能用不代表真机签名一定通过。

---

## 20. 推荐的日常工作流

拉取代码后：

```text
1. 看 README、Podfile 和仓库约定
2. 在 Example 目录执行 pod install
3. 打开 .xcworkspace
4. 确认 Scheme、Configuration、Destination
5. Command + B 先验证编译
6. Command + R 运行
7. 用 Xcode Console 或 Logger 看业务日志
```

提交代码前：

```text
1. 查看 git diff，确认没有用户配置和无关 project.pbxproj 变化
2. Debug 构建通过
3. 关键流程至少在 Simulator 验证
4. 涉及硬件、签名或性能时在真机验证
5. 新增权限时检查 Info.plist 和 Capability
6. 新增资源时检查 Target Membership
7. 依赖变化时说明 Podfile/锁文件变化和兼容风险
```

---

## 21. 提问或报告问题时提供什么

一份可定位的 iOS 问题报告至少包含：

```text
Xcode 版本：
macOS 版本和 Mac 架构：Intel / Apple Silicon
运行平台：Simulator / 真机
设备与 iOS 版本：
Scheme / Configuration：
复现步骤：
预期结果：
实际结果：
第一条有效错误：
完整调用栈或关键日志：
最近相关改动：
```

涉及构建时，再补充：

```text
打开的是 .xcworkspace 还是 .xcodeproj
pod --version
pod install 的结果
失败的 Target 和架构
使用 iphoneos 还是 iphonesimulator SDK
```

这比只提供最后一行 `BUILD FAILED` 有效得多。

---

## 22. 最短速查

```text
运行：Command + R
停止：Command + .
构建：Command + B
测试：Command + U
打开日志区：Command + Shift + Y
全局搜索：Command + Shift + F
快速打开：Command + Shift + O
错误列表：Command + 5
构建历史：Command + 9
有 CocoaPods：永远打开 .xcworkspace
真机失败：先看设备、账号、证书、Profile、Entitlements
架构失败：区分 iphoneos arm64 与 iphonesimulator arm64
依赖失败：区分 Specs 源、源码仓库和 Xcode 工程集成
```

遇到问题时最实用的一句话：先确认失败发生在依赖解析、工程集成、编译、链接、签名、安装还是运行阶段，再处理对应层，不要盲目清缓存。
