package com.nuvio.app.features.details

import android.app.Application
import com.nuvio.app.core.memory.AppMemoryRelief
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.AddonStorage
import com.nuvio.app.features.calendar.CalendarTarget
import com.nuvio.app.features.calendar.EpisodeScheduleResult
import com.nuvio.app.features.calendar.fetchEpisodeSchedule
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.watched.WatchedClock
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watched.resolveWatchedBadgesBulk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private const val SHOWS = 43
private const val EPISODES = 62
private const val HOUR_MS = 3_600_000L

/** Which details are asked of the addon, for somebody who watches 43 shows with 2,666 episodes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MetaDetailsKeptTest {
    private val asked = ConcurrentHashMap<String, AtomicInteger>()
    private val server = MockWebServer()
    @Volatile private var episodes = EPISODES
    @Volatile private var fails = false
    @Volatile private var withLinks = false
    @Volatile private var slowMs = 20L
    private var now = 1_766_000_000_000L

    private val shows = (1..SHOWS).map { "tt$it" }

    @BeforeTest
    fun start() {
        AddonStorage.initialize(RuntimeEnvironment.getApplication())
        AddonRepository.clearLocalState()
        MetaDetailsRepository.clear()
        MetaDetailsRepository.nowMs = { now }
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                if (path.startsWith("/manifest.json")) {
                    return MockResponse().setBody(
                        """{"id":"kept","name":"Kept","description":"","version":"1","resources":["meta"],"types":["series"],"catalogs":[]}""",
                    )
                }
                val id = path.substringAfterLast('/').substringBefore(".json")
                asked.getOrPut(id) { AtomicInteger() }.incrementAndGet()
                if (fails) return MockResponse().setResponseCode(500)
                val videos = (1..episodes).joinToString(",") { episode ->
                    val links = if (withLinks) ""","streams":[{"name":"Link","url":"https://example.com/$episode.mkv"}]""" else ""
                    """{"id":"$id:1:$episode","title":"Episode $episode","season":1,"episode":$episode,"released":"2025-12-01T00:00:00.000Z"$links}"""
                }
                return MockResponse()
                    .setBody("""{"meta":{"id":"$id","type":"series","name":"Show $id","videos":[$videos]}}""")
                    .setHeadersDelay(slowMs, TimeUnit.MILLISECONDS)
            }
        }
        server.start()
        AddonStorage.saveInstalledAddonUrls(ProfileRepository.activeProfileId, listOf(server.url("/manifest.json").toString()))
        runBlocking {
            AddonRepository.initialize()
            withTimeout(5_000) { AddonRepository.awaitManifestsLoaded() }
        }
    }

    @AfterTest
    fun stop() {
        MetaDetailsRepository.nowMs = WatchedClock::nowEpochMs
        AddonRepository.clearLocalState()
        MetaDetailsRepository.clear()
        server.shutdown()
    }

    /** What Home does when it opens: the next episodes, four at a time, and the ticks beside them. */
    private suspend fun openHome() {
        val permits = Semaphore(4)
        val scope = kotlinx.coroutines.CoroutineScope(Dispatchers.Default)
        val nextEpisodes = shows.map { id -> scope.async { permits.withPermit { MetaDetailsRepository.fetch("series", id) } } }
        val ticks = scope.async {
            resolveWatchedBadgesBulk(
                watchedItems = shows.map { WatchedItem(id = it, type = "series", name = it, season = 1, episode = 1, markedAtEpochMs = 1L) },
                progressEntries = emptyList(),
                todayIsoDate = "2025-12-25",
            )
        }
        nextEpisodes.awaitAll().forEach { assertEquals(episodes, assertNotNull(it).videos.size) }
        assertEquals(true, ticks.await())
    }

    private fun requests(): Int = asked.values.sumOf { it.get() }.also { asked.clear() }

    @Test
    fun homeLoadsEachShowOnceAndUsesItAgainAfterAFilm() = runBlocking<Unit> {
        openHome()
        assertEquals(shows.toSet(), asked.keys.toSet())
        assertEquals(1, asked.values.maxOf { it.get() }, "$asked")
        requests()

        openHome()
        assertEquals(0, requests())

        AppMemoryRelief.beforeSourceScraping()
        AppMemoryRelief.beforePlayback()
        openHome()
        assertEquals(0, requests())
    }

    @Test
    fun aLowMemoryWarningStillFreesThem() = runBlocking<Unit> {
        openHome()
        requests()
        MetaDetailsRepository.trimCachedMetadata()
        openHome()
        assertEquals(SHOWS, requests())
    }

    @Test
    fun newEpisodesAreThereAfterThreeHours() = runBlocking<Unit> {
        openHome()
        requests()
        episodes = EPISODES + 1
        now += 3 * HOUR_MS - 1
        assertEquals(EPISODES, MetaDetailsRepository.fetch("series", "tt1")?.videos?.size)
        assertEquals(0, requests())

        now += 1
        openHome()
        assertEquals(SHOWS, requests())
        assertEquals(EPISODES + 1, MetaDetailsRepository.fetch("series", "tt1")?.videos?.size)
        assertEquals(0, requests())
    }

    @Test
    fun whereTheyCantBeLoadedTheOldOnesStay() = runBlocking<Unit> {
        MetaDetailsRepository.fetch("series", "tt1")
        now += 5 * HOUR_MS
        fails = true
        assertEquals(EPISODES, MetaDetailsRepository.fetch("series", "tt1")?.videos?.size)
        assertNull(MetaDetailsRepository.fetch("series", "tt2"))
        fails = false
        episodes = 3
        assertEquals(3, MetaDetailsRepository.fetch("series", "tt1")?.videos?.size)
    }

    @Test
    fun theCalendarNeverTakesOldOnesForNew() = runBlocking<Unit> {
        val target = CalendarTarget("tt1", "series", name = "Show tt1", poster = null, background = null, logo = null)
        MetaDetailsRepository.fetch("series", "tt1")
        assertIs<EpisodeScheduleResult.Found>(fetchEpisodeSchedule(target))
        assertEquals(1, requests())

        now += HOUR_MS
        episodes = EPISODES + 1
        assertEquals(EPISODES + 1, assertIs<EpisodeScheduleResult.Found>(fetchEpisodeSchedule(target)).schedule.episodes.size)
        assertEquals(1, requests())

        now += HOUR_MS
        fails = true
        assertIs<EpisodeScheduleResult.Failed>(fetchEpisodeSchedule(target))
    }

    @Test
    fun detailsWithLinksToStreamsAreLoadedAgainSoon() = runBlocking<Unit> {
        withLinks = true
        MetaDetailsRepository.fetch("series", "tt1")
        now += HOUR_MS / 10
        MetaDetailsRepository.fetch("series", "tt1")
        assertEquals(1, requests())
        now += HOUR_MS / 10
        MetaDetailsRepository.fetch("series", "tt1")
        assertEquals(1, requests())
    }

    @Test
    fun oneThatLeavesDoesNotStopTheOthers() = runBlocking<Unit> {
        slowMs = 400L
        val scope = kotlinx.coroutines.CoroutineScope(Dispatchers.Default)
        val leaves = scope.launch { MetaDetailsRepository.fetch("series", "tt1") }
        delay(100)
        val stays = scope.async { MetaDetailsRepository.fetch("series", "tt1") }
        delay(100)
        leaves.cancelAndJoin()
        assertEquals(EPISODES, stays.await()?.videos?.size)
        assertEquals(1, requests())
    }

    @Test
    fun whatWasOnItsWayWhenEverythingWasClearedIsNotKept() = runBlocking<Unit> {
        slowMs = 400L
        val scope = kotlinx.coroutines.CoroutineScope(Dispatchers.Default)
        val before = scope.async { MetaDetailsRepository.fetch("series", "tt1") }
        delay(150)
        MetaDetailsRepository.clear()
        episodes = 3
        assertEquals(3, MetaDetailsRepository.fetch("series", "tt1")?.videos?.size)
        assertEquals(EPISODES, before.await()?.videos?.size)
        assertEquals(3, MetaDetailsRepository.fetch("series", "tt1")?.videos?.size)
        assertEquals(2, requests())
    }
}
