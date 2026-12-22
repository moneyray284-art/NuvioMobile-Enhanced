package com.nuvio.app.features.debrid

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

class PremiumizeUsageRepositoryTest {

    private fun testStore(
        dailyStorage: String? = null,
        nowMs: () -> Long,
        timeZone: TimeZone = TimeZone.UTC,
        fetchAccountInfo: suspend (String) -> DebridApiResponse<PremiumizeAccountInfoDto> = {
            DebridApiResponse(
                status = 200,
                body = PremiumizeAccountInfoDto(
                    status = "success",
                    customerId = "12345",
                    premiumUntil = (nowMs() / 1000L) + 10L * 86_400L,
                    limitUsed = 0.25,
                    boosterPoints = 50,
                ),
                rawBody = "",
            )
        },
    ): Pair<PremiumizeUsageStore, MutableMap<String, String>> {
        val saved = mutableMapOf<String, String>()
        if (dailyStorage != null) {
            saved["daily"] = dailyStorage
        }
        val store = PremiumizeUsageStore(
            loadDailyBytes = { saved["daily"] },
            saveDailyBytes = { saved["daily"] = it },
            fetchAccountInfo = fetchAccountInfo,
            nowMs = nowMs,
            timeZone = { timeZone },
        )
        return store to saved
    }

    @Test
    fun `calendar month usage keys start on the first and include today`() {
        assertEquals(
            listOf("2026-03-03", "2026-03-02", "2026-03-01"),
            premiumizeCalendarMonthUsageKeys(LocalDate(2026, 3, 3)),
        )
    }

    @Test
    fun `calendar month usage keys on the first exclude previous month`() {
        assertEquals(
            listOf("2026-03-01"),
            premiumizeCalendarMonthUsageKeys(LocalDate(2026, 3, 1)),
        )
    }

    @Test
    fun `calendar month usage keys handle 31-day months and leap years`() {
        val marchKeys = premiumizeCalendarMonthUsageKeys(LocalDate(2026, 3, 31))
        assertEquals(31, marchKeys.size)
        assertEquals("2026-03-31", marchKeys.first())
        assertEquals("2026-03-01", marchKeys.last())

        val nonLeapFeb = premiumizeCalendarMonthUsageKeys(LocalDate(2026, 2, 28))
        assertEquals(28, nonLeapFeb.size)
        assertEquals("2026-02-01", nonLeapFeb.last())

        val leapFeb = premiumizeCalendarMonthUsageKeys(LocalDate(2024, 2, 29))
        assertEquals(29, leapFeb.size)
        assertEquals("2024-02-01", leapFeb.last())
    }

    @Test
    fun `store excludes previous month stored history and uses local timezone`() = runTest {
        // 2026-03-02T01:00:00Z is 2026-03-01 20:00 in America/New_York (UTC-5)
        var currentNowMs = Instant.parse("2026-03-02T01:00:00Z").toEpochMilliseconds()
        val (store, _) = testStore(
            dailyStorage = """{"2026-02-28":900,"2026-03-01":300,"2026-03-02":500}""",
            nowMs = { currentNowMs },
            timeZone = TimeZone.of("America/New_York"),
        )

        store.ensureLoaded()
        assertEquals(300L, store.uiState.value.todayDownloadedBytes)
        assertEquals(300L, store.uiState.value.monthlyDownloadedBytes)

        // Advance into local 2026-03-02 (2026-03-02T12:00:00Z) and record playback
        currentNowMs = Instant.parse("2026-03-02T12:00:00Z").toEpochMilliseconds()
        store.recordStreamedBytes(150L)

        assertEquals(650L, store.uiState.value.todayDownloadedBytes)
        assertEquals(950L, store.uiState.value.monthlyDownloadedBytes)
    }

    @Test
    fun `store updates today and monthly totals across midnight even when refresh is throttled`() = runTest {
        var currentNowMs = Instant.parse("2026-03-31T23:59:45Z").toEpochMilliseconds()
        var fetchCount = 0
        val (store, _) = testStore(
            dailyStorage = """{"2026-03-01":100,"2026-03-31":250}""",
            nowMs = { currentNowMs },
            timeZone = TimeZone.UTC,
            fetchAccountInfo = {
                fetchCount += 1
                DebridApiResponse(
                    status = 200,
                    body = PremiumizeAccountInfoDto(status = "success", customerId = "123", limitUsed = 0.1),
                    rawBody = "",
                )
            },
        )

        store.refresh("pm-key")
        assertEquals(1, fetchCount)
        assertEquals(250L, store.uiState.value.todayDownloadedBytes)
        assertEquals(350L, store.uiState.value.monthlyDownloadedBytes)

        // 30 seconds later, local date rolled over to 2026-04-01 (still within 60s throttle)
        currentNowMs = Instant.parse("2026-04-01T00:00:15Z").toEpochMilliseconds()
        store.ensureLoaded()
        assertEquals(0L, store.uiState.value.todayDownloadedBytes)
        assertEquals(0L, store.uiState.value.monthlyDownloadedBytes)

        store.refresh("pm-key")
        assertEquals(1, fetchCount)
        assertEquals(0L, store.uiState.value.todayDownloadedBytes)
        assertEquals(0L, store.uiState.value.monthlyDownloadedBytes)
    }

