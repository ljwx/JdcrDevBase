package com.jdcr.jdcrbase.coroutine

internal actual fun reportCoroutineError(error: Throwable) {
    com.jdcr.jdcrbase.log.JdcrDevBaseLog.e("协程执行失败", error)
}
