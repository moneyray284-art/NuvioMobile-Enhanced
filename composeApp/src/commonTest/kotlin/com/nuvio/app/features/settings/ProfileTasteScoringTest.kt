package com.nuvio.app.features.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProfileTasteScoringTest {
    private val now = 1_800_000_000_000L
    private val hour = 3_600_000L
    private val day = 24L * hour

    private fun title(
        key: String,
        vararg genres: String,
        hours: Double = 2.0,
        daysAgo: Long = 0L,
        finished: Boolean = false,
    ) = ProfileTasteTitle(
        key = key,
        genres = genres.toList(),
        watchedMs = (hours * hour).toLong(),
        lastWatchedEpochMs = now - daysAgo * day,
        finishedSeries = finished,
    )

    private fun score(vararg titles: ProfileTasteTitle) = buildProfileTasteGenres(titles.toList(), now)
    private fun List<ProfileTasteGenre>.share(label: String) = first { it.label == label }.share

    @Test
    fun `the shares add up to one`() {
        val genres = score(
            title("movie:1", "Crime", "Drama", "Thriller"),
            title("series:2", "Comedy", hours = 30.0, daysAgo = 400),
            title("movie:3", "Horror", daysAgo = 5_000),
        )
        assertEquals(1f, genres.map { it.share }.sum(), 0.001f)
    }

    @Test
    fun `drama does not win by being on everything`() {
        val genres = score(
            title("movie:1", "Drama", "Thriller"),
            title("movie:2", "Drama", "Thriller"),
            title("movie:3", "Drama", "Crime"),
        )
        assertEquals("Thriller", genres.first().label)
        assertTrue(genres.share("Drama") < genres.share("Thriller"))
    }

    @Test
    fun `a title that is only drama still counts fully`() {
        val genres = score(title("movie:1", "Drama"), title("movie:2", "Comedy"))
        assertEquals(genres.share("Comedy"), genres.share("Drama"), 0.001f)
    }

    @Test
    fun `drama is recognised in the language the details come in`() {
        val genres = score(title("movie:1", "Drame", "Policier"), title("movie:2", "Drame", "Comédie"))
        assertTrue(genres.share("Drame") < 0.5f)
    }

    @Test
    fun `a dropped series weighs less than one watched for hours`() {
        val genres = score(
            title("series:1", "Crime", hours = 40.0),
            title("series:2", "Romance", hours = 1.4),
        )
        assertTrue(genres.share("Crime") > 5 * genres.share("Romance"))
    }

    @Test
    fun `one very long series cannot drown everything else`() {
        val genres = score(
            title("series:1", "Animation", hours = 400.0),
            title("series:2", "Crime", hours = 10.0),
        )
        assertEquals(0.5f, genres.share("Animation"), 0.001f)
    }

    @Test
    fun `old titles fade but never disappear`() {
        val year = score(title("movie:1", "Crime"), title("movie:2", "Comedy", daysAgo = 365))
        assertEquals(1f / 3f, year.share("Comedy"), 0.001f)
        val ancient = score(title("movie:1", "Crime"), title("movie:2", "Comedy", daysAgo = 9_000))
        assertEquals(0.2f, ancient.share("Comedy"), 0.001f)
    }

    @Test
    fun `a series marked as finished counts without tracked episodes`() {
        val genres = score(
            title("series:1", "Mystery", hours = 0.0, finished = true),
            title("series:2", "Crime", hours = 8.0),
        )
        assertEquals(0.5f, genres.share("Mystery"), 0.001f)
    }

    @Test
    fun `every spelling of a genre is one genre`() {
        val genres = score(
            title("movie:1", "drama"),
            title("movie:2", "Drama"),
            title("movie:3", "science-fiction"),
            title("movie:4", "Sci-Fi & Fantasy"),
            title("movie:5", "film-noir"),
        )
        assertEquals(setOf("Drama", "Science Fiction", "Fantasy", "Film Noir"), genres.map { it.label }.toSet())
        assertEquals(listOf("Film-Noir"), listOf("Film-Noir", "film-noir").profileCleanGenres())
    }

    @Test
    fun `the title that shaped a genre most comes first`() {
        val genres = score(
            title("movie:old", "Crime", hours = 2.0, daysAgo = 700),
            title("movie:new", "Crime", hours = 2.0),
            title("series:long", "Crime", hours = 40.0, daysAgo = 10),
        )
        assertEquals(listOf("series:long", "movie:new", "movie:old"), genres.single().titleKeys)
    }

    @Test
    fun `nothing watched means no genres`() {
        assertEquals(emptyList(), score())
        assertEquals(emptyList(), score(title("movie:1")))
    }

    @Test
    fun `one movie saved under two ids is one title`() {
        val alias = profileTasteMovieNameAlias("Heat ", "1995-12-15")!!
        val keys = profileTasteCanonicalKeys(
            listOf(
                ProfileTasteIdentity("movie:tt0113277", setOf(alias)),
                ProfileTasteIdentity("movie:tmdb:949", setOf(profileTasteMovieNameAlias("heat", "1995")!!)),
                ProfileTasteIdentity("movie:tt1", setOf(profileTasteMovieNameAlias("Heat", "2013")!!)),
            ),
        )
        assertEquals(keys["movie:tt0113277"], keys["movie:tmdb:949"])
        assertNotEquals(keys["movie:tt0113277"], keys["movie:tt1"])
        assertNull(profileTasteMovieNameAlias("Heat", null))
    }

    @Test
    fun `ids are linked through a title that knows both`() {
        val keys = profileTasteCanonicalKeys(
            listOf(
                ProfileTasteIdentity("series:tmdb:1", emptySet()),
                ProfileTasteIdentity("series:tt9", emptySet()),
                ProfileTasteIdentity("series:trakt:4", profileTasteIdAliases("series", "trakt:4", "tt9", 1, 4)),
            ),
        )
        assertEquals(1, keys.values.toSet().size)
    }

    @Test
    fun `anime seasons that share an imdb id stay apart`() {
        assertEquals(emptySet(), profileTasteIdAliases("series", "kitsu:12", imdbId = "tt5"))
        assertEquals(setOf("movie:tt5"), profileTasteIdAliases("movie", "kitsu:12", imdbId = "tt5"))
    }

    @Test
    fun `an episode kept under two ids is timed once`() {
        val merged = mergeProfileTasteDurations(
            durationByActivityKey = mapOf(
                "series:tt9:1:1" to 40L,
                "series:tmdb:1:1:1" to 45L,
                "series:tmdb:1:1:2" to 50L,
                "movie:tt3:-1:-1" to 90L,
            ),
            canonicalKeys = mapOf("series:tt9" to "series:tt9", "series:tmdb:1" to "series:tt9"),
        )
        assertEquals(
            mapOf("series:tt9:1:1" to 45L, "series:tt9:1:2" to 50L, "movie:tt3:-1:-1" to 90L),
            merged,
        )
    }

    @Test
    fun `an episode kept under two ids is counted once`() {
        val keys = setOf("series:tt9:1:1", "series:tmdb:1:1:1", "series:tmdb:1:1:2", "movie:tt3:-1:-1")
        assertEquals(4, profileCanonicalActivityCount(keys, emptyMap()))
        assertEquals(
            3,
            profileCanonicalActivityCount(keys, mapOf("series:tt9" to "series:tt9", "series:tmdb:1" to "series:tt9")),
        )
    }

    @Test
    fun `episodes marked together were not watched one by one`() {
        assertEquals(
            setOf("series:tt1:1:3", "series:tt2:1:1", "movie:tt3:-1:-1"),
            listOf(
                "series:tt1:1:1" to 500L,
                "series:tt1:1:2" to 500L,
                "series:tt1:1:3" to 900L,
                "series:tt2:1:1" to 500L,
                "movie:tt3:-1:-1" to 500L,
            ).profileWatchedOneByOne().map { (key, _) -> key }.toSet(),
        )
    }

    @Test
    fun `genres are counted by their titles and drama does not lead`() {
        assertEquals(
            listOf("Crime" to 2, "Science Fiction" to 2, "Drama" to 3),
            profileGenreTitleCounts(
                listOf(
                    title("movie:1", "Crime", "Drama"),
                    title("movie:2", "Drama", "Crime", "sci-fi"),
                    title("movie:3", "Drama", "Science Fiction"),
                ),
            ),
        )
    }

    @Test
    fun `few titles are not repeated on a card`() {
        assertEquals(emptyList(), profileTastePosterRows(emptyList<Int>()))
        assertEquals(listOf(listOf(1, 2)), profileTastePosterRows(listOf(1, 2)))
        assertEquals(listOf(listOf(1, 2, 3), listOf(2, 3, 1)), profileTastePosterRows(listOf(1, 2, 3)))
        assertEquals(listOf(listOf(1, 2, 3), listOf(4, 5, 6)), profileTastePosterRows((1..9).toList()))
    }
}
