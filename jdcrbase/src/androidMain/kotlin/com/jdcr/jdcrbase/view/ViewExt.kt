package com.jdcr.jdcrbase.view

import android.view.View

fun View.setThrottleClickListener(
    intervalMillis: Long = 300L,
    onClick: (View) -> Unit
) {
    val throttle = ClickThrottle(intervalMillis)
    setOnClickListener { if (throttle.tryAcquire()) onClick(it) }
}
