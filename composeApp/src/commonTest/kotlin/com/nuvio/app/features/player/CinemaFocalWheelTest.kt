package com.nuvio.app.features.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CinemaFocalWheelTest {

    @Test
    fun emptyListReturnsMinusOne() {
        val index = computeCinemaWheelFocalIndex(
            viewportStartOffset = 0,
            viewportEndOffset = 400,
            visibleItems = emptyList(),
            canScrollBackward = false,
            canScrollForward = false,
            itemCount = 0,
        )
        assertEquals(-1, index)
    }

    @Test
    fun topOfListLocksToFirstItem() {
        val visible = listOf(
            CinemaWheelItemSpan(index = 0, offset = 0, size = 70),
            CinemaWheelItemSpan(index = 1, offset = 72, size = 70),
            CinemaWheelItemSpan(index = 2, offset = 144, size = 120),
        )
        val index = computeCinemaWheelFocalIndex(
            viewportStartOffset = 0,
            viewportEndOffset = 400,
            visibleItems = visible,
            canScrollBackward = false,
            canScrollForward = true,
            itemCount = 8,
        )
        assertEquals(0, index)
    }

    @Test
    fun bottomOfListLocksToLastItem() {
        val visible = listOf(
            CinemaWheelItemSpan(index = 5, offset = 40, size = 80),
            CinemaWheelItemSpan(index = 6, offset = 124, size = 80),
            CinemaWheelItemSpan(index = 7, offset = 210, size = 90),
        )
        val index = computeCinemaWheelFocalIndex(
            viewportStartOffset = 0,
            viewportEndOffset = 400,
            visibleItems = visible,
            canScrollBackward = true,
            canScrollForward = false,
            itemCount = 8,
        )
        assertEquals(7, index)
    }

    @Test
    fun middleScrollPicksItemClosestToFocalAnchor() {
        // viewport 0..400 -> focalY = 112
        val visible = listOf(
            CinemaWheelItemSpan(index = 2, offset = 10, size = 50),   // center 35
            CinemaWheelItemSpan(index = 3, offset = 80, size = 70),   // center 115 -> nearest 112
            CinemaWheelItemSpan(index = 4, offset = 170, size = 70),  // center 205
        )
        val index = computeCinemaWheelFocalIndex(
            viewportStartOffset = 0,
            viewportEndOffset = 400,
            visibleItems = visible,
            canScrollBackward = true,
            canScrollForward = true,
            itemCount = 10,
        )
        assertEquals(3, index)
    }

    @Test
    fun clippedTopItemNeverHoldsFocus() {
        // index 2 is 70% clipped off the top edge (-70..30), so focus hands off to index 3
        val visible = listOf(
            CinemaWheelItemSpan(index = 2, offset = -70, size = 100),
            CinemaWheelItemSpan(index = 3, offset = 34, size = 70),
            CinemaWheelItemSpan(index = 4, offset = 110, size = 70),
        )
        val index = computeCinemaWheelFocalIndex(
            viewportStartOffset = 0,
            viewportEndOffset = 400,
            visibleItems = visible,
            canScrollBackward = true,
            canScrollForward = true,
            itemCount = 10,
            currentFocalIndex = 2,
            hysteresisPx = 20f,
        )
        assertEquals(3, index)
    }

    @Test
    fun hysteresisKeepsCurrentItemWithinDeadband() {
        // viewport 0..400 -> focalY = 112
        val visible = listOf(
            CinemaWheelItemSpan(index = 2, offset = 28, size = 70),   // center 63 -> dist 49
            CinemaWheelItemSpan(index = 3, offset = 118, size = 70),  // center 153 -> dist 41 (diff = 8 < 20)
        )
        val index = computeCinemaWheelFocalIndex(
            viewportStartOffset = 0,
            viewportEndOffset = 400,
            visibleItems = visible,
            canScrollBackward = true,
            canScrollForward = true,
            itemCount = 10,
            currentFocalIndex = 2,
            hysteresisPx = 20f,
        )
        assertEquals(2, index)
    }

    @Test
    fun tapScrollDeltaExpandsInPlaceWhenComfortablyVisible() {
        val visibleItem = CinemaWheelItemSpan(index = 2, offset = 90, size = 50)
        val delta = computeCinemaWheelTapScrollDelta(
            item = visibleItem,
            viewportStartOffset = 0,
            viewportEndOffset = 400,
            bottomReservePx = 96,
        )
        assertEquals(0f, delta)
    }

    @Test
    fun tapScrollDeltaNudgesOnlyNeededAmountNearEdges() {
        val nearBottom = CinemaWheelItemSpan(index = 5, offset = 310, size = 50) // bottom=360 > 304
        val bottomDelta = computeCinemaWheelTapScrollDelta(
            item = nearBottom,
            viewportStartOffset = 0,
            viewportEndOffset = 400,
            bottomReservePx = 96,
        )
        assertEquals(56f, bottomDelta)

        val clippedTop = CinemaWheelItemSpan(index = 1, offset = -24, size = 60)
        val topDelta = computeCinemaWheelTapScrollDelta(
            item = clippedTop,
            viewportStartOffset = 0,
            viewportEndOffset = 400,
            bottomReservePx = 96,
        )
        assertEquals(-24f, topDelta)

        val offscreenDelta = computeCinemaWheelTapScrollDelta(
            item = null,
            viewportStartOffset = 0,
            viewportEndOffset = 400,
            bottomReservePx = 96,
        )
        assertEquals(null, offscreenDelta)
    }

    @Test
    fun visualsKeepFocusedItemFullScaleAndFadeOuterItems() {
        val focused = computeCinemaWheelItemVisuals(
            itemCenterY = 144f,
            viewportStartOffset = 0,
            viewportEndOffset = 400,
            isFocused = true,
            isScrollInProgress = false,
        )
        val outer = computeCinemaWheelItemVisuals(
            itemCenterY = 340f,
            viewportStartOffset = 0,
            viewportEndOffset = 400,
            isFocused = false,
            isScrollInProgress = true,
        )
        assertEquals(1f, focused.scale)
        assertEquals(1f, focused.alpha)
        assertTrue(outer.scale < 1f)
        assertTrue(outer.alpha < 1f)
    }
}
