package com.nuvio.app.features.profiles

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ProfileSelectionGreetingsTest {
    @Test
    fun mapsLocalHoursToExpectedDayPeriods() {
        assertEquals(GreetingDayPeriod.MORNING, greetingDayPeriodForHour(5))
        assertEquals(GreetingDayPeriod.MORNING, greetingDayPeriodForHour(11))
        assertEquals(GreetingDayPeriod.AFTERNOON, greetingDayPeriodForHour(12))
        assertEquals(GreetingDayPeriod.AFTERNOON, greetingDayPeriodForHour(16))
        assertEquals(GreetingDayPeriod.EVENING, greetingDayPeriodForHour(17))
        assertEquals(GreetingDayPeriod.EVENING, greetingDayPeriodForHour(21))
        assertEquals(GreetingDayPeriod.LATE_NIGHT, greetingDayPeriodForHour(22))
        assertEquals(GreetingDayPeriod.LATE_NIGHT, greetingDayPeriodForHour(0))
        assertEquals(GreetingDayPeriod.LATE_NIGHT, greetingDayPeriodForHour(4))
    }

    @Test
    fun eachPeriodProvidesMultipleNonBlankGreetings() {
        GreetingDayPeriod.entries.forEach { period ->
            val pool = profileSelectionGreetingsForPeriod(period)
            assertTrue(pool.size >= 3, "Expected at least 3 greetings for $period")
            assertTrue(pool.all { it.isNotBlank() }, "Blank greeting found in $period")
        }
    }

    @Test
    fun pickNextGreetingIndexAvoidsRepeatingPreviousSelection() {
        val poolSize = 4
        for (previous in 0 until poolSize) {
            val picked = pickNextGreetingIndex(
                poolSize = poolSize,
                previousIndex = previous,
                initialIndex = previous,
                random = Random(42),
            )
            assertNotEquals(previous, picked)
            assertTrue(picked in 0 until poolSize)
        }
    }

    @Test
    fun pickNextGreetingIndexHandlesOutOfRangePreviousIndexFromOlderPool() {
        val picked = pickNextGreetingIndex(
            poolSize = 4,
            previousIndex = 7,
            initialIndex = 2,
            random = Random(1),
        )
        assertEquals(2, picked)
    }

    @Test
    fun pickNextGreetingIndexHandlesNullPreviousIndex() {
        val picked = pickNextGreetingIndex(
            poolSize = 4,
            previousIndex = null,
            initialIndex = 1,
            random = Random(1),
        )
        assertEquals(1, picked)
    }
}
