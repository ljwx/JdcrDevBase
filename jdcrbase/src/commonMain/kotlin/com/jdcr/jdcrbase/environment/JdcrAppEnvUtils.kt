package com.jdcr.jdcrbase.environment

import com.jdcr.jdcrbase.coroutine.JdcrSafeCoroutineScope
import com.jdcr.jdcrbase.coroutine.notifySafely
import com.jdcr.jdcrbase.datastore.JdcrDataStore
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

object JdcrAppEnvUtils {
    private const val key = "jdcr_app_env"
    private val lock = SynchronizedObject()
    private val writes = Mutex()
    private var current: Session? = null
    private class Session(val options: Map<JdcrAppEnv.Type, JdcrAppEnv>) {
        val scope = JdcrSafeCoroutineScope()
        val state = MutableStateFlow(options.getValue(JdcrAppEnv.Type.Release))
        var job: Job? = null
    }

    private fun session() = checkNotNull(current) { "请先调用 initInfo" }
    val env: StateFlow<JdcrAppEnv> get() = synchronized(lock) { session().state.asStateFlow() }

    fun initInfo(
        release: JdcrAppEnv.Release,
        staging: JdcrAppEnv.Internal.Staging,
        test: JdcrAppEnv.Internal.Test,
        dev: JdcrAppEnv.Internal.Dev,
        initFromCache: Boolean = false
    ) {
        synchronized(lock) {
            if (current != null) return
            val session = Session(listOf(release, staging, test, dev).associateBy { it.type })
            current = session
            if (initFromCache) session.job = session.scope.launch {
                val restored = getTypeCache()
                synchronized(lock) {
                    if (isActive) session.state.value = session.options.getValue(restored)
                }
            }
        }
    }

    fun changeEnv(env: JdcrAppEnv.Type, success: ((Boolean) -> Unit)?) {
        synchronized(lock) {
            val session = current ?: return@synchronized
            session.job?.cancel()
            session.job = session.scope.launch {
                val saved = writes.withLock { JdcrDataStore.putString(key, env.type) }
                synchronized(lock) {
                    if (isActive && saved) session.state.value = session.options.getValue(env)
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

    suspend fun getTypeCache(): JdcrAppEnv.Type {
        val saved = JdcrDataStore.getString(key)
        return JdcrAppEnv.Type.entries.firstOrNull { it.type == saved } ?: JdcrAppEnv.Type.Release
    }

    fun destroy() {
        synchronized(lock) {
            current?.scope?.destroy()
            current = null
        }
    }
}

internal expect val callbackDispatcher: CoroutineDispatcher
