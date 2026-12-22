package com.nuvio.app.features.player

import com.nuvio.app.features.streams.StreamItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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

    private fun stream(name: String, label: String) = StreamItem(
        name = name,
        description = label,
        url = "https://example.com/$name",
        addonName = "Addon",
        addonId = "addon",
    )
}
