package com.jdcr.jdcrbase.environment

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

internal actual val callbackDispatcher: CoroutineDispatcher get() = Dispatchers.Default
