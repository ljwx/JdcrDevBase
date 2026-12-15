package com.jdcr.jdcrbase.exception

fun Throwable?.toStackTraceText(): String? = this?.stackTraceToString()
