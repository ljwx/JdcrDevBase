# Kotlin 值校验速查

| 写法 | 适用场景 | 条件失败或值无效时 |
| --- | --- | --- |
| `require(condition) { ... }` | 检查调用方必须满足的参数约定 | 抛 `IllegalArgumentException` |
| `check(condition) { ... }` | 检查对象状态、初始化或调用顺序 | 抛 `IllegalStateException` |
| `requireNotNull(value) { ... }` | 取出必须非空的参数 | 抛 `IllegalArgumentException` |
| `checkNotNull(value) { ... }` | 取出状态中应当存在的值 | 抛 `IllegalStateException` |
| `value.takeIf { ... }` | 条件成立时保留原值 | 条件为假时返回 `null` |
| `value.takeUnless { ... }` | 用排除条件筛选原值，例如排除空白字符串 | 条件为真时返回 `null` |
| `value ?: fallback` | 给可空值提供默认值或提前结束操作 | 左侧为 `null` 时执行右侧 |
| `text.toIntOrNull()`、`value as? T` | 尝试解析整数或转换类型 | 失败时返回 `null` |
| `error(message)` | 执行到了按约定不可达的分支 | 抛 `IllegalStateException` |
| `assert(condition) { ... }` | 调试时验证假设 | JVM 启用断言时抛 `AssertionError` |

## 参数约定与运行状态

```kotlin
fun openEditor(session: EditorSession?, workId: String) {
    require(workId.isNotBlank()) { "workId 不能为空白" }
    check(session != null) { "编辑器会话尚未初始化" }
    session.open(workId)
}
```

两条检查的消息只在各自失败时计算。通过 `check` 后，Kotlin 能把这个稳定的 `session` 参数智能转换为非空。也可以用 `val readySession = checkNotNull(session)` 直接取得非空值。Debug 和 Release 都执行这些前置条件检查。JVM 上的 `assert` 在默认编译模式下由运行时的 `-ea` 开关启用。 [前置条件源码](https://github.com/JetBrains/kotlin/blob/v1.7.22/libraries/stdlib/src/kotlin/util/Preconditions.kt) · [assert API](https://kotlinlang.org/api/core/kotlin-stdlib/kotlin/assert.html)

## 配置无效时记录日志并回退

```kotlin
private const val DEFAULT_TIMEOUT_MS = 5_000

fun resolveTimeoutMs(configuredMs: String): Int =
    configuredMs.toIntOrNull()?.takeIf { it > 0 } ?: run {
        CTLogReporter.report(
            CTLogRecord(
                event = "invalid_timeout",
                message = "超时配置无效，使用默认值",
                level = CTLogLevel.WARN,
            )
        )
        DEFAULT_TIMEOUT_MS
    }
```

格式错误、整数溢出和非正数都回退到 `5_000` 毫秒。`?:` 的右侧只在左侧为 `null` 时执行。 [整数安全解析](https://kotlinlang.org/api/core/kotlin-stdlib/kotlin.text/to-int-or-null.html) · [takeIf 与 takeUnless](https://kotlinlang.org/docs/scope-functions.html#takeif-and-takeunless) · [Elvis 运算符](https://kotlinlang.org/docs/null-safety.html#elvis-operator)

## 缺少必填值时返回业务失败

```kotlin
fun openExistingWork(rawWorkId: String?): OpenResult {
    val workId = rawWorkId?.takeUnless { it.isBlank() }
        ?: return OpenResult.InvalidWorkId

    return openWork(workId)
}
```

这里用 `OpenResult` 表示业务的打开结果。空值或空白字符串在打开之前就返回错误，后续拿到的是非空、非空白的 `workId`。如果调用方只关心取值是否成功，也可以通过 `T?` 表达缺失。需要携带原因时，用现有业务错误类型或 `Result<T>`。 [Kotlin 空安全](https://kotlinlang.org/docs/null-safety.html) · [Result API](https://kotlinlang.org/api/core/kotlin-stdlib/kotlin/-result/)

## 日志与执行时机

- 后续逻辑能处理该值时，一句 `if (!condition) report(...)` 就可以完成诊断。需要回退时，把日志写进 `?: run { ... }` 的分支。
- Tools SDK 的 `CTLogReporter` 会按进程生命周期持有宿主注册的接收端。首次上报前注册应用级接收端，避免它持有 `Activity`、`Fragment` 或 `View`。
- `takeIf` 作用于已得到的值。`loadWork().takeIf { canOpen }` 会先执行 `loadWork()`。要按条件执行这个动作，用 `if (canOpen) loadWork()`。
