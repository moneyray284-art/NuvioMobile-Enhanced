package com.nuvio.app.features.settings

import com.nuvio.app.features.home.HomeContinueWatchingRow
import com.nuvio.app.features.library.LibraryItem
import com.nuvio.app.features.library.LibraryUpcomingEpisode
import com.nuvio.app.features.tracking.TrackingListStatus
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watched.watchedItemKey
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.toContinueWatchingItem
import kotlin.test.Test
import kotlin.test.assertEquals

class ProfileContinueWatchingTest {
    private val hour = 3_600_000L
    private val day = 24L * hour
    private val now = 1_000L * day

    private fun episode(
        id: String,
        season: Int? = 1,
        episode: Int? = 1,
        at: Long = now - 10L * day,
        percent: Float = 12f,
        type: String = "series",
        title: String = "Title $id",
    ) = WatchProgressEntry(
        contentType = type, parentMetaId = id, parentMetaType = type, videoId = "$id:$season:$episode",
        title = title, seasonNumber = season, episodeNumber = episode, lastPositionMs = 300_000L,
        durationMs = 2_700_000L, lastUpdatedEpochMs = at, progressPercent = percent, isCompleted = percent >= 100f,
    )

    private fun movie(id: String, at: Long = now - 10L * day) = episode(id, null, null, at, type = "movie")

    private fun watched(id: String, at: Long, season: Int? = null, episode: Int? = null, type: String = "series") =
        WatchedItem(id = id, type = type, name = id, season = season, episode = episode, markedAtEpochMs = at)

    private fun saved(
        id: String,
        status: TrackingListStatus? = null,
        statusUpdatedAt: Long = 0L,
        listKeys: Set<String> = emptySet(),
    ) = LibraryItem(
        id = id, type = "series", name = id, savedAtEpochMs = 0L,
        status = status, statusUpdatedAt = statusUpdatedAt, listKeys = listKeys,
    )

    private fun List<WatchProgressEntry>.ids() = map(WatchProgressEntry::parentMetaId)

    private fun ProfileWatching.ids() = entries.ids()

    private fun nextUp(id: String) = episode(id).toContinueWatchingItem().copy(isNextUp = true)

    private fun row(started: List<WatchProgressEntry>, items: List<ContinueWatchingItem>) = HomeContinueWatchingRow(
        profileId = 1, items = items, startedContentIds = started.ids().toSet(),
    )

    private fun ProfileWatching.shownWith(row: HomeContinueWatchingRow) =
        matching(row).map(ContinueWatchingItem::parentMetaId)

    @Test
    fun `what was started and left halfway is being watched`() {
        val entries = listOf(episode("a", at = now - day), movie("b", at = now))
        assertEquals(listOf("b", "a"), buildProfileWatching(entries).entries.ids())
    }

    @Test
    fun `a title counts once however many of its episodes were left halfway`() {
        val entries = listOf(
            episode("a", episode = 1, at = now - 3L * day),
            episode("a", episode = 2, at = now - 2L * day),
            episode("a", episode = 5, at = now - day),
        )
        assertEquals(listOf(5), buildProfileWatching(entries).entries.map(WatchProgressEntry::episodeNumber))
    }

    @Test
    fun `dropped titles are gone whether the tracker or the library knows it`() {
        val entries = listOf("tracker", "library", "simkl", "kept").map { id -> episode(id) }
        val shown = buildProfileWatching(
            entries,
            libraryItems = listOf(
                saved("library", status = TrackingListStatus.DROPPED),
                saved("simkl", listKeys = setOf("simkl:status:dropped")),
                saved("kept", status = TrackingListStatus.WATCHING),
            ),
            isHidden = { id -> id == "tracker" },
        )
        assertEquals(listOf("kept"), shown.ids())
    }

    @Test
    fun `finished movies are gone and a rewatch is not`() {
        val entries = listOf(movie("finished"), movie("closeCall"), movie("rewatch"))
        val shown = buildProfileWatching(
            entries,
            watchedItems = listOf(
                watched("finished", now, type = "movie"),
                watched("closeCall", now - 10L * day - 2L * hour, type = "movie"),
                watched("rewatch", now - 200L * day, type = "movie"),
            ),
        )
        assertEquals(listOf("rewatch"), shown.ids())
    }

    @Test
    fun `an old start is over when a later episode or the whole series was watched since`() {
        val entries = listOf("movedOn", "seenAll", "again", "stillThere", "earlier").map { id -> episode(id, episode = 3) }
        val shown = buildProfileWatching(
            entries,
            watchedItems = listOf(
                watched("movedOn", now, season = 2, episode = 1),
                watched("seenAll", now, season = 1, episode = 1),
                watched("again", now - 300L * day, season = 1, episode = 8),
                watched("stillThere", now - 300L * day, season = 2, episode = 1),
                watched("earlier", now, season = 1, episode = 2),
            ),
            fullyWatchedSeriesKeys = setOf(watchedItemKey("series", "seenAll"), watchedItemKey("series", "again")),
        )
        assertEquals(setOf("again", "stillThere", "earlier"), shown.ids().toSet())
    }

