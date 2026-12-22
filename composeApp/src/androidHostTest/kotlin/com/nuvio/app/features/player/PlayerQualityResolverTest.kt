package com.nuvio.app.features.player

import android.app.Application
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Finding the qualities of a stream, whatever its link looks like. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PlayerQualityResolverTest {
    private val server = MockWebServer()

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.shutdown()

    @Test
    fun aLinkIsHlsByItsNameOrByItsType() {
        assertTrue(isHlsSource("https://example.com/live.M3U8?token=1", streamType = null))
        assertTrue(isHlsSource("https://example.com/watch/42", streamType = "hls"))
        assertTrue(isHlsSource("https://example.com/watch/42", streamType = "application/x-mpegURL"))
        assertFalse(isHlsSource("https://example.com/watch/42", streamType = null))
        assertFalse(isHlsSource("https://example.com/watch/42", streamType = "ts"))
        assertFalse(isHlsSource("https://example.com/watch/42.mpd", streamType = "dash"))
    }

    @Test
    fun qualitiesAreFoundBehindALinkThatOnlyItsTypeCallsHls() = runBlocking {
        server.enqueue(MockResponse().setBody(MASTER))

        val state = PlayerQualityResolver.resolve(
            sourceUrl = server.url("/watch/42").toString(),
            requestHeaders = mapOf("Referer" to "https://example.com/"),
            streamType = "hls",
        )

        assertEquals(listOf("1080p", "480p"), state.variants.map { it.qualityName })
        assertEquals("1080p", state.labelFor(null))
        assertEquals("https://example.com/", server.takeRequest().getHeader("Referer"))
    }

    @Test
    fun qualitiesBehindARedirectPointToWhereThePlaylistIs() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/cdn/game/master.m3u8?token=1"))
        server.enqueue(MockResponse().setBody(MASTER))

        val state = PlayerQualityResolver.resolve(server.url("/play/live.m3u8").toString())

        assertEquals(
            listOf(server.url("/cdn/game/hi/index.m3u8").toString(), server.url("/cdn/game/lo/index.m3u8").toString()),
            state.variants.map { it.absoluteUri },
        )
    }

    @Test
    fun anEndlessStreamIsNotReadToItsEnd() = runBlocking {
        server.enqueue(MockResponse().setBody(Buffer().write(ByteArray(8 * 1024 * 1024))))

        val state = PlayerQualityResolver.resolve(server.url("/watch/42").toString(), streamType = "hls")

        assertFalse(state.hasSelectableQualities)
        assertNull(state.errorMessage)
    }

    @Test
    fun aRefusedPlaylistIsAnErrorAndNotAnEmptyOne() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(403).setBody("no"))

        val state = PlayerQualityResolver.resolve(server.url("/live.m3u8").toString())

        assertFalse(state.hasSelectableQualities)
        assertEquals("Unable to inspect HLS quality variants.", state.errorMessage)
    }

    private companion object {
        val MASTER = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=5000000,RESOLUTION=1920x1080,CODECS="avc1.640028,mp4a.40.2"
            hi/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=1200000,RESOLUTION=854x480,CODECS="avc1.64001e,mp4a.40.2"
            lo/index.m3u8
        """.trimIndent()
    }
}
