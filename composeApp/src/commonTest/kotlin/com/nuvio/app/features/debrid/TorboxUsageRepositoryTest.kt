package com.nuvio.app.features.debrid

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonElement

class TorboxUsageRepositoryTest {

    private fun okEnvelope(json: String): DebridApiResponse<TorboxEnvelopeDto<JsonElement>> =
        DebridApiResponse(
            status = 200,
            body = TorboxEnvelopeDto(
                success = true,
                data = DebridApiJson.json.parseToJsonElement(json),
            ),
            rawBody = json,
        )

    private fun createStore(
        saved: MutableMap<String, String> = mutableMapOf(),
        nowMs: () -> Long,
        timeZone: TimeZone = TimeZone.UTC,
        userJson: () -> String = { """{"email":"user@example.com","plan":1,"is_subscribed":true}""" },
        statsJson: () -> String,
    ): TorboxUsageStore = TorboxUsageStore(
        loadDailyBytes = { saved["daily"] },
        saveDailyBytes = { saved["daily"] = it },
        loadRemoteSnapshot = { saved["remote"] },
        saveRemoteSnapshot = { saved["remote"] = it },
        fetchUser = { okEnvelope(userJson()) },
        fetchUserStats = { okEnvelope(statsJson()) },
        nowMs = nowMs,
        timeZone = { timeZone },
    )

    @Test
    fun `parseTorboxBandwidthBytes sums documented component fields and preserves utc-midnight bucket dates`() {
        val data = DebridApiJson.json.parseToJsonElement(
            """
            {
              "general": { "total_data_downloaded": 999999 },
              "bandwidth_usage": [
                {
                  "time_group": "2026-12-01T00:00:00Z",
                  "cdn": 1000,
                  "webdav": 250,
                  "zips": 50,
                  "uncached_torrents": 200
                },
                {
                  "time_group": "2026-12-02 00:00:00",
                  "cdn": 500
                },
                {
                  "time_group": "2026-12-03",
                  "cdn": 300
                }
              ]
            }
            """.trimIndent(),
        )

        val nyZone = TimeZone.of("America/New_York")
        val parsed = parseTorboxBandwidthBytes(data, nyZone)

        assertEquals(
            mapOf(
                "2026-12-01" to 1500L,
                "2026-12-02" to 500L,
                "2026-12-03" to 300L,
            ),
            parsed,
        )
    }

    @Test
    fun `parseTorboxBandwidthBytes converts non-midnight timestamps and preserves nested dateKey without leaking metadata primitives`() {
        val data = DebridApiJson.json.parseToJsonElement(
            """
            {
              "bandwidth": [
                {
                  "time": "2026-12-02T01:30:00Z",
                  "downloaded": 400
                },
                {
                  "time_group": "2026-12-03",
                  "user_id": 99999,
                  "details": {
                    "cdn": 600,
                    "webdav": 100
                  }
                }
              ]
            }
            """.trimIndent(),
        )

        val nyParsed = parseTorboxBandwidthBytes(data, TimeZone.of("America/New_York"))
        assertEquals(
            mapOf(
                "2026-12-01" to 400L,
                "2026-12-03" to 700L,
            ),
            nyParsed,
        )

        val tokyoParsed = parseTorboxBandwidthBytes(data, TimeZone.of("Asia/Tokyo"))
        assertEquals(
            mapOf(
                "2026-12-02" to 400L,
                "2026-12-03" to 700L,
            ),
            tokyoParsed,
        )
    }

    @Test
    fun `store excludes previous month and reconciles remote baseline with local playback`() = runTest {
        var currentNowMs = Instant.parse("2026-03-03T12:00:00Z").toEpochMilliseconds()
        val saved = mutableMapOf(
            "daily" to """{"2026-02-28":5000,"2026-03-01":100,"2026-03-03":200}""",
        )
        val store = createStore(
            saved = saved,
            nowMs = { currentNowMs },
            statsJson = {
                """
                {
                  "bandwidth_usage": [
                    {"time_group":"2026-02-28","cdn":9000},
                    {"time_group":"2026-03-01","cdn":400},
                    {"time_group":"2026-03-02","cdn":250},
                    {"time_group":"2026-03-03","cdn":200}
                  ]
                }
                """.trimIndent()
            },
        )

        store.ensureLoaded()
        assertEquals(200L, store.uiState.value.todayDownloadedBytes)
        assertEquals(300L, store.uiState.value.monthlyDownloadedBytes)

        store.refresh("tb-key-1")
        // Mar 1: max(400, 100) = 400; Mar 2: 250; Mar 3: max(200, 200) = 200 -> total 850 (Feb 28 excluded)
        assertEquals(200L, store.uiState.value.todayDownloadedBytes)
        assertEquals(850L, store.uiState.value.monthlyDownloadedBytes)

        // Streaming 75 more bytes today adds strictly to the delta since the snapshot
        store.recordStreamedBytes(75L)
        assertEquals(275L, store.uiState.value.todayDownloadedBytes)
        assertEquals(925L, store.uiState.value.monthlyDownloadedBytes)
    }

