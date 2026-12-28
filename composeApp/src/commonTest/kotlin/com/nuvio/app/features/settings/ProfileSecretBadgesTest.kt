package com.nuvio.app.features.settings

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProfileSecretBadgesTest {
    private fun episode(number: Int, season: Int = 1, id: String = "tt1") =
        ProfileFinishedTitle(type = "series", id = id, finishedAtMs = number * 1_000L, season = season, episode = number)

    private fun movie(id: String) = ProfileFinishedTitle(type = "movie", id = id, finishedAtMs = 1_000L)

    @Test
    fun `a whole season in one day is one sitting`() {
        val finished = ((1..6).map { episode(it) } + episode(1, season = 2) + episode(1, id = "tt2") + movie("tt9"))
            .profileSeasonsToCheck()
        assertEquals(mapOf(Triple("series", "tt1", 1) to (1..6).toSet()), finished)
        assertTrue(isProfileOneSitting(finished = (1..6).toSet(), wholeSeason = (1..6).toSet()))
        // One is still missing, or still to come.
        assertFalse(isProfileOneSitting(finished = (1..6).toSet(), wholeSeason = (1..7).toSet()))
        // Too short to be a feat, or nothing is known about the season.
        assertFalse(isProfileOneSitting(finished = setOf(1, 2), wholeSeason = setOf(1, 2)))
        assertFalse(isProfileOneSitting(finished = (1..6).toSet(), wholeSeason = emptySet()))
    }

    @Test
    fun `specials are no season`() {
        assertTrue((1..6).map { episode(it, season = 0) }.profileSeasonsToCheck().isEmpty())
    }

    @Test
    fun `three movies from three decades are a time warp`() {
        assertEquals(emptyList(), listOf(movie("a"), movie("b"), episode(1)).profileMoviesToCheck())
        assertEquals(3, listOf(movie("a"), movie("b"), movie("c"), episode(1)).profileMoviesToCheck().size)
        assertTrue(isProfileTimeWarp(listOf("1994", "2003-05-01", "2021")))
        assertFalse(isProfileTimeWarp(listOf("1994", "1999", "2021", null)))
        assertFalse(isProfileTimeWarp(emptyList()))
    }

    @Test
    fun `every level has a color of its own and the last one that of the badge`() {
        val accent = Color(0xFF123456)
        ProfileMilestoneKind.entries.forEach { kind ->
            val colors = kind.levels.indices.map { index -> kind.levelColor(index, accent) }
            assertEquals(colors.size, colors.toSet().size, kind.name)
            assertEquals(kind.color(accent), colors.last(), kind.name)
        }
        // Whatever the number of levels, the one before the last looks the same.
        assertEquals(1, ProfileMilestoneKind.entries.map { it.levelColor(it.levels.lastIndex - 1, accent) }.toSet().size)
    }

    @Test
    fun `a badge has the color of the level it is on`() {
        fun colorAt(episodes: Int) = ProfileMilestone(ProfileMilestoneKind.Marathoner, episodes).tint(Color.White)
        assertEquals(colorAt(100), colorAt(249))
        assertEquals(5, listOf(25, 100, 250, 500, 1_000).map(::colorAt).toSet().size)
    }

    @Test
    fun `what was found and worn is kept`() {
        val record = ProfileWatchRecord(
            finishedLately = listOf(episode(1), movie("tt9")),
            secrets = setOf(ProfileSecretBadge.Sunrise, ProfileSecretBadge.TimeWarp),
            newSecrets = setOf(ProfileSecretBadge.TimeWarp),
            frame = ProfileAvatarFrame.Badge(ProfileMilestoneKind.Explorer),
            frameShape = ProfileFrameShape.Laurel,
        )
        assertEquals(record, decodeProfileWatchRecord(encodeProfileWatchRecord(record)))
        val rainbow = record.copy(frame = ProfileAvatarFrame.Secret)
        assertEquals(rainbow, decodeProfileWatchRecord(encodeProfileWatchRecord(rainbow)))
        // Saved before there were any of these, and one a later version may drop.
        assertEquals(ProfileWatchRecord(days = setOf(3L)), decodeProfileWatchRecord("""{"d":[3]}"""))
        assertEquals(ProfileWatchRecord(), decodeProfileWatchRecord("""{"s":["Gone"],"w":"Gone"}"""))
    }
}
