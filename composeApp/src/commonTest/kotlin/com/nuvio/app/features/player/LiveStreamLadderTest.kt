package com.nuvio.app.features.player

import com.nuvio.app.features.streams.StreamItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LiveStreamLadderTest {
    @Test
    fun theNamedSpeedCounts() {
        assertEquals(5_400_000L, streamLabelBandwidth("1280x720 · Stereo · ~5.4 Mbps · Leaf · small delay"))
        assertEquals(8_000_000L, streamLabelBandwidth("FHD 8Mbps"))
        assertEquals(2_500_000L, streamLabelBandwidth("2,5 Mbit/s"))
        assertEquals(4_499_000L, streamLabelBandwidth("720p 4499 kbps"))
    }

    @Test
    fun withoutASpeedTheResolutionCounts() {
        assertEquals(3_800_000L, streamLabelBandwidth("Leaf · 1280x720 · Stereo"))
        assertEquals(6_000_000L, streamLabelBandwidth("Channel 5\n1080p"))
        assertEquals(8_400_000L, streamLabelBandwidth("1080p60"))
        assertEquals(5_320_000L, streamLabelBandwidth("720p 50 fps"))
        assertEquals(18_000_000L, streamLabelBandwidth("4K HDR"))
    }

    @Test
    fun aLabelThatSaysNothingIsNotGuessed() {
        assertNull(streamLabelBandwidth("Please reinstall the addon"))
        assertNull(streamLabelBandwidth("Sky Sports 1 | Starts in 30 mins"))
        assertNull(streamLabelBandwidth("Channel 1080"))
        assertNull(streamLabelResolutionHeight("DaddyLive | Sky Sports UK\nQuality: HD"))
        assertNull(streamLabelResolutionHeight("MovieBox Sports | Live\nQuality: Auto"))
        assertNull(streamLabelResolutionHeight("Kaizu | AU (STAN 37)\nQuality: Unknown"))
    }

    @Test
    fun qualityLineOverridesMisleadingChannelNameResolution() {
        val label = "Kaizu | NM: SPORT 2 4K 3840P (EVENT ONLY) · Feed 2\nQuality: 1920×1080 HEVC · ~2.8 Mbps TS"
        assertEquals(1080, streamLabelResolutionHeight(label))
    }

    @Test
    fun wrongMatchDeadSlotsAndForeignLanguagesAreFilteredOut() {
        val title = "🔴 LIVE: Everton vs. Manchester City"
        val current = stream(
            id = "uk-feed-1",
            title = "⚽ Kaizu | 📺 UK┃ SKY SPORTS PREMIER LEAGUE · Feed 1 [UK • English]\n📺 Quality: 1080p H264 50fps",
        )
        val streams = listOf(
            current,
            stream(
                id = "uk-feed-2",
                title = "⚽ Kaizu | 📺 UK┃ SKY SPORTS PREMIER LEAGUE · Feed 2 [UK • English]\n📺 Quality: 1080p H264 25fps · ~6.2 Mbps TS",
            ),
            stream(
                id = "au-720-high",
                title = "⚽ Kaizu | 📺 AU┃ BEIN SPORTS 1 [AU • English]\n📺 Quality: 720p H264 50fps · ~926 kbps TS",
            ),
            stream(
                id = "au-720-low",
                title = "⚽ Kaizu | 📺 beIN Sports 1 · AU · Feed 1 [AU • English]\n📺 Quality: 720p H264 50fps · ~330 kbps TS",
            ),
            stream(
                id = "wrong-match-brentford",
                title = "⚽ Kaizu | 📺 AU (STAN 37) | Brentford v Crystal Palace Premier League Matchweek 19 [AU • English]\n📺 Quality: 720p H264 50fps · ~4.0 Mbps TS",
            ),
            stream(
                id = "wrong-match-spurs",
                title = "⚽ Kaizu | 📺 AU (STAN 05) | Tottenham Hotspur v Bournemouth Premier League [AU • English]\n📺 Quality: 480p H264 25fps",
            ),
            stream(
                id = "wrong-match-nhl",
                title = "⚽ Kaizu | 🎬 1:05 | 📺 Minnesota vs Winnipeg @ Dec 27 1:05 AM :Viaplay SE 23 [SE • Swedish]\n📺 Quality: 720p",
            ),
            stream(
                id = "wrap-show",
                title = "⚽ Kaizu | 🎬 12:30 | 📺 The Saturday Wrap @ Dec 27 12:30 AM [UK • English]\n📺 Quality: 720p",
            ),
            stream(
                id = "no-event",
                title = "⚽ Kaizu | 📺 Viaplay PPV 7 · No event · Feed 1 [UK • English]\n📺 Quality: 720p",
            ),
            stream(
                id = "ended-slot",
                title = "⚽ Kaizu | 📺 Viaplay PPV 9 · Ended · Feed 1 [UK • English]\n📺 Quality: 720p",
            ),
            stream(
                id = "arabic-720",
                title = "⚽ Kaizu | 📺 AR┃ BEIN SPORTS 1 HD S1\n📺 Quality: 720p H264 50fps · ~3.7 Mbps TS",
            ),
            stream(
                id = "polish-720",
                title = "⚽ Kaizu | 📺 PL┃ CANAL+ EXTRA 1 · Feed 1 [PL • Polish]\n📺 Quality: 720p H264 · ~5.8 Mbps TS",
            ),
            stream(
                id = "support",
                title = "❤️ Help keep servers & streams alive\nBuy Me a Coffee · 480p",
            ),
        )

        val tiers = liveQualityTiers(
            eventTitle = title,
            currentStream = current,
            currentUrl = current.url!!,
            currentVideoHeight = 1080,
            streams = streams,
        )

        assertEquals(listOf("1080p", "720p"), tiers.map { it.label })
        assertEquals(listOf("uk-feed-1", "uk-feed-2"), tiers[0].candidates.map { it.stream.name })
        assertEquals(listOf("au-720-high", "au-720-low"), tiers[1].candidates.map { it.stream.name })
    }

    @Test
    fun abbreviatedTeamNamesMatchCurrentFixture() {
        val title = "Everton vs. Manchester City"
        assertTrue(matchesLiveEventTitle(title, "Kaizu | Everton vs Man City @ Dec 29 9:10 PM :Viaplay"))
        assertTrue(matchesLiveEventTitle(title, "Kaizu | AU (STAN 37) | Everton v Manchester City Premier League"))
        assertFalse(matchesLiveEventTitle(title, "Kaizu | AU (STAN 37) | Brentford v Crystal Palace Premier League"))
        assertFalse(matchesLiveEventTitle(title, "Kaizu | Peterborough vs Wycombe @ Dec 26 3:55 PM :Viaplay"))
        assertFalse(matchesLiveEventTitle(title, "Kaizu | Everton vs Arsenal @ Dec 29 9:10 PM :Viaplay"))
        assertFalse(matchesLiveEventTitle(title, "Kaizu | NHL On The Fly @ Dec 26 6:00 PM :Viaplay"))
    }

    @Test
    fun theLadderEndsAtTheStreamTheUserOpened() {
        val chosen = stream("chosen", "1280x720 · ~5.4 Mbps")
        val ladder = liveStreamLadder(
            chosen = chosen.toLiveStreamOption()!!,
            streams = listOf(
                stream("heavier", "1920x1080 · ~9.0 Mbps"),
                chosen,
                stream("almost the same", "1280x720 · ~5.0 Mbps"),
                stream("medium", "960x540 · ~2.6 Mbps"),
                stream("medium, another channel", "960x540 · ~2.6 Mbps"),
                stream("light", "640x360 · ~1.1 Mbps"),
                stream("no label", "Backup"),
            ),
        )

        assertEquals(listOf("light", "medium", "chosen"), ladder.map { it.stream.name })
    }

    @Test
    fun streamsThatFailedOrCannotSimplyBeOpenedAreLeftOut() {
        val chosen = stream("chosen", "~5.4 Mbps")
        val ladder = liveStreamLadder(
            chosen = chosen.toLiveStreamOption()!!,
            streams = listOf(
                stream("failed", "~2.0 Mbps"),
                stream("torrent", "~1.5 Mbps").copy(infoHash = "a".repeat(40)),
                stream("website", "~1.2 Mbps").copy(url = null, externalUrl = "https://example.com/watch"),
                stream("light", "~1.0 Mbps"),
            ),
            excludedUrls = setOf("https://example.com/failed"),
        )

        assertEquals(listOf("light", "chosen"), ladder.map { it.stream.name })
    }

    private fun stream(id: String, title: String) = StreamItem(
        name = id,
        description = title,
        url = "https://example.com/$id",
        addonName = "Nuvio Live Sports",
        addonId = "nuvio-sports",
    )
}
