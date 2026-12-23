package com.nuvio.app.features.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MpvStartPositionTest {
    @Test
    fun aPositionIsGivenInSeconds() {
        assertEquals("+2416.007", mpvStartPosition(2_416_007L, null))
        assertEquals("+0.250", mpvStartPosition(250L, 0.5f))
    }

    @Test
    fun aShareOfTheRunningTimeIsGivenInPercent() {
        assertEquals("37.50%", mpvStartPosition(null, 0.375f))
        assertEquals("4.05%", mpvStartPosition(0L, 0.0405f))
    }

    @Test
    fun withoutEitherItOpensAtTheBeginning() {
        assertNull(mpvStartPosition(null, null))
        assertNull(mpvStartPosition(0L, 0f))
        assertNull(mpvStartPosition(-5L, 1f))
    }
}