    @Test
    fun `completed in the library ends it until it is played again`() {
        val entries = listOf(episode("done"), episode("again", at = now))
        val shown = buildProfileWatching(
            entries,
            libraryItems = listOf(
                saved("done", status = TrackingListStatus.COMPLETED, statusUpdatedAt = now - 5L * day),
                saved("again", status = TrackingListStatus.COMPLETED, statusUpdatedAt = now - 5L * day),
            ),
        )
        assertEquals(listOf("again"), shown.ids())
    }

    @Test
    fun `live channels are not something to continue`() {
        val entries = listOf(
            episode("ustv-533304f7", null, null, type = "tv", title = "News 24"),
            episode("ustv-0832", null, null, title = "ustv-0832"),
            episode("show", 2, 4, type = "tv"),
        )
        assertEquals(listOf("show"), buildProfileWatching(entries).entries.ids())
    }

    @Test
    fun `the days limit of the home screen counts here too`() {
        val entries = listOf(episode("old", at = now - 90L * day), episode("new", at = now - day))
        assertEquals(listOf("new"), buildProfileWatching(entries, cutoffEpochMs = now - 60L * day).entries.ids())
    }

    @Test
    fun `a show finished under the id of another service is finished`() {
        val entries = listOf("tt0903747", "tt1475582", "tt0285403", "tt7235466").map { id -> episode(id, episode = 3) } +
            episode("kitsu:7442", episode = 3, title = "Titans")
        val shown = buildProfileWatching(
            entries,
            watchedItems = listOf(
                // The library knows both ids.
                watched("tmdb:1396", now, season = 5, episode = 16),
                // The tracker does.
                watched("trakt:19792", now, season = 4, episode = 3),
                // Only the name says so.
                watched("tmdb:4556", now, season = 9, episode = 13).copy(name = "title TT0285403"),
                // The same service has another id for it, so it is another show.
                watched("tt9999999", now, season = 2, episode = 1).copy(name = "Title tt7235466"),
                // One of its seasons is a title of its own there.
                watched("tmdb:1429", now, season = 4, episode = 28).copy(name = "Titans"),
            ),
            libraryItems = listOf(saved("tmdb:1396").copy(imdbId = "tt0903747", tmdbId = 1396)),
            idSiblings = mapOf("tt1475582" to setOf("trakt:19792")),
        )
        assertEquals(setOf("tt7235466", "kitsu:7442"), shown.ids().toSet())
    }

    @Test
    fun `marked watched as a whole or completed without a date is finished`() {
        val entries = listOf("marked", "simkl", "channel").map { id -> episode(id) }
        val shown = buildProfileWatching(
            entries,
            watchedItems = listOf(watched("marked", now), watched("channel", now, type = "tv")),
            libraryItems = listOf(saved("simkl", listKeys = setOf("simkl:status:completed"))),
        )
        assertEquals(listOf("channel"), shown.ids())
    }

    @Test
    fun `it is the row of the home screen in the same order`() {
        val entries = listOf(episode("a", at = now), episode("b", at = now - day), episode("noCard", at = now - 2L * day))
        val row = row(entries, listOf(nextUp("next"), entries[1].toContinueWatchingItem(), entries[0].toContinueWatchingItem()))
        assertEquals(listOf("next", "b", "a"), buildProfileWatching(entries).shownWith(row))
    }

    @Test
    fun `what was finished or dropped is gone even while the home screen still has it`() {
        val entries = listOf("kept", "completed", "dropped", "hidden").map { id -> episode(id) }
        val items = entries.map(WatchProgressEntry::toContinueWatchingItem) + nextUp("droppedNext")
        val shown = buildProfileWatching(
            entries,
            watchedItems = listOf(watched("completed", now)),
            libraryItems = listOf("dropped", "droppedNext").map { id -> saved(id, status = TrackingListStatus.DROPPED) },
            isHidden = { id -> id == "hidden" },
        ).shownWith(row(entries, items))
        assertEquals(listOf("kept"), shown)
    }

    @Test
    fun `what happened since the home screen was open counts`() {
        val before = listOf(movie("movie"), episode("show"))
        val after = listOf(episode("new", at = now))
        val shown = buildProfileWatching(after)
            .shownWith(row(before, before.map(WatchProgressEntry::toContinueWatchingItem)))
        // The movie was finished. The show goes on with its next episode.
        assertEquals(listOf("new", "show"), shown)
    }

    @Test
    fun `upcoming leaves out what was dropped or taken out of the library`() {
        fun upcoming(id: String) = LibraryUpcomingEpisode(
            key = "episode:$id", item = saved(id), dateIso = "2026-12-28", subtitle = null,
            imageUrl = null, seasonNumber = 1, episodeNumber = 1,
        )
        val library = listOf(saved("kept"), saved("dropped", status = TrackingListStatus.DROPPED), saved("hidden"))
        val watching = buildProfileWatching(emptyList(), libraryItems = library, isHidden = { id -> id == "hidden" })
        val shown = listOf("kept", "dropped", "hidden", "removed").map(::upcoming).stillFollowed(library, watching::isDropped)
        assertEquals(listOf("kept"), shown.map { episode -> episode.item.id })
    }
}