    @Test
    fun `store preserves day 1 of 31-day month across restarts when API returns 30 days and isolates api keys`() = runTest {
        val saved = mutableMapOf(
            "daily" to """{"2026-03-01":100,"2026-03-31":50}""",
        )

        // Mid-month refresh captures Mar 1 remote usage of 1000 bytes (while local on Mar 1 was 100)
        var currentNowMs = Instant.parse("2026-03-10T12:00:00Z").toEpochMilliseconds()
        val midMonthStore = createStore(
            saved = saved,
            nowMs = { currentNowMs },
            statsJson = {
                """
                {
                  "bandwidth_usage": [
                    {"time_group":"2026-03-01","cdn":1000},
                    {"time_group":"2026-03-10","cdn":300}
                  ]
                }
                """.trimIndent()
            },
        )
        midMonthStore.refresh("tb-account-a")
        assertEquals(1300L, midMonthStore.uiState.value.monthlyDownloadedBytes)

        // Simulate extra local playback recorded on Mar 1 before the app restarted (total local Mar 1 = 150)
        saved["daily"] = """{"2026-03-01":150,"2026-03-31":50}"""

        // New session on Mar 31: TorBox 30-day API returns Mar 2..Mar 31 only (Mar 1 dropped from API response)
        currentNowMs = Instant.parse("2026-03-31T12:00:00Z").toEpochMilliseconds()
        var endOfMonthStats = """
            {
              "bandwidth_usage": [
                {"time_group":"2026-03-10","cdn":300},
                {"time_group":"2026-03-31","cdn":500}
              ]
            }
        """.trimIndent()
        val endMonthStore = createStore(
            saved = saved,
            nowMs = { currentNowMs },
            statsJson = { endOfMonthStats },
        )
        // Cold start loads persisted snapshot before refresh without double-counting local Mar 1 bytes
        endMonthStore.ensureLoaded()
        // Mar 1: max(1000, 100) + (150 - 100) = 1050; Mar 10: 300; Mar 31: 50 -> 1400
        assertEquals(1400L, endMonthStore.uiState.value.monthlyDownloadedBytes)

        // Even after Mar 31 API refresh omits Mar 1, persisted Mar 1 remote usage (1050) stays intact
        endMonthStore.refresh("tb-account-a")
        assertEquals(500L, endMonthStore.uiState.value.todayDownloadedBytes)
        // Mar 1: 1050 + Mar 10: 300 + Mar 31: 500 = 1850
        assertEquals(1850L, endMonthStore.uiState.value.monthlyDownloadedBytes)

        // Switching to a different API key discards the previous account's remote stats
        endOfMonthStats = """{"bandwidth_usage":[{"time_group":"2026-03-31","cdn":500}]}"""
        endMonthStore.refresh("tb-account-b")
        // Mar 1 local only (150) + Mar 31 remote (500) = 650 (no 1000 or 300 from account A)
        assertEquals(650L, endMonthStore.uiState.value.monthlyDownloadedBytes)
    }

    @Test
    fun `store resets today and monthly totals across midnight even when refresh is throttled`() = runTest {
        var currentNowMs = Instant.parse("2026-03-31T23:59:50Z").toEpochMilliseconds()
        val saved = mutableMapOf(
            "daily" to """{"2026-03-01":100,"2026-03-31":250}""",
        )
        val store = createStore(
            saved = saved,
            nowMs = { currentNowMs },
            statsJson = { """{"bandwidth_usage":[{"time_group":"2026-03-31","cdn":250}]}""" },
        )

        store.refresh("tb-key")
        assertEquals(250L, store.uiState.value.todayDownloadedBytes)
        assertEquals(350L, store.uiState.value.monthlyDownloadedBytes)

        currentNowMs = Instant.parse("2026-04-01T00:00:10Z").toEpochMilliseconds()
        store.ensureLoaded()
        assertEquals(0L, store.uiState.value.todayDownloadedBytes)
        assertEquals(0L, store.uiState.value.monthlyDownloadedBytes)

        store.refresh("tb-key")
        assertEquals(0L, store.uiState.value.todayDownloadedBytes)
        assertEquals(0L, store.uiState.value.monthlyDownloadedBytes)
    }
}
