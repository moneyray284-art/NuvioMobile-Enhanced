package com.nuvio.app.features.debrid

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate

class TorboxUsageMonthTest {
    @Test
    fun `calendar month usage keys start on the first and include today`() {
        assertEquals(
            listOf("2026-03-03", "2026-03-02", "2026-03-01"),
            torboxCalendarMonthUsageKeys(LocalDate(2026, 3, 3)),
        )
    }

    @Test
    fun `calendar month usage keys on the first exclude previous month`() {
        assertEquals(
            listOf("2026-03-01"),
            torboxCalendarMonthUsageKeys(LocalDate(2026, 3, 1)),
        )
    }

    @Test
    fun `calendar month usage keys cover full 31-day month`() {
        val keys = torboxCalendarMonthUsageKeys(LocalDate(2026, 3, 31))
        assertEquals(31, keys.size)
        assertEquals("2026-03-31", keys.first())
        assertEquals("2026-03-01", keys.last())
    }

    @Test
    fun `calendar month usage keys handle february in non-leap and leap years`() {
        val nonLeap = torboxCalendarMonthUsageKeys(LocalDate(2026, 2, 28))
        assertEquals(28, nonLeap.size)
        assertEquals("2026-02-28", nonLeap.first())
        assertEquals("2026-02-01", nonLeap.last())

        val leap = torboxCalendarMonthUsageKeys(LocalDate(2024, 2, 29))
        assertEquals(29, leap.size)
        assertEquals("2024-02-29", leap.first())
        assertEquals("2024-02-01", leap.last())
    }

    @Test
    fun `calendar month usage keys handle year boundary on january first`() {
        assertEquals(
            listOf("2027-01-01"),
            torboxCalendarMonthUsageKeys(LocalDate(2027, 1, 1)),
        )
    }
}
