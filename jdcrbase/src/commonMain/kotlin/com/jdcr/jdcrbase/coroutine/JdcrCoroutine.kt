package com.jdcr.jdcrbase.coroutine

import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.async as nativeAsync

suspend inline fun <T> safeSuspendCancellableCoroutine(
    crossinline onCancel: () -> Unit = {},
    crossinline register: (once: (T) -> Unit) -> Unit
): T = suspendCancellableCoroutine { cont ->
    val once = MutableStateFlow(false)
    try {
        if (cont.isActive) register { value ->
            if (once.compareAndSet(false, true) && cont.isActive) {
                cont.resume(value)
            }
        }
    } finally {
        // 注册必须同步且短暂。若期间已取消，安装处理器时会立即执行解绑。
        cont.invokeOnCancellation { notifySafely { onCancel() } }
    }
}

class JdcrSafeCoroutineScope(
    defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    tag: String = "jdcrSafeCoroutine",
    private val onError: ((Throwable) -> Unit)? = null
) : CoroutineScope, AutoCloseable {
    private val rootJob = SupervisorJob()
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        report(throwable)
    }

    override val coroutineContext: CoroutineContext =
        rootJob + defaultDispatcher + exceptionHandler + CoroutineName(tag)

    /**
     * 专门为 async 准备的安全补丁（保留原生方法名）
     * 解决原生 async 吞异常的痛点，但保留最原汁原味的 Kotlin 语法
     */
    fun <T> async(
        context: CoroutineContext = EmptyCoroutineContext,
        start: CoroutineStart = CoroutineStart.DEFAULT,
        block: suspend CoroutineScope.() -> T
    ): Deferred<T> {
        val deferred = nativeAsync(context, start, block)
        deferred.invokeOnCompletion { cause ->
            if (cause != null && cause !is CancellationException) {
                report(cause)
            }
        }
        return deferred
    }

    private fun report(throwable: Throwable) {
        if (throwable is CancellationException) return
        notifySafely { reportCoroutineError(throwable) }
        notifySafely { onError?.invoke(throwable) }
    }

    fun cancelChildren() {
        coroutineContext.cancelChildren(CancellationException("全部任务取消"))
    }

    override fun close() = destroy()

    fun destroy() {
        coroutineContext.cancel(CancellationException("销毁协程"))
    }
}

// 完成和取消处理器不能再抛普通异常。诊断失败时不重新调用宿主的错误回调。
@PublishedApi
internal inline fun notifySafely(notify: () -> Unit) {
    try {
        notify()
    } catch (error: Exception) {
        println("JdcrDevBase callback failed (${error::class.simpleName})")
    }
}

internal expect fun reportCoroutineError(error: Throwable)
