# SDK 质量复核记录

2026-12-17 · 修复后工作区 · [架构设计指南](SDK架构设计指南.md) · [代码实现规范](SDK代码实现规范.md)

## 范围与结论

按 KmpApp 的 gradle/libs.versions.toml、SDK 二进制接入记录和各库 settings.gradle.kts 交叉核对，本轮覆盖此前这一批 11 个 SDK 仓库。HTTP 的传输、WebSocket，Compose 的多状态、导航、刷新和加载更多，以及录音识别、相机扫码等子模块随所属仓库看待。另有独立的 Android JdcrWebView/jdcrhybrid，以及 JdcrDependencies、JdcrCommonModule、JdcrFeature 等相邻项目，未纳入这一批的修改或评分。

**共同的优势是共享规则已能脱离页面和设备做回归。最需要继续验证的是平台资源的生命周期和已发布消费者兼容性。** 本次在每个库修复了具体问题。保留已有成功流程、兼容入口和产品使用方式。未发布新版，KmpApp 已绑定的二进制仍是此前版本。各库的 docs/升级与行为变更.md 记录调用方可观察的变化。

## 评分办法

按修复后的证据评分。每维满分 10 分，按 0.5 分取值，七维等权。先计算原始平均，再按一位小数展示。分数是工程评审判断。9 分表示关键路径清楚、有稳定替换边界和对应验证，8 分表示日常可维护、仍有明确边界待补，7 分表示存在集中复杂度或证据短板。已知的数据丢失、身份串用、崩溃等问题单独判定发布风险，不能靠平均分抵消。

- 简洁看最短调用和冗余步骤。干净看依赖方向、状态归属、职责分离和重复逻辑。
- 优雅看接口是否贴合调用者的任务、默认值和成功失败语义是否一致。灵活看真实变化能否局部处理。
- 稳健看取消、重入、故障恢复和资源释放。跨平台看语义复用、平台限制和各端实际验证。
- 长期维护看修改范围、回归证据、旧版本兼容、文档及制品可消费性。未跑全量 API 基线和真机回归，保留相应扣分。

| SDK | 简洁 | 干净 | 优雅 | 灵活 | 稳健 | 跨平台 | 长期维护 | 综合 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| DevBase | 8.0 | 8.0 | 8.0 | 8.5 | 8.5 | 8.0 | 8.0 | 8.1 |
| Compose | 8.5 | 9.0 | 9.0 | 9.0 | 8.5 | 8.5 | 8.5 | 8.7 |
| HTTP | 8.0 | 8.5 | 8.5 | 9.0 | 8.5 | 8.0 | 8.5 | 8.4 |
| Log | 9.0 | 8.5 | 8.5 | 9.0 | 8.5 | 8.5 | 8.5 | 8.6 |
| BLE | 7.5 | 8.0 | 8.0 | 8.0 | 8.0 | 7.5 | 8.0 | 7.9 |
| Permissions | 8.5 | 8.5 | 8.5 | 8.5 | 8.5 | 8.0 | 8.5 | 8.4 |
| MediaPlayer | 8.0 | 8.5 | 8.5 | 9.0 | 8.0 | 8.0 | 8.0 | 8.3 |
| Database | 7.5 | 8.0 | 8.0 | 8.5 | 8.5 | 8.5 | 8.0 | 8.1 |
| File | 9.0 | 9.0 | 8.5 | 8.5 | 8.0 | 8.0 | 8.5 | 8.5 |
| AudioRecord | 8.0 | 8.5 | 8.5 | 9.0 | 8.0 | 8.0 | 8.0 | 8.3 |
| Camera | 7.5 | 8.0 | 8.0 | 8.0 | 8.0 | 7.5 | 8.0 | 7.9 |
| 各库均值 | 8.1 | 8.4 | 8.4 | 8.6 | 8.3 | 8.0 | 8.2 | 8.3 |

## 逐库复盘

基线列为改动前的 Git HEAD，原有本地工作区差异也参与了本地构建。各行给出代表性路径和扣分依据，未穷举全部公开方法。

