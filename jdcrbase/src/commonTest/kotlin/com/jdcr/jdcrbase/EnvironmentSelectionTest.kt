package com.jdcr.jdcrbase

import com.jdcr.jdcrbase.environment.EnvHostData
import com.jdcr.jdcrbase.environment.JdcrAppEnv
import com.jdcr.jdcrbase.environment.JdcrAppEnv.Type
import com.jdcr.jdcrbase.environment.JdcrAppEnvUtils
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class EnvironmentSelectionTest {
    private val hosts = object : EnvHostData {
        override val first = "example"
        override val second = ""
        override val third = ""
    }
    private val options = listOf(
        JdcrAppEnv.Release(hosts, hosts),
        JdcrAppEnv.Internal.Staging(hosts, hosts),
        JdcrAppEnv.Internal.Test(hosts, hosts),
        JdcrAppEnv.Internal.Dev(hosts, hosts)
    ).associateBy { it.type }

    @AfterTest fun cleanup() = JdcrAppEnvUtils.destroy()

    @Test fun equalReleaseAndDifferentDevBothWaitForDisk() = runTest {
        for (type in listOf(Type.Release, Type.Dev)) {
            val read = CompletableDeferred<Type>()
            JdcrAppEnvUtils.start(options, read::await)
            val selection = async(start = CoroutineStart.UNDISPATCHED) { JdcrAppEnvUtils.awaitReady() }
            assertEquals(Type.Release, JdcrAppEnvUtils.env.value.type)
            assertFalse(selection.isCompleted)
            read.complete(type)
            assertNull(selection.await().failure)
            assertSame(options[type], selection.await().environment)
            JdcrAppEnvUtils.destroy()
        }
    }

    @Test fun activeSelectionSupersedesReadOnlyAfterSave() = runTest {
        val reading = CompletableDeferred<Unit>()
        val saving = CompletableDeferred<Boolean>()
        JdcrAppEnvUtils.start(options, {
            reading.complete(Unit)
            awaitCancellation()
        }) { saving.await() }
        reading.await()
        val result = async(start = CoroutineStart.UNDISPATCHED) { JdcrAppEnvUtils.awaitReady() }
        JdcrAppEnvUtils.changeEnv(Type.Test)
        assertFalse(result.isCompleted)
        saving.complete(true)
        assertEquals(Type.Test, result.await().environment.type)
        assertNull(result.await().failure)
    }

    @Test fun failedReadAndFailedFirstSelectionExposeFallback() = runTest {
        JdcrAppEnvUtils.start(options, { error("read") })
        assertEquals("read", JdcrAppEnvUtils.awaitReady().failure?.message)
        assertTrue(JdcrAppEnvUtils.isCurrentRelease())
        JdcrAppEnvUtils.destroy()
        JdcrAppEnvUtils.start(options, { awaitCancellation() }) { false }
        JdcrAppEnvUtils.changeEnv(Type.Dev)
        assertNotNull(JdcrAppEnvUtils.awaitReady().failure)
        assertTrue(JdcrAppEnvUtils.isCurrentRelease())
    }

    @Test fun destroyedWaiterCannotSeeNewSession() = runTest {
        JdcrAppEnvUtils.start(options, { awaitCancellation() })
        val old = async(start = CoroutineStart.UNDISPATCHED) { JdcrAppEnvUtils.awaitReady() }
        JdcrAppEnvUtils.destroy()
        assertFailsWith<IllegalStateException> { JdcrAppEnvUtils.awaitReady() }
        JdcrAppEnvUtils.initInfo()
        assertFailsWith<CancellationException> { old.await() }
        val current = JdcrAppEnvUtils.awaitReady()
        assertEquals(Type.Release, current.environment.type)
        assertNull(current.failure)
    }
}
