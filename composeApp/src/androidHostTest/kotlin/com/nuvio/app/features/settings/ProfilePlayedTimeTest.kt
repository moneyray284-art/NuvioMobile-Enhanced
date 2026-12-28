package com.nuvio.app.features.settings

import android.app.Application
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.library.LibraryStorage
import com.nuvio.app.features.player.ExternalPlaybackResult
import com.nuvio.app.features.player.PlayerPlaybackSnapshot
import com.nuvio.app.features.player.PlayerSettingsStorage
import com.nuvio.app.features.player.recordExternalPlaybackProgress
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.watched.StoredWatchedPayload
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watched.WatchedStorage
import com.nuvio.app.features.watching.application.WatchingActions
import com.nuvio.app.features.watchprogress.WatchProgressCodec
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.WatchProgressPlaybackSession
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.features.watchprogress.WatchProgressStorage
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The timer only knows when it was last told something, so that is what gets longer ago. */
internal fun letTimePassForTheTimer(ms: Long) {
    val meter = ProfileWatchRecordRepository::class.java.getDeclaredField("meter").apply { isAccessible = true }
        .get(ProfileWatchRecordRepository)
    ProfilePlaybackMeter::class.java.getDeclaredField("reportedAtMs").apply { isAccessible = true }
        .run { setLong(meter, getLong(meter) - ms) }
}