    @Test
    fun `default ui state is initial empty state`() {
        val state = PremiumizeUsageUiState()
        assertFalse(state.isLoading)
        assertEquals(null, state.customerId)
        assertFalse(state.isActive)
        assertFalse(state.isPremium)
        assertFalse(state.isExpired)
        assertEquals(null, state.premiumUntilEpochMs)
        assertEquals(null, state.daysLeft)
        assertEquals(null, state.limitUsed)
        assertEquals(0, state.pointsUsed)
        assertEquals(1000, state.pointsRemaining)
        assertEquals(0, state.boosterPoints)
        assertEquals(0L, state.todayDownloadedBytes)
        assertEquals(0L, state.monthlyDownloadedBytes)
        assertFalse(state.loadFailed)
    }

    @Test
    fun `points calculation handles bounds correctly`() {
        // limit 0.0 -> 0 used, 1000 left
        val zeroLimit = 0.0.coerceIn(0.0, 1.0)
        assertEquals(0, (zeroLimit * 1000.0).toInt())
        assertEquals(1000, 1000 - (zeroLimit * 1000.0).toInt())

        // limit 0.154 -> 154 used, 846 left
        val midLimit = 0.154.coerceIn(0.0, 1.0)
        val midPointsUsed = kotlin.math.round((midLimit * 1000.0)).toInt()
        assertEquals(154, midPointsUsed)
        assertEquals(846, 1000 - midPointsUsed)

        // limit 1.0 -> 1000 used, 0 left
        val fullLimit = 1.0.coerceIn(0.0, 1.0)
        val fullPointsUsed = kotlin.math.round((fullLimit * 1000.0)).toInt()
        assertEquals(1000, fullPointsUsed)
        assertEquals(0, 1000 - fullPointsUsed)

        // clamped beyond 1.0 -> clamped to 1.0
        val overLimit = 1.5.coerceIn(0.0, 1.0)
        val overPointsUsed = kotlin.math.round((overLimit * 1000.0)).toInt()
        assertEquals(1000, overPointsUsed)
        assertEquals(0, 1000 - overPointsUsed)
    }

    @Test
    fun `fair-use progress percentage and color thresholds`() {
        fun colorThreshold(fraction: Float): String = when {
            fraction >= 0.90f -> "danger"
            fraction >= 0.75f -> "warning"
            else -> "accent"
        }

        assertEquals("accent", colorThreshold(0.0f))
        assertEquals("accent", colorThreshold(0.74f))
        assertEquals("warning", colorThreshold(0.75f))
        assertEquals("warning", colorThreshold(0.89f))
        assertEquals("danger", colorThreshold(0.90f))
        assertEquals("danger", colorThreshold(1.0f))
    }

    @Test
    fun `round renewal timer color thresholds`() {
        fun timerColor(daysLeft: Long?): String = when {
            daysLeft == null || daysLeft <= 0L -> "muted"
            daysLeft <= 7L -> "danger"
            daysLeft <= 30L -> "warning"
            else -> "accent"
        }

        assertEquals("muted", timerColor(null))
        assertEquals("muted", timerColor(0L))
        assertEquals("muted", timerColor(-5L))
        assertEquals("danger", timerColor(1L))
        assertEquals("danger", timerColor(7L))
        assertEquals("warning", timerColor(8L))
        assertEquals("warning", timerColor(30L))
        assertEquals("accent", timerColor(31L))
        assertEquals("accent", timerColor(365L))
    }

    @Test
    fun `account counts as loaded only after a successful answer`() = runTest {
        var succeed = false
        val (store, _) = testStore(
            nowMs = { Instant.parse("2026-03-02T01:00:00Z").toEpochMilliseconds() },
            fetchAccountInfo = {
                DebridApiResponse(
                    status = if (succeed) 200 else 503,
                    body = if (succeed) PremiumizeAccountInfoDto(status = "success", customerId = "12345") else null,
                    rawBody = "",
                )
            },
        )

        store.ensureLoaded()
        assertFalse(store.uiState.value.accountLoaded)

        store.refresh("key", force = true)
        assertTrue(store.uiState.value.loadFailed)
        assertFalse(store.uiState.value.accountLoaded)

        succeed = true
        store.refresh("key", force = true)
        assertTrue(store.uiState.value.accountLoaded)
        assertFalse(store.uiState.value.isPremium)

        succeed = false
        store.refresh("key", force = true)
        assertTrue(store.uiState.value.accountLoaded)

        store.refresh("other key", force = true)
        assertFalse(store.uiState.value.accountLoaded)
    }
}
