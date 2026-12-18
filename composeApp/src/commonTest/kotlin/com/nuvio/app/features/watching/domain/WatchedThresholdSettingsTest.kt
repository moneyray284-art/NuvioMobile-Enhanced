package com.nuvio.app.features.watching.domain

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WatchedThresholdSettingsTest {

    @AfterTest
    fun resetThresholds() {
        WatchedThresholdSettings.setMoviePercent(WatchedThresholdSettings.DEFAULT_PERCENT)
        WatchedThresholdSettings.setSeriesPercent(WatchedThresholdSettings.DEFAULT_PERCENT)
    }

    @Test
    fun `movie and series thresholds clamp to 80 through 99`() {
        WatchedThresholdSettings.setMoviePercent(50)
        assertEquals(WatchedThresholdSettings.MIN_PERCENT, WatchedThresholdSettings.currentMoviePercent())

        WatchedThresholdSettings.setMoviePercent(100)
        assertEquals(WatchedThresholdSettings.MAX_PERCENT, WatchedThresholdSettings.currentMoviePercent())

        WatchedThresholdSettings.setSeriesPercent(70)
        assertEquals(WatchedThresholdSettings.MIN_PERCENT, WatchedThresholdSettings.currentSeriesPercent())

        WatchedThresholdSettings.setSeriesPercent(120)
        assertEquals(WatchedThresholdSettings.MAX_PERCENT, WatchedThresholdSettings.currentSeriesPercent())
    }

    @Test
    fun `movie and series thresholds resolve independently`() {
        WatchedThresholdSettings.setMoviePercent(90)
        WatchedThresholdSettings.setSeriesPercent(98)

        assertEquals(90, WatchedThresholdSettings.currentPercent("movie"))
        assertEquals(98, WatchedThresholdSettings.currentPercent("series"))
        assertEquals(98, WatchedThresholdSettings.currentPercent("tv"))
        assertEquals(98, WatchedThresholdSettings.currentPercent("episode"))
        assertEquals(98, WatchedThresholdSettings.currentPercent("anime"))

        val durationMs = 1_000_000L
        val at94PercentMs = 940_000L
        val at98PercentMs = 980_000L

        assertTrue(
            isProgressComplete(
                positionMs = at94PercentMs,
                durationMs = durationMs,
                isEnded = false,
                contentType = "movie",
            ),
        )
        assertFalse(
            isProgressComplete(
                positionMs = at94PercentMs,
                durationMs = durationMs,
                isEnded = false,
                contentType = "series",
            ),
        )
        assertTrue(
            isProgressComplete(
                positionMs = at98PercentMs,
                durationMs = durationMs,
                isEnded = false,
                contentType = "series",
            ),
        )
    }
}
