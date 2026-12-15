package com.jdcr.jdcrbase.coroutine

internal actual fun reportCoroutineError(error: Throwable) {
    error.printStackTrace()
}