/** What was watched stays on the profile when its progress goes, and what plays is added to it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ProfilePlayedTimeTest {
    private val profile = ProfileRepository.activeProfileId
    private val now = System.currentTimeMillis()
    private val minute = 60_000L

    private fun episode(number: Int, playedMinutes: Int) = WatchProgressEntry(
        contentType = "series", parentMetaId = SHOW, parentMetaType = "series",
        videoId = "$SHOW:7:$number", title = "Low Tide", seasonNumber = 7, episodeNumber = number,
        lastPositionMs = playedMinutes * minute, durationMs = 60 * minute,
        lastUpdatedEpochMs = now - number * minute, isCompleted = playedMinutes == 60,
    )

    private fun watched(number: Int) = WatchedItem(
        id = SHOW, type = "series", name = "Low Tide", season = 7, episode = number,
        markedAtEpochMs = now - number * minute,
    )

    /** Thirty episodes that took an hour each, although the show says fifty minutes, and two that were left halfway. */
    @BeforeTest
    fun watchAShow() {
        val context = RuntimeEnvironment.getApplication()
        WatchedStorage.initialize(context)
        LibraryStorage.initialize(context)
        WatchProgressStorage.initialize(context)
        ProfileTitleFactsStorage.initialize(context)
        ProfileWatchRecordStorage.initialize(context)
        ProfilePinnedFavoritesStorage.initialize(context)
        clear()
        ProfileTitleFactsStorage.save("""{"v":1,"t":{"series:$SHOW":{"g":["Crime"],"r":50,"a":$now}}}""")
        WatchedStorage.savePayload(
            profile,
            Json.encodeToString(StoredWatchedPayload(items = (1..30).map(::watched))),
        )
        WatchProgressStorage.savePayload(
            profile,
            WatchProgressCodec.encodeEntries(
                (1..30).map { number -> episode(number, playedMinutes = 60) } +
                    (31..32).map { number -> episode(number, playedMinutes = 30) },
            ),
        )
        WatchedRepository.ensureLoaded()
        LibraryRepository.ensureLoaded()
        WatchProgressRepository.ensureLoaded()
    }

    @AfterTest
    fun clear() {
        forgetTitleFacts()
        WatchedRepository.clearLocalState()
        LibraryRepository.clearLocalState()
        WatchProgressRepository.clearLocalState()
        clearProfileHighlights()
    }

    /** The titles' details are read once for as long as the app runs, and the next test has others. */
    private fun forgetTitleFacts() {
        val store = Class.forName("com.nuvio.app.features.settings.ProfileTitleFactsStore")
        fun set(name: String, value: Any?) = store.getDeclaredField(name).apply { isAccessible = true }.set(null, value)
        set("loaded", false)
        set("loading", null)
        @Suppress("UNCHECKED_CAST")
        (store.getDeclaredField("_facts").apply { isAccessible = true }.get(null) as MutableStateFlow<Map<String, Any>>)
            .value = emptyMap()
    }

    private fun hours(): Int = runBlocking {
        assertNotNull(profileMilestonesNow(profile))
            .single { milestone -> milestone.kind == ProfileMilestoneKind.WatchTime }
            .current
    }

    private fun progressOfTheShow() =
        WatchProgressRepository.uiState.value.entries.filter { entry -> entry.parentMetaId == SHOW }

    @Test
    fun clearingAShowFromContinueWatchingTakesNoHoursAway() {
        assertEquals(31, hours())
        WatchProgressRepository.removeProgress(contentId = SHOW)
        assertEquals(emptyList(), progressOfTheShow())
        assertEquals(31, hours())
        // Also after the app was closed.
        val stored = decodeProfilePlayedTimes(ProfileWatchRecordStorage.loadPlayedTimes(profile))
        assertEquals(32, stored.size)
        assertEquals(31 * 60 * minute, stored.values.sumOf(ProfilePlayedTime::keptMs))
    }

    @Test
    fun whatIsMarkedAsUnwatchedCountsNoMore() {
        WatchProgressRepository.removeProgress(contentId = SHOW)
        WatchedRepository.unmarkWatched((1..10).map(::watched))
        assertEquals(21, hours())
    }

    @Test
    fun tickingAnEpisodeKeepsItsTimeAndUntickingItDoesNot() {
        val videos = (1..32).map { number ->
            MetaVideo(id = "$SHOW:7:$number", title = "$number", released = "2020-01-01", season = 7, episode = number)
        }
        val show = MetaDetails(id = SHOW, type = "series", name = "Low Tide", videos = videos)
        WatchingActions.toggleSeasonWatched(show, videos, areCurrentlyWatched = false)
        assertEquals(emptyList(), progressOfTheShow())
        // The two that were left halfway count as watched now, with the usual forty-two minutes.
        assertEquals((30 * 60 + 2 * 42) / 60, hours())
        WatchingActions.toggleSeasonWatched(show, videos, areCurrentlyWatched = true)
        assertEquals(0, hours())
    }

    /** Plays [number] in one player, reported at each of [positions] in minutes, as long after each other. */
    private fun play(number: Int, vararg positions: Int, playerId: Any = Any(), speed: Float = 1f) {
        fun at(position: Int) = session(number, playerId) to PlayerPlaybackSnapshot(
            isLoading = false, isPlaying = true, positionMs = position * minute, durationMs = 60 * minute,
            playbackSpeed = speed,
        )
        positions.toList().zipWithNext().forEachIndexed { index, (from, to) ->
            if (index == 0) at(from).let { (session, snapshot) -> report(session, snapshot) }
            letTimePassForTheTimer(((to - from) * minute / speed).toLong())
            at(to).let { (session, snapshot) -> report(session, snapshot) }
        }
    }

    private fun session(number: Int, playerId: Any?) = WatchProgressPlaybackSession(
        profileId = profile, contentType = "series", parentMetaId = SHOW, parentMetaType = "series",
        videoId = "$SHOW:7:$number", title = "Low Tide", seasonNumber = 7, episodeNumber = number,
        playerId = playerId,
    )

    private fun report(session: WatchProgressPlaybackSession, snapshot: PlayerPlaybackSnapshot) =
        WatchProgressRepository.upsertPlaybackProgress(session, snapshot, syncRemote = false)

    private fun minutes(number: Int): Long = runBlocking {
        profileMilestonesNow(profile)
        val key = "series:$SHOW:7:$number"
        val time = ProfilePlayedTimeRepository.times.value.getValue(profile)[key] ?: ProfilePlayedTime()
        val progress = profileProgressDurationByActivityKey(progressOfTheShow())[key] ?: 0L
        val isWatched = WatchedRepository.isWatched(SHOW, "series", season = 7, episode = number)
        time.totalMs(progressMs = progress, lengthMs = if (isWatched) 50 * minute else 0L) / minute
    }

    @Test
    fun watchingAgainCountsAgain() {
        play(1, 0, 20, 40, 60)
        assertEquals(120, minutes(1))
        play(1, 0, 30)
        assertEquals(150, minutes(1))
        // The other thirty hours, and the two episodes left halfway.
        assertEquals((29 * 60 + 150 + 60) / 60, hours())
    }

    @Test
    fun startingAFinishedEpisodeAgainTakesNothingBack() {
        (1..6).forEach { number -> play(number, 0, 2) }
        assertEquals(2 * minute, progressOfTheShow().single { entry -> entry.episodeNumber == 6 }.lastPositionMs)
        assertEquals((31 * 60 + 6 * 2) / 60, hours())
        assertEquals(62, minutes(6))
    }

    @Test
    fun theRestOfAHalfWatchedEpisodeCountsOnce() {
        play(31, 30, 45, 60)
        assertEquals(60, minutes(31))
        assertEquals((30 * 60 + 60 + 30) / 60, hours())
        // The credits run on, and the end is reported again and again.
        play(31, 60, 60, 60)
        assertEquals(60, minutes(31))
    }

    @Test
    fun aNewEpisodeCountsWhatPlayedAndNoMore() {
        play(40, 0, 10, 20)
        assertEquals(20, minutes(40))
        // Skipped to the end, which finishes it.
        val playerId = Any()
        play(40, 20, 25, playerId = playerId)
        report(session(40, playerId), PlayerPlaybackSnapshot(isLoading = false, isEnded = true, positionMs = 60 * minute, durationMs = 60 * minute))
        assertEquals(true, WatchedRepository.isWatched(SHOW, "series", season = 7, episode = 40))
        assertEquals(25, minutes(40))
        WatchProgressRepository.removeProgress(contentId = SHOW)
        assertEquals(25, minutes(40))
    }

    @Test
    fun goingBackCountsWhatPlayedBeforeAndAfter() {
        val playerId = Any()
        play(40, 0, 10, playerId = playerId)
        letTimePassForTheTimer(5 * minute)
        WatchProgressRepository.onPlaybackPositionLeft(session(40, playerId), 15 * minute, 60 * minute, speed = 1f)
        play(40, 5, 12, playerId = playerId)
        assertEquals(22, minutes(40))
        // Twice as fast is still all of it.
        play(41, 0, 30, speed = 2f)
        assertEquals(30, minutes(41))
    }

    @Test
    fun anEpisodeTickedAfterItsStartIsAsLongAsItSaysAndPlayingItAddsToThat() {
        play(40, 0, 10)
        WatchedRepository.markWatched(watched(40))
        assertEquals(50, minutes(40))
        play(40, 10, 30)
        assertEquals(70, minutes(40))
        WatchedRepository.unmarkWatched(listOf(watched(40)))
        assertEquals(null, ProfilePlayedTimeRepository.times.value.getValue(profile)["series:$SHOW:7:40"])
    }

    @Test
    fun whatWasWatchedElsewhereInBetweenCountsOnce() {
        play(40, 0, 10)
        // Finished on another device, and then seen again here.
        WatchProgressRepository.applyExternalProgress(
            listOf(episode(40, playedMinutes = 60).copy(lastUpdatedEpochMs = System.currentTimeMillis() + 1_000L)),
        )
        assertEquals(60, minutes(40))
        play(40, 0, 15)
        assertEquals(75, minutes(40))
    }

    @Test
    fun aPlayerOutsideOfTheAppTellsItAtTheEnd() {
        PlayerSettingsStorage.initialize(RuntimeEnvironment.getApplication())
        // Sent on from the player in the app, which had played a part of it already.
        val playerId = Any()
        play(40, 0, 5, playerId = playerId)
        letTimePassForTheTimer(20 * minute)
        runBlocking {
            recordExternalPlaybackProgress(
                result = ExternalPlaybackResult(
                    positionMs = 25 * minute, durationMs = 60 * minute, endedByUser = true,
                    playbackSession = session(40, playerId),
                ),
                fallbackSession = null,
                startPositionMs = 5 * minute,
                startedAtMs = System.currentTimeMillis() - 20 * minute,
            )
        }
        assertEquals(25, minutes(40))
    }

    @Test
    fun aRemovedProfileLeavesNoHoursBehind() {
        WatchProgressRepository.removeProgress(contentId = SHOW)
        removeProfileHighlights(profile)
        assertEquals(null, ProfileWatchRecordStorage.loadPlayedTimes(profile))
        ProfilePlayedTimeRepository.ensureLoaded(profile)
        assertEquals(emptyMap(), ProfilePlayedTimeRepository.times.value[profile])
    }

    @Test
    fun theTimesAreStoredUnderTheirTitle() {
        val rewatched = ProfilePlayedTime(
            keptMs = 60 * minute, beforeMs = 50 * minute, playedMs = 25 * minute, accountedMs = 60 * minute,
            lengthBeyondMs = 0L, finishedHere = true,
        )
        val times = mapOf(
            "series:tmdb:77:1:2" to rewatched,
            "series:tmdb:77:1:3" to rewatched.copy(keptMs = 0L, lengthBeyondMs = null, finishedHere = false),
            "movie:tt5:-1:-1" to ProfilePlayedTime(keptMs = 5_000L),
        )
        val payload = encodeProfilePlayedTimes(times)
        assertEquals(
            """{"series:tmdb:77":{"1:2":[3600,3000,1500,3600,0,1],"1:3":[0,3000,1500,3600,-1,0]},"movie:tt5":{"-1:-1":[5]}}""",
            payload,
        )
        assertEquals(times, decodeProfilePlayedTimes(payload))
        assertEquals(emptyMap(), decodeProfilePlayedTimes("no json"))
    }

    @Test
    fun oneEpisodeUnderTwoIdsHasItsPastOnce() {
        val canonicalKeys = mapOf("series:tmdb:77" to "series:tt300")
        val one = ProfilePlayedTime(beforeMs = 60 * minute, playedMs = 10 * minute, accountedMs = 60 * minute)
        assertEquals(
            mapOf("series:tt300:1:1" to 85 * minute, "series:tt300:1:2" to 40 * minute),
            profileWatchedTimes(
                progressMs = mapOf("series:tmdb:77:1:1" to 60 * minute, "series:tt300:1:2" to 30 * minute),
                lengthMs = mapOf("series:tmdb:77:1:2" to 40 * minute),
                playedTimes = mapOf(
                    "series:tt300:1:1" to one,
                    "series:tmdb:77:1:1" to one.copy(playedMs = 15 * minute),
                ),
                canonicalKeys = canonicalKeys,
            ),
        )
    }

    /** The estimate of the past must not change by itself, or someone gains days without watching anything. */
    @Test
    fun anEpisodeWithoutALengthCountsTheSameWhateverItsShowSays() {
        WatchedRepository.markWatchedLocally((33..62).map(::watched))
        assertEquals((30 * 60 + 2 * 30 + 30 * 42) / 60, hours())
    }

    private companion object {
        const val SHOW = "tt300"
    }
}
