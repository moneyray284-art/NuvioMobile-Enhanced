package com.nuvio.app.features.player

import com.nuvio.app.features.streams.StreamBadge
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CinemaBadgeModeTest {
    private val sampleQualityPills = listOf("4K", "Dolby Vision", "Dolby Atmos", "REMUX", "HEVC")

    private val sampleFusionBadges = listOf(
        StreamBadge(name = "4K", imageURL = "https://example.com/4k.png"),
        StreamBadge(name = "1080p", imageURL = "https://example.com/1080p.png"),
        StreamBadge(name = "Dolby Vision", imageURL = "https://example.com/dv.png"),
        StreamBadge(name = "HDR10", imageURL = "https://example.com/hdr10.png"),
        StreamBadge(name = "Atmos", imageURL = "https://example.com/atmos.png"),
        StreamBadge(name = "7.1", imageURL = "https://example.com/71.png"),
        StreamBadge(name = "REMUX", imageURL = "https://example.com/remux.png"),
        StreamBadge(name = "HEVC", imageURL = "https://example.com/hevc.png"),
        StreamBadge(name = "English", imageURL = "https://example.com/eng.png"),
    )

    @Test
    fun `fromStorageId resolves all modes, migrates legacy fusion ids, and defaults unknown to AUTO`() {
        CinemaBadgeMode.entries.forEach { mode ->
            assertEquals(mode, CinemaBadgeMode.fromStorageId(mode.storageId))
            assertEquals(mode, CinemaBadgeMode.fromStorageId("  ${mode.storageId.uppercase()}  "))
        }
        assertEquals(CinemaBadgeMode.FUSION, CinemaBadgeMode.fromStorageId("fusion_compact"))
        assertEquals(CinemaBadgeMode.FUSION, CinemaBadgeMode.fromStorageId("fusion_all"))
        assertEquals(CinemaBadgeMode.AUTO, CinemaBadgeMode.fromStorageId(null))
        assertEquals(CinemaBadgeMode.AUTO, CinemaBadgeMode.fromStorageId(""))
        assertEquals(CinemaBadgeMode.AUTO, CinemaBadgeMode.fromStorageId("unknown_mode"))
    }

    @Test
    fun `CinemaBadgeLimit fromStorageId resolves all values and defaults unknown to FOUR`() {
        CinemaBadgeLimit.entries.forEach { limit ->
            assertEquals(limit, CinemaBadgeLimit.fromStorageId(limit.storageId))
            assertEquals(limit, CinemaBadgeLimit.fromStorageId(" ${limit.storageId.uppercase()} "))
        }
        assertEquals(CinemaBadgeLimit.FOUR, CinemaBadgeLimit.fromStorageId(null))
        assertEquals(CinemaBadgeLimit.FOUR, CinemaBadgeLimit.fromStorageId("99"))
    }

    @Test
    fun `cinemaPlaybackQualityPills excludes channels and prioritizes resolution, HDR, audio, source, codec`() {
        val pills = cinemaPlaybackQualityPills(
            videoWidth = 3840,
            videoHeight = 2160,
            mediaInfo = PlayerMediaInfo(
                videoCodec = "HEVC",
                audioChannels = 8,
            ),
            selectedAudioTrack = null,
            sourceMetadata = listOf("Dune.Part.Two.2024.2160p.UHD.BluRay.REMUX.DV.TrueHD.Atmos.7.1.HEVC"),
        )
        assertEquals(listOf("4K", "Dolby Vision", "Dolby Atmos", "REMUX", "HEVC"), pills)
        assertFalse(pills.contains("7.1"))
    }

    @Test
    fun `AUTO uses ranked Fusion badges up to limit and falls back to limited text pills`() {
        val withFusionFour = resolveCinemaBadges(
            mode = CinemaBadgeMode.AUTO,
            limit = CinemaBadgeLimit.FOUR,
            playerBadges = sampleFusionBadges,
            qualityPills = sampleQualityPills,
        )
        assertTrue(withFusionFour.qualityPills.isEmpty())
        assertEquals(listOf("4K", "Dolby Vision", "Atmos", "REMUX"), withFusionFour.badges.map { it.name })

        val withFusionFive = resolveCinemaBadges(
            mode = CinemaBadgeMode.AUTO,
            limit = CinemaBadgeLimit.FIVE,
            playerBadges = sampleFusionBadges,
            qualityPills = sampleQualityPills,
        )
        assertEquals(listOf("4K", "Dolby Vision", "Atmos", "REMUX", "HEVC"), withFusionFive.badges.map { it.name })

        val withoutFusionThree = resolveCinemaBadges(
            mode = CinemaBadgeMode.AUTO,
            limit = CinemaBadgeLimit.THREE,
            playerBadges = emptyList(),
            qualityPills = sampleQualityPills,
        )
        assertEquals(listOf("4K", "Dolby Vision", "Dolby Atmos"), withoutFusionThree.qualityPills)
        assertTrue(withoutFusionThree.badges.isEmpty())
    }

    @Test
    fun `TEXT_PILLS respects limit and ignores Fusion badges`() {
        val limited = resolveCinemaBadges(
            mode = CinemaBadgeMode.TEXT_PILLS,
            limit = CinemaBadgeLimit.TWO,
            playerBadges = sampleFusionBadges,
            qualityPills = sampleQualityPills,
        )
        assertEquals(listOf("4K", "Dolby Vision"), limited.qualityPills)
        assertTrue(limited.badges.isEmpty())

        val all = resolveCinemaBadges(
            mode = CinemaBadgeMode.TEXT_PILLS,
            limit = CinemaBadgeLimit.ALL,
            playerBadges = sampleFusionBadges,
            qualityPills = sampleQualityPills,
        )
        assertEquals(sampleQualityPills, all.qualityPills)
    }

    @Test
    fun `FUSION respects limit, shows all matched badges on ALL, and does not fall back to text pills`() {
        val all = resolveCinemaBadges(
            mode = CinemaBadgeMode.FUSION,
            limit = CinemaBadgeLimit.ALL,
            playerBadges = sampleFusionBadges,
            qualityPills = sampleQualityPills,
        )
        assertTrue(all.qualityPills.isEmpty())
        assertEquals(sampleFusionBadges, all.badges)

        val limited = resolveCinemaBadges(
            mode = CinemaBadgeMode.FUSION,
            limit = CinemaBadgeLimit.THREE,
            playerBadges = sampleFusionBadges,
            qualityPills = sampleQualityPills,
        )
        assertEquals(listOf("4K", "Dolby Vision", "Atmos"), limited.badges.map { it.name })

        val empty = resolveCinemaBadges(
            mode = CinemaBadgeMode.FUSION,
            limit = CinemaBadgeLimit.FOUR,
            playerBadges = emptyList(),
            qualityPills = sampleQualityPills,
        )
        assertTrue(empty.qualityPills.isEmpty())
        assertTrue(empty.badges.isEmpty())
    }

    @Test
    fun `OFF hides both text pills and Fusion badges regardless of limit`() {
        val resolved = resolveCinemaBadges(
            mode = CinemaBadgeMode.OFF,
            limit = CinemaBadgeLimit.ALL,
            playerBadges = sampleFusionBadges,
            qualityPills = sampleQualityPills,
        )
        assertTrue(resolved.qualityPills.isEmpty())
        assertTrue(resolved.badges.isEmpty())
    }
}
