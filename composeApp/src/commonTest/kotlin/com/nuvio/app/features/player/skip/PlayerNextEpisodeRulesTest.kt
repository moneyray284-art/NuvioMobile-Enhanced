package com.nuvio.app.features.player.skip

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerNextEpisodeRulesTest {
    private fun outro(startSec: Double, endSec: Double) =
        SkipInterval(startTime = startSec, endTime = endSec, type = "outro", provider = "introdb")

    @Test
    fun postCreditsSkipStartsAtTheOutroFollowedByAnExplicitScene() {
        val intervals = listOf(
            outro(startSec = 2_400.0, endSec = 2_520.0),
            SkipInterval(startTime = 2_525.0, endTime = 2_580.0, type = "post-credits", provider = "introdb"),
        )
        assertEquals(2_400_000L, PlayerNextEpisodeRules.postCreditsSkipStartMs(intervals, 2_600_000L))
    }

    @Test
    fun postCreditsSkipStartsAtTheOutroFollowedByALongTail() {
        val intervals = listOf(outro(startSec = 2_400.0, endSec = 2_520.0))
        assertEquals(2_400_000L, PlayerNextEpisodeRules.postCreditsSkipStartMs(intervals, 2_600_000L))
    }

    @Test
    fun noPostCreditsSkipWhenTheOutroEndsAtTheFileEnd() {
        val intervals = listOf(outro(startSec = 2_400.0, endSec = 2_598.0))
        assertNull(PlayerNextEpisodeRules.postCreditsSkipStartMs(intervals, 2_600_000L))
    }

    @Test
    fun noPostCreditsSkipWithoutCreditsIntervals() {
        val intervals = listOf(
            SkipInterval(startTime = 60.0, endTime = 150.0, type = "intro", provider = "introdb"),
        )
        assertNull(PlayerNextEpisodeRules.postCreditsSkipStartMs(intervals, 2_600_000L))
    }
    private val outroAfterFileEnd = listOf(outro(startSec = 2_506.0, endSec = 2_531.0))

    private fun shouldShowWithOutro(
        positionMs: Long,
        durationMs: Long,
        mode: NextEpisodeThresholdMode = NextEpisodeThresholdMode.MINUTES_BEFORE_END,
    ) = PlayerNextEpisodeRules.shouldShowNextEpisodeCard(
        positionMs = positionMs,
        durationMs = durationMs,
        skipIntervals = outroAfterFileEnd,
        thresholdMode = mode,
        thresholdPercent = 99f,
        thresholdMinutesBeforeEnd = 1f,
    )

    @Test
    fun anOutroStartingAfterTheEndOfTheFileFallsBackToThePercentageThreshold() {
        val mode = NextEpisodeThresholdMode.PERCENTAGE
        assertFalse(shouldShowWithOutro(positionMs = 2_403_000L, durationMs = 2_428_000L, mode = mode))
        assertTrue(shouldShowWithOutro(positionMs = 2_404_000L, durationMs = 2_428_000L, mode = mode))
    }

    @Test
    fun anOutroStartingAfterTheEndOfTheFileFallsBackToTheMinutesThreshold() {
        assertFalse(shouldShowWithOutro(positionMs = 2_367_000L, durationMs = 2_428_000L))
        assertTrue(shouldShowWithOutro(positionMs = 2_368_000L, durationMs = 2_428_000L))
    }

    @Test
    fun anOutroEndingNearTheFileEndStillFiresAtTheOutroStart() {
        assertFalse(shouldShowWithOutro(positionMs = 2_505_000L, durationMs = 2_533_000L))
        assertTrue(shouldShowWithOutro(positionMs = 2_506_000L, durationMs = 2_533_000L))
    }

    private val shortTailOutro = outro(startSec = 2_524.0, endSec = 2_563.0)

    private fun cardAt(
        positionMs: Long,
        mode: NextEpisodeThresholdMode,
        skipIntervals: List<SkipInterval> = listOf(shortTailOutro),
    ) = PlayerNextEpisodeRules.shouldShowNextEpisodeCard(
        positionMs = positionMs,
        durationMs = 2_574_000L,
        skipIntervals = skipIntervals,
        thresholdMode = mode,
        thresholdPercent = 99f,
        thresholdMinutesBeforeEnd = 1f,
    )

    @Test
    fun aShortHeuristicTailShowsTheCardOnceTheOutroEnds() {
        for (mode in NextEpisodeThresholdMode.entries) {
            assertFalse(cardAt(2_562_999L, mode))
            assertTrue(cardAt(2_563_000L, mode))
            assertTrue(cardAt(2_574_000L, mode))
        }
    }

    @Test
    fun aLongHeuristicTailShowsTheCardAtTheThreshold() {
        val intervals = listOf(outro(startSec = 2_400.0, endSec = 2_420.0))
        val mode = NextEpisodeThresholdMode.MINUTES_BEFORE_END
        assertFalse(cardAt(2_513_999L, mode, intervals))
        assertTrue(cardAt(2_514_000L, mode, intervals))
    }

    @Test
    fun anExplicitPostCreditsSceneStillHoldsTheCardUntilTheSceneEnds() {
        val scene = SkipInterval(startTime = 2_563.0, endTime = 2_571.0, type = "post-credits", provider = "introdb")
        for (mode in NextEpisodeThresholdMode.entries) {
            assertFalse(cardAt(2_570_999L, mode, listOf(shortTailOutro, scene)))
            assertTrue(cardAt(2_571_000L, mode, listOf(shortTailOutro, scene)))
        }
    }

    @Test
    fun seriesCreditsPipTriggersImmediatelyAtVerifiedOutro() {
        val intervals = listOf(outro(startSec = 2_400.0, endSec = 2_598.0))
        assertFalse(
            PlayerNextEpisodeRules.shouldUseCreditsPipForSeries(
                positionMs = 2_399_000L,
                durationMs = 2_600_000L,
                isEnded = false,
                skipIntervals = intervals,
                thresholdMode = NextEpisodeThresholdMode.MINUTES_BEFORE_END,
                thresholdPercent = 99f,
                thresholdMinutesBeforeEnd = 1f,
            ),
        )
        assertTrue(
            PlayerNextEpisodeRules.shouldUseCreditsPipForSeries(
                positionMs = 2_400_000L,
                durationMs = 2_600_000L,
                isEnded = false,
                skipIntervals = intervals,
                thresholdMode = NextEpisodeThresholdMode.MINUTES_BEFORE_END,
                thresholdPercent = 99f,
                thresholdMinutesBeforeEnd = 1f,
            ),
        )
    }

    @Test
    fun seriesCreditsPipWaitsUntilPostCreditsFinishes() {
        val intervals = listOf(
            outro(startSec = 2_400.0, endSec = 2_520.0),
            SkipInterval(startTime = 2_525.0, endTime = 2_580.0, type = "post-credits", provider = "introdb"),
        )
        assertFalse(
            PlayerNextEpisodeRules.shouldUseCreditsPipForSeries(
                positionMs = 2_450_000L,
                durationMs = 2_600_000L,
                isEnded = false,
                skipIntervals = intervals,
                thresholdMode = NextEpisodeThresholdMode.MINUTES_BEFORE_END,
                thresholdPercent = 99f,
                thresholdMinutesBeforeEnd = 1f,
            ),
        )
        assertFalse(
            PlayerNextEpisodeRules.shouldUseCreditsPipForSeries(
                positionMs = 2_550_000L,
                durationMs = 2_600_000L,
                isEnded = false,
                skipIntervals = intervals,
                thresholdMode = NextEpisodeThresholdMode.MINUTES_BEFORE_END,
                thresholdPercent = 99f,
                thresholdMinutesBeforeEnd = 1f,
            ),
        )
        assertTrue(
            PlayerNextEpisodeRules.shouldUseCreditsPipForSeries(
                positionMs = 2_580_000L,
                durationMs = 2_600_000L,
                isEnded = false,
                skipIntervals = intervals,
                thresholdMode = NextEpisodeThresholdMode.MINUTES_BEFORE_END,
                thresholdPercent = 99f,
                thresholdMinutesBeforeEnd = 1f,
            ),
        )
    }

    @Test
    fun seriesCreditsPipWithoutOutroFollowsUserThresholdOrEnded() {
        assertFalse(
            PlayerNextEpisodeRules.shouldUseCreditsPipForSeries(
                positionMs = 2_539_000L,
                durationMs = 2_600_000L,
                isEnded = false,
                skipIntervals = emptyList(),
                thresholdMode = NextEpisodeThresholdMode.MINUTES_BEFORE_END,
                thresholdPercent = 99f,
                thresholdMinutesBeforeEnd = 1f,
            ),
        )
        assertTrue(
            PlayerNextEpisodeRules.shouldUseCreditsPipForSeries(
                positionMs = 2_540_000L,
                durationMs = 2_600_000L,
                isEnded = false,
                skipIntervals = emptyList(),
                thresholdMode = NextEpisodeThresholdMode.MINUTES_BEFORE_END,
                thresholdPercent = 99f,
                thresholdMinutesBeforeEnd = 1f,
            ),
        )
        assertFalse(
            PlayerNextEpisodeRules.shouldUseCreditsPipForSeries(
                positionMs = 2_547_000L,
                durationMs = 2_600_000L,
                isEnded = false,
                skipIntervals = emptyList(),
                thresholdMode = NextEpisodeThresholdMode.PERCENTAGE,
                thresholdPercent = 98f,
                thresholdMinutesBeforeEnd = 1f,
            ),
        )
        assertTrue(
            PlayerNextEpisodeRules.shouldUseCreditsPipForSeries(
                positionMs = 2_548_000L,
                durationMs = 2_600_000L,
                isEnded = false,
                skipIntervals = emptyList(),
                thresholdMode = NextEpisodeThresholdMode.PERCENTAGE,
                thresholdPercent = 98f,
                thresholdMinutesBeforeEnd = 1f,
            ),
        )
        assertTrue(
            PlayerNextEpisodeRules.shouldUseCreditsPipForSeries(
                positionMs = 1_000L,
                durationMs = 2_600_000L,
                isEnded = true,
                skipIntervals = emptyList(),
                thresholdMode = NextEpisodeThresholdMode.MINUTES_BEFORE_END,
                thresholdPercent = 99f,
                thresholdMinutesBeforeEnd = 1f,
            ),
        )
    }

    @Test
    fun movieCreditsPipTriggersAtMovieCreditsAndRespectsPostCredits() {
        val creditsOnly = listOf(
            SkipInterval(startTime = 6_800.0, endTime = 7_198.0, type = "movie-credits", provider = "introdb"),
        )
        assertFalse(
            PlayerNextEpisodeRules.shouldUseCreditsPipForMovie(
                positionMs = 6_799_000L,
                durationMs = 7_200_000L,
                isEnded = false,
                skipIntervals = creditsOnly,
            ),
        )
        assertTrue(
            PlayerNextEpisodeRules.shouldUseCreditsPipForMovie(
                positionMs = 6_800_000L,
                durationMs = 7_200_000L,
                isEnded = false,
                skipIntervals = creditsOnly,
            ),
        )

        val withPostCredits = listOf(
            SkipInterval(startTime = 6_800.0, endTime = 7_050.0, type = "movie-credits", provider = "introdb"),
            SkipInterval(startTime = 7_060.0, endTime = 7_150.0, type = "post-credits", provider = "introdb"),
        )
        assertFalse(
            PlayerNextEpisodeRules.shouldUseCreditsPipForMovie(
                positionMs = 7_100_000L,
                durationMs = 7_200_000L,
                isEnded = false,
                skipIntervals = withPostCredits,
            ),
        )
        assertTrue(
            PlayerNextEpisodeRules.shouldUseCreditsPipForMovie(
                positionMs = 7_150_000L,
                durationMs = 7_200_000L,
                isEnded = false,
                skipIntervals = withPostCredits,
            ),
        )
    }

    @Test
    fun movieCreditsPipWithoutCreditsTriggersInFinal30Seconds() {
        assertFalse(
            PlayerNextEpisodeRules.shouldUseCreditsPipForMovie(
                positionMs = 7_100_000L,
                durationMs = 7_200_000L,
                isEnded = false,
                skipIntervals = emptyList(),
            ),
        )
        assertTrue(
            PlayerNextEpisodeRules.shouldUseCreditsPipForMovie(
                positionMs = 7_170_000L,
                durationMs = 7_200_000L,
                isEnded = false,
                skipIntervals = emptyList(),
            ),
        )
    }

    @Test
    fun movieCreditsPipIgnoresShortTailAfterVerifiedCreditsButRespectsLongTail() {
        val shortTailCredits = listOf(
            SkipInterval(startTime = 6_800.0, endTime = 7_188.0, type = "movie-credits", provider = "introdb"),
        )
        assertTrue(
            PlayerNextEpisodeRules.shouldUseCreditsPipForMovie(
                positionMs = 6_800_000L,
                durationMs = 7_200_000L,
                isEnded = false,
                skipIntervals = shortTailCredits,
            ),
        )

        val longTailCredits = listOf(
            SkipInterval(startTime = 6_800.0, endTime = 7_110.0, type = "movie-credits", provider = "introdb"),
        )
        assertFalse(
            PlayerNextEpisodeRules.shouldUseCreditsPipForMovie(
                positionMs = 6_850_000L,
                durationMs = 7_200_000L,
                isEnded = false,
                skipIntervals = longTailCredits,
            ),
        )
        assertTrue(
            PlayerNextEpisodeRules.shouldUseCreditsPipForMovie(
                positionMs = 7_170_000L,
                durationMs = 7_200_000L,
                isEnded = false,
                skipIntervals = longTailCredits,
            ),
        )
    }
}
