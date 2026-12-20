package com.jdcr.jdcrbase.environment

import androidx.datastore.preferences.core.stringPreferencesKey
import com.jdcr.jdcrbase.coroutine.JdcrSafeCoroutineScope
import com.jdcr.jdcrbase.coroutine.notifySafely
import com.jdcr.jdcrbase.datastore.JdcrDataStore
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface EnvHostData {
    val first: String
    val second: String
    val third: String
    val fourth: String
        get() = ""
    val fifth: String
        get() = ""
    val sixth: String
        get() = ""
    val seventh: String
        get() = ""
    val eighth: String
        get() = ""
    val ninth: String
        get() = ""
    val tenth: String
        get() = ""
}

sealed class JdcrAppEnv(
    open val type: Type,
    open val host: EnvHostData,
    open val webHost: EnvHostData
) {

    enum class Type(val type: String) {
        Release("Release"),
        Staging("Staging"),
        Test("Test"),
        Dev("Dev"),
    }

    data class Release(
        override val host: EnvHostData,
        override val webHost: EnvHostData
    ) : JdcrAppEnv(Type.Release, host, webHost)

    sealed class Internal(
        override val type: Type,
        override val host: EnvHostData,
        override val webHost: EnvHostData
    ) : JdcrAppEnv(type, host, webHost) {

        data class Dev(
            override val host: EnvHostData,
            override val webHost: EnvHostData
        ) :
            Internal(Type.Dev, host, webHost)

        data class Test(
            override val host: EnvHostData,
            override val webHost: EnvHostData,
            var extension: String? = null,
        ) :
            Internal(Type.Test, host, webHost)

        data class Staging(
            override val host: EnvHostData,
            override val webHost: EnvHostData
        ) :
            Internal(Type.Staging, host, webHost)
    }

}

/** 首次选择失败时保留默认环境，并交由调用方决定是否允许发送请求。 */
data class EnvironmentSelection(val environment: JdcrAppEnv, val failure: Exception? = null)

private object EmptyHosts : EnvHostData {
    override val first = ""
    override val second = ""
    override val third = ""
}

object JdcrAppEnvUtils {
    private const val key = "jdcr_app_env"
    private val lock = SynchronizedObject()
    private val writes = Mutex()
    private var current: Session? = null

    private class Session(
        val options: Map<JdcrAppEnv.Type, JdcrAppEnv>,
        val save: suspend (JdcrAppEnv.Type) -> Boolean
    ) {
        val scope = JdcrSafeCoroutineScope()
        val state = MutableStateFlow(options.getValue(JdcrAppEnv.Type.Release))
        val ready = CompletableDeferred<Unit>()
        var failure: Exception? = null
        var job: Job? = null

        // 取消的旧读写不得覆盖后来的选择。即便结果仍是 Release，也要单独通知等待者。
        suspend fun select(readOrSave: suspend () -> JdcrAppEnv.Type): Boolean {
            var error: Exception? = null
            val selected = try {
                readOrSave()
            } catch (e: Exception) {
                error = e
                null
            }
            val context = currentCoroutineContext()
            synchronized(lock) {
                context.ensureActive()
                if (selected != null) {
                    failure = null
                    state.value = options.getValue(selected)
                } else if (!ready.isCompleted) {
                    failure = error
                }
            }
            ready.complete(Unit)
            return selected != null
        }
    }

    private fun session() = checkNotNull(current) { "请先调用 initInfo" }
    val env: StateFlow<JdcrAppEnv> get() = synchronized(lock) { session().state.asStateFlow() }

    /** 只选择环境类型。App 用 type 查自己的服务地址表，旧 host 和 webHost 字段留空。 */
    fun initInfo(initFromCache: Boolean = false) = initInfo(
        JdcrAppEnv.Release(EmptyHosts, EmptyHosts),
        JdcrAppEnv.Internal.Staging(EmptyHosts, EmptyHosts),
        JdcrAppEnv.Internal.Test(EmptyHosts, EmptyHosts),
        JdcrAppEnv.Internal.Dev(EmptyHosts, EmptyHosts),
        initFromCache
    )

    fun initInfo(
        release: JdcrAppEnv.Release,
        staging: JdcrAppEnv.Internal.Staging,
        test: JdcrAppEnv.Internal.Test,
        dev: JdcrAppEnv.Internal.Dev,
        initFromCache: Boolean = false
    ) = start(
        listOf(release, staging, test, dev).associateBy { it.type },
        if (initFromCache) ::readCachedType else null
    )

    internal fun start(
        options: Map<JdcrAppEnv.Type, JdcrAppEnv>,
        restore: (suspend () -> JdcrAppEnv.Type)?,
        save: suspend (JdcrAppEnv.Type) -> Boolean = { JdcrDataStore.putString(key, it.type) }
    ) {
        synchronized(lock) {
            if (current != null) return
            val session = Session(options, save)
            current = session
            if (restore == null) session.ready.complete(Unit)
            else session.job = session.scope.launch { session.select(restore) }
        }
    }

    /** 等待当前会话完成首次选择。销毁会取消旧会话等待者，后续调用返回最新已确定的环境。 */
    suspend fun awaitReady(): EnvironmentSelection {
        val session = synchronized(lock) { session() }
        session.ready.await()
        return synchronized(lock) {
            if (current !== session) throw CancellationException("环境会话已销毁")
            EnvironmentSelection(session.state.value, session.failure)
        }
    }

    fun changeEnv(env: JdcrAppEnv.Type, success: ((Boolean) -> Unit)? = null) {
        synchronized(lock) {
            val session = current ?: return@synchronized
            session.job?.cancel()
            session.job = session.scope.launch {
                val saved = session.select {
                    check(writes.withLock { session.save(env) }) { "保存环境失败" }
                    env
                }
                if (success != null) withContext(callbackDispatcher) { success(saved) }
            }
            return
        }
        // 未接纳任务时没有可用会话。在锁外同步告知拒绝，允许调用方重新初始化。
        if (success != null) notifySafely { success(false) }
    }

    /** 跨生命周期读取。未初始化或已销毁时，不猜测环境。 */
    fun getCurrentOrNull(): JdcrAppEnv? = synchronized(lock) { current?.state?.value }

    fun getCurrent(): JdcrAppEnv = env.value
    fun isCurrentRelease(): Boolean = getCurrent() is JdcrAppEnv.Release

    // 普通偏好读取会将错误折叠为默认值。恢复时必须区分缺少键和读盘失败。
    private suspend fun readCachedType(): JdcrAppEnv.Type = withTimeout(5_000) {
        val saved = JdcrDataStore.getDataStore().data.first()[stringPreferencesKey(key)]
            ?: return@withTimeout JdcrAppEnv.Type.Release
        JdcrAppEnv.Type.entries.firstOrNull { it.type == saved } ?: error("无法识别已保存的环境")
    }

    suspend fun getTypeCache(): JdcrAppEnv.Type {
        val saved = JdcrDataStore.getString(key)
        return JdcrAppEnv.Type.entries.firstOrNull { it.type == saved } ?: JdcrAppEnv.Type.Release
    }

    fun destroy() {
        val previous = synchronized(lock) {
            val session = current ?: return
            current = null
            session.scope.destroy()
            session
        }
        previous.ready.cancel()
    }
}

internal expect val callbackDispatcher: CoroutineDispatcher
