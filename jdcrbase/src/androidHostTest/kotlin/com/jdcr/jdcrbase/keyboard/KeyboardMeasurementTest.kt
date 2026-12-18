package com.jdcr.jdcrbase.keyboard

import com.jdcr.jdcrbase.keyboard.SoftKeyboardMonitor.Visibility
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class KeyboardMeasurementTest {
    private fun measure(bottom: Int) =
        classifyLegacyKeyboardFrame(LegacyKeyboardFrame(0, 1000, bottom, 50), 80)

    @Test fun restartingDoesNotReusePreviousHideTimerOrDeliveredState() {
        val filter = KeyboardStateFilter(120)
        val shown = measure(870)
        assertEquals(shown, filter.accept(shown, 0).state)
        filter.accept(measure(950), 10)
        filter.reset()
        assertEquals(120L, filter.accept(measure(950), 200).retryAfterMillis)
        assertEquals(shown, filter.accept(shown, 210).state)
    }

    @Test fun thresholdExcludesNavigationBarButHeightIncludesIt() {
        assertEquals(Visibility.HIDDEN, measure(950).visibility)
        assertEquals(Visibility.UNKNOWN, measure(871).visibility)
        assertNull(measure(871).heightPx)
        assertEquals(Visibility.SHOWN, measure(870).visibility)
        assertEquals(130, measure(870).heightPx)
        assertEquals(Visibility.UNKNOWN, measure(1001).visibility)
    }

    @Test fun uncertaintyCancelsPendingHideAndRequiresAnotherMeasurement() {
        val filter = KeyboardStateFilter(120)
        filter.accept(measure(870), 0)
        assertEquals(120L, filter.accept(measure(950), 10).retryAfterMillis)
        assertEquals(Visibility.UNKNOWN, filter.accept(measure(871), 60).state?.visibility)
        assertEquals(120L, filter.accept(measure(950), 130).retryAfterMillis)
        assertEquals(Visibility.HIDDEN, filter.accept(measure(950), 250).state?.visibility)
        assertNull(filter.accept(measure(950), 300).state)
    }
}
