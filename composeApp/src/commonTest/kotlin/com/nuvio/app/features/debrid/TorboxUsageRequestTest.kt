package com.nuvio.app.features.debrid

import kotlin.test.Test
import kotlin.test.assertEquals

class TorboxUsageRequestTest {
    @Test
    fun `user stats request uses documented daily bandwidth grouping parameter`() {
        assertEquals(
            "https://api.torbox.app/v1/api/user/stats?general=true&bandwidth=true&bandwidth_grouping=day",
            torboxUserStatsUrl("https://api.torbox.app"),
        )
    }
}