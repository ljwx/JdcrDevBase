package com.jdcr.jdcrbase

import com.jdcr.jdcrbase.coroutine.*
import com.jdcr.jdcrbase.view.ClickThrottle
import com.jdcr.jdcrbase.datastore.JdcrPreferences
import com.jdcr.jdcrbase.number.to2Decimal
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*
import kotlin.time.TestTimeSource
import kotlin.time.Duration.Companion.milliseconds

class BaseTest {
    @Test fun exactWindow() {
        val time = TestTimeSource()
        val gate = ClickThrottle(300, time)
        assertTrue(gate.tryAcquire())
        time += 299.milliseconds
        assertFalse(gate.tryAcquire())
        time += 1.milliseconds
        assertTrue(gate.tryAcquire())
        assertEquals(1.24f, 1.236f.to2Decimal())
    }

    @Test fun callbacks() = runTest {
        assertEquals(1, safeSuspendCancellableCoroutine<Int> { it(1); it(2) })
        var clean = 0
        val child = launch(start = CoroutineStart.UNDISPATCHED) {
            safeSuspendCancellableCoroutine<Unit>({ clean++ }) { }
        }
        child.cancelAndJoin()
        assertEquals(1, clean)
    }

    @Test fun cancellationDuringRegistrationDetachesAfterBinding() = runTest {
        var bound = false
        var detached = 0
        val task = launch {
            safeSuspendCancellableCoroutine<Unit>(onCancel = {
                bound = false
                detached++
            }) {
                cancel()
                bound = true
            }
        }
        task.join()
        assertTrue(task.isCancelled)
        assertFalse(bound)
        assertEquals(1, detached)
    }

    @Test fun storePropagatesCancellation() = runTest {
        val store = JdcrPreferences { throw CancellationException("abort") }
        assertFailsWith<CancellationException> { store.getString("key") }
        assertFailsWith<CancellationException> { store.putLong("key", 2) }
    }

    @Test fun childCancellationDoesNotDestroyScope() = runTest {
        JdcrSafeCoroutineScope().use { scope ->
            val child = scope.async(start = CoroutineStart.LAZY) { 1 }
            scope.cancelChildren()
            assertTrue(child.isCancelled)
            assertEquals(2, scope.async { 2 }.await())
            scope.destroy()
            assertFalse(scope.isActive)
        }
    }
}