| 仓库与基线 | 本轮保留的设计与实际重构 | 主要扣分项和下次验证 |
| --- | --- | --- |
| JdcrDevBase 4af7423 | JdcrPreferences 在读取边界核对真实类型，旧值不匹配时返回默认值，保留 Double 文本。safeSuspendCancellableCoroutine 覆盖同步注册期间的取消 | 同步兼容入口仍阻塞调用线程。inline 修复要求宿主重新编译，需测旧应用覆盖升级和系统键盘变化 |
| JdcrCompose 33ab967 | 保留组合树默认模板和实例操作回调。PullRefreshState 区分页面作用域与配置对象寿命，旧状态不能再启动请求 | 刷新手势和动画有多阶段协作。需在不同密度、横竖屏及平台返回手势下验证重组 |
| JdcrHttp 70817e1 | 共享 ContentRange 规则从网络和写盘中独立，拒绝溢出偏移。206 和 416 统一校验版本。JdcrWebSocketManager 防止迟到登记并覆盖读任务未启动的关闭。保留会话更新和传输排队规则 | 传输仍有多个成功出口。416 无有效标识时沿用旧策略，重要文件应提供 expectedSha256。补真机弱网和换账号回归 |
| jdcrlog 644a154 | BufferedLogSink 和 AndroidLogCache 区分单批超时与拥有者取消，失败批次通知一次，后续批次继续 | 失败批次不自动重试。补高压、进程被杀和重复注册下的丢失量与关闭耗时 |
| JdcrBleCommon d2eebbd | 保留协议和流控。JdcrBleSendQueue.Pending 隔离已入队完成回调抛错，防止误断连和清理中断，诊断只含异常类型 | Android 连接和服务端协调仍复杂，入队前同步拒绝的回调需宿主处理。需测双机拥塞、断连、重连、iOS 订阅和流控 |
| JdcrPermissions 47f505f | PermissionClient 共享能力判定，Android 队首按组复核有限授权和无说明拒绝，旧链式入口保留 | 宿主生命周期和权限组合有系统差异。需测真实授权弹窗、切后台、设置返回与部分授权 |
| JdcrMediaPlayer adeefb1 | JdcrAudioStreamPlayer.recover 负责普通失败恢复，释放后不再新建输入。播放和释放同时失败时保留首错，旧回调隔离 | 多引擎与流式输出仍需设备验证。关注音频中断、不同编码、字幕时序及会话连续切换 |
| JdcrDatabase 10a9bfc | queryBasicBatch 在已接纳事务内复用内部查询。RESET_PLAY_COUNT 在同一事务更新有效媒体及本地用户状态，保留其他用户字段 | 主表和用户表共同表达计数，历史差异不会在开库时主动修复。需用旧库样本核对升级、重开与多账号 |
| JdcrFile 55250ac | JdcrFiles.replace 只在失败时清理临时文件并保留首错。Android 批量操作下一项开始前检查取消 | 清理失败可能留下分片，已完成改名不回滚。不同系统文件提供方的授权和中断需实测 |
| JdcrAudioRecord 0d492a8 | PcmRecording.run 统一判定最终成功，主动停止写尾失败进入 Failed，stopAndAwait 保持等待语义 | 采集、编码、识别存在不同平台能力和结束时机。需测来电、磁盘不足和真实音频文件回放 |
| JdcrCameraCommon b4905f4 | CameraRequests.await 先登记新等待再完成旧等待，重入时仅最新请求可绑定 | 硬件会话和预览仍高度依赖各端实现。需测横屏浮窗、镜头连续切换、授权中断与 iOS 图层回收 |

## 验证记录

以下命令在各自仓库执行，共用前缀 `./gradlew --offline --max-workers=2`。所有仓库均执行 `:app:assembleDebug` 和 `git diff --check` 并通过。表格列出其余任务，可按行复跑。报告以本次任务对应的 build/test-results XML 为准，包含 Gradle 判定仍有效的结果，排除历史目录和重复运行次数。

| 仓库 | 其余任务 | 通过项 |
| --- | --- | --- |
| DevBase | `:jdcrbase:jvmTest :jdcrbase:testAndroidHostTest :jdcrbase:compileTestKotlinIosArm64 :app:testDebugUnitTest` | 12 |
| Compose | `jvmTest testAndroidHostTest compileKotlinIosArm64 compileKotlinJs compileKotlinWasmJs :app:testDebugUnitTest` | 76 |
| HTTP | `:jdcrhttp-core:testAndroidHostTest --rerun :jdcrtransfer:testAndroidHostTest --rerun :jdcrhttp:testAndroidHostTest --rerun :jdcrwebsocket:testAndroidHostTest --rerun compileTestKotlinIosArm64` | 51 |
| Log | `:jdcrlog:testAndroidHostTest :jdcrlog:desktopTest :jdcrlog:compileKotlinIosArm64 :jdcrlog:compileKotlinJs :jdcrlog:compileKotlinWasmJs` | 26 |
| BLE | `testDebugUnitTest jvmTest compileTestKotlinIosArm64` | 46 |
| Permissions | `:jdcrpermission:testAndroidHostTest :app:testDebugUnitTest :jdcrpermission:compileTestKotlinIosArm64 :jdcrpermission:compileTestKotlinIosSimulatorArm64` | 32 |
| MediaPlayer | `:jdcrmediaplayer:testAndroidHostTest :jdcrmediaplayer:compileTestKotlinIosArm64` | 26 |
| Database | `:jdcrdatabase:jvmTest :media-contract:jvmTest :media-contract:testAndroidHostTest :jdcrdatabase:compileKotlinIosArm64` | 41 |
| File | `:file-core:jvmTest :file-core:compileKotlinIosArm64 :jdcrfile:testDebugUnitTest` | 7 |
| AudioRecord | `testDebugUnitTest jvmTest compileTestKotlinIosArm64 compileKotlinIosSimulatorArm64` | 49 |
| Camera | `testDebugUnitTest jvmTest compileTestKotlinIosArm64 compileKotlinIosSimulatorArm64` | 14 |

**合计 380 项，失败、错误和跳过均为 0。** 包含同一共享用例在不同目标的执行结果，以及部分 Demo 单测。未统计未执行的设备用例。BLE 核心的共享用例运行在 JVM，Android 适配层另有本地测试。编译 iOS 目标时没有启动模拟器。代码规范中的 PCM 示例另用 Kotlin/JVM 编译运行，四个断言通过，未计入表内。

## 发布前的边界

1. 当前验证支持继续在源码层维护。未做真机、浏览器运行、全量公开 API 覆盖、旧版二进制兼容自动检查、线上数据升级和远端制品消费。iOS 编译只说明相应目标可编译。
2. 优先使用旧数据和消费端样本验证数据库、偏好、续传，再安排蓝牙、相机、播放器和录音的真实设备中断测试。已在使用旧版的项目逐项检查所属仓库升级说明。
3. 发布前对比公共签名与平台元数据，用独立工程拉取拟发版本。确认再替换应用内制品，保留旧坐标和回滚条件。全量 API 自测和兼容检查自动化仍为独立待办。
