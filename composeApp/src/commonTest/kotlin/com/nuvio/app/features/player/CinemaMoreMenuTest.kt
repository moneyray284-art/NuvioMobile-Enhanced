package com.nuvio.app.features.player

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CinemaMoreMenuTest {
    @Test
    fun `list overflow buttons exclude inline docked controls and keep order`() {
        val overflow = listOf(
            PlayerToolbarButton.RESIZE,
            PlayerToolbarButton.VIDEO_SETTINGS,
            PlayerToolbarButton.SPEED,
            PlayerToolbarButton.AUDIO,
            PlayerToolbarButton.PLAYBACK_INFO,
            PlayerToolbarButton.CHAPTERS,
        )

        assertEquals(
            listOf(
                PlayerToolbarButton.VIDEO_SETTINGS,
                PlayerToolbarButton.AUDIO,
                PlayerToolbarButton.PLAYBACK_INFO,
                PlayerToolbarButton.CHAPTERS,
            ),
            cinemaListOverflowButtons(overflow),
        )
    }

    @Test
    fun `chevron visibility distinguishes subpanels from direct and info actions`() {
        assertTrue(PlayerToolbarButton.VIDEO_SETTINGS.opensCinemaSubPanel())
        assertTrue(PlayerToolbarButton.AUDIO.opensCinemaSubPanel())
        assertTrue(PlayerToolbarButton.SUBTITLES.opensCinemaSubPanel())
        assertTrue(PlayerToolbarButton.CHAPTERS.opensCinemaSubPanel())
        assertTrue(PlayerToolbarButton.QUALITY.opensCinemaSubPanel())
        assertTrue(PlayerToolbarButton.SLEEP_TIMER.opensCinemaSubPanel())

        assertFalse(PlayerToolbarButton.PLAYBACK_INFO.opensCinemaSubPanel())
        assertFalse(PlayerToolbarButton.NEXT_EPISODE.opensCinemaSubPanel())
        assertFalse(PlayerToolbarButton.EXTERNAL_PLAYER.opensCinemaSubPanel())
        assertFalse(PlayerToolbarButton.SUBMIT_INTRO.opensCinemaSubPanel())
    }

    @Test
    fun `next cinema menu speed cycles presets and wraps back to 0_75x`() {
        assertEquals(1f, nextCinemaMenuSpeed(0.75f))
        assertEquals(1.25f, nextCinemaMenuSpeed(1f))
        assertEquals(1.5f, nextCinemaMenuSpeed(1.25f))
        assertEquals(2f, nextCinemaMenuSpeed(1.5f))
        assertEquals(0.75f, nextCinemaMenuSpeed(2f))
        assertEquals(0.75f, nextCinemaMenuSpeed(0.5f))
    }

    @Test
    fun `next cinema resize mode cycles Fit to Fill to Zoom and wraps`() {
        assertEquals(PlayerResizeMode.Fill, nextCinemaResizeMode(PlayerResizeMode.Fit))
        assertEquals(PlayerResizeMode.Zoom, nextCinemaResizeMode(PlayerResizeMode.Fill))
        assertEquals(PlayerResizeMode.Fit, nextCinemaResizeMode(PlayerResizeMode.Zoom))
    }

    @Test
    fun `chapter and playback info subtitles format live state`() {
        val chapters = listOf(
            PlayerChapter(startMs = 10_000L, title = "Intro"),
            PlayerChapter(startMs = 60_000L, title = "Act 1"),
            PlayerChapter(startMs = 180_000L, title = "Act 2"),
        )
        assertNull(cinemaChapterSubtitle(emptyList(), 0L))
        assertEquals("3", cinemaChapterSubtitle(chapters, 1_000L))
        assertEquals("2 / 3", cinemaChapterSubtitle(chapters, 75_000L))

        assertNull(cinemaPlaybackInfoSubtitle(PlayerPlaybackSnapshot(videoWidth = 0, videoHeight = 0)))
        assertEquals(
            "1920×1080",
            cinemaPlaybackInfoSubtitle(PlayerPlaybackSnapshot(videoWidth = 1920, videoHeight = 1080)),
        )
    }

    @Test
    fun `cinema more menu lift clears button row gap and timeline`() {
        val timelineTopOffsetFromMoreBottom = 44.dp + 9.dp + 28.dp
        assertTrue(CinemaMoreMenuLift > timelineTopOffsetFromMoreBottom)
    }
}
