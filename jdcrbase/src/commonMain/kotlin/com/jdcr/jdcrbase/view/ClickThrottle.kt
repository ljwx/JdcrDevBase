package com.jdcr.jdcrbase.view

import kotlin.time.TimeSource

/** 每个交互目标单独持有，在 UI 线程调用。 */
class ClickThrottle(private val intervalMillis: Long = 300L, private val clock: TimeSource = TimeSource.Monotonic) {
    init { require(intervalMillis >= 0L) }
    private var last: kotlin.time.TimeMark? = null
    fun tryAcquire(): Boolean {
        if (last?.elapsedNow()?.inWholeMilliseconds?.let { it < intervalMillis } == true) return false
        last = clock.markNow()
        return true
    }
}
