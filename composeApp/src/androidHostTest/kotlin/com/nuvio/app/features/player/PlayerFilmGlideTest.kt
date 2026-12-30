package com.nuvio.app.features.player

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w844dp-h390dp-mdpi")
class PlayerFilmGlideTest {
    @get:Rule val compose = createComposeRule()

    private val full = SideStageRect(0.dp, 0.dp, 844.dp, 390.dp)
    private val stage = checkNotNull(sideStageLayout(844.dp, 390.dp, 59.dp, 59.dp, 0.dp, 21.dp, 16f / 9f))
    private var panel by mutableStateOf<String?>(null)
    private var canGlide by mutableStateOf(true)
    private var small: PlayerSmallFilm? = null
    private var composed = 0
    private var subtitleMeasured = 0
    private lateinit var subtitle: LayoutCoordinates
    private var leaves = false
    private var panelComposed = 0
    private var taps = 0
    private var behindTaps = 0
    private lateinit var panelAt: LayoutCoordinates
    private lateinit var stripAt: LayoutCoordinates
    private var stripLayout: SideStageLayout? = null
    private val dismissed = mutableListOf<String>()
    private lateinit var glide: FilmGlide

    /** Like the player: what is open decides where the film is. */
    private fun start(stage: SideStageLayout = this.stage, full: SideStageRect = this.full, rightToLeft: Boolean = false) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val direction = if (rightToLeft) LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(LocalLayoutDirection provides direction) { Player(stage, full) }
        }
        advance(64)
    }

    @Composable
    private fun Player(stage: SideStageLayout, full: SideStageRect) {
        MaterialTheme {
            Box(Modifier.size(full.width, full.height)) {
                val onStage = stage.takeIf { panel != null }
                glide = rememberFilmGlide(onStage, full.width, full.height, canGlide)
                small = rememberSmallFilm(glide, Color.Black)
                composed++
                small?.let { film ->
                    Box(
                        Modifier.onSmallFilm(film)
                            .layout { measurable, constraints ->
                                subtitleMeasured++
                                val placeable = measurable.measure(constraints)
                                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                            }
                            .onGloballyPositioned { subtitle = it },
                    )
                }
                // The player's own buttons.
                Box(Modifier.fillMaxSize().clickable { behindTaps++ })
                CompositionLocalProvider(LocalFilmGlide provides glide, LocalPlayerSideStage provides onStage) {
                    listOf("Sources", "Audio").forEach { name ->
                        PlayerSidePanel(visible = panel == name, onDismiss = { dismissed += name; panel = null }) {
                            Box(
                                Modifier.fillMaxSize().testTag(name)
                                    .onGloballyPositioned { if (panel == name) panelAt = it }
                                    .clickable { taps++ },
                            ) {
                                SideEffect { panelComposed++ }
                                Text(name)
                            }
                        }
                    }
                    BesideFilm(onStage) { layout, leaving ->
                        stripLayout = layout
                        leaves = leaving
                        Box(
                            Modifier.belowFilm(layout).sideStageRect(layout.info).testTag("strip")
                                .onGloballyPositioned { stripAt = it },
                        )
                    }
                }
            }
        }
    }

    private fun change(block: () -> Unit) {
        compose.runOnUiThread(block)
        Snapshot.sendApplyNotifications()
        // One frame to notice it, one to compose it.
        advance(32)
    }

    private fun advance(millis: Long) = compose.mainClock.advanceTimeBy(millis)

    /** The widths of the film for as long as it moves, one for each frame. */
    private fun untilItStands(): List<Float> = buildList {
        add(glide.rect.width.value)
        repeat(90) {
            if (glide.isMoving) {
                advance(16)
                add(glide.rect.width.value)
            }
        }
        assertFalse(glide.isMoving, "Still moving after ${size * 16} ms")
    }

    private fun assertGone(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).assertCountEquals(0)
    private fun assertThere(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).assertCountEquals(1)

    @Test
    fun theFilmGoesThereAndBackWithoutComposingOrMeasuringAgain() {
        start()
        assertTrue(glide.isFull)
        assertNull(small)

        change { panel = "Sources" }
        assertTrue(glide.isMoving && small?.isMoving == true)
        advance(32)
        val composedAtStart = composed
        val measuredAtStart = subtitleMeasured
        advance(160)
        assertEquals(composedAtStart, composed)
        assertEquals(measuredAtStart, subtitleMeasured)
        val there = untilItStands()
        assertTrue(there.size * 16 < 600, "It takes ${there.size * 16} ms more")
        assertEquals(there.sortedDescending(), there)
        assertEquals(stage.video, glide.rect)
        assertTrue(glide.standsAside && small?.isMoving == false)
        assertEquals(DpSize(stage.video.width, stage.video.height), small?.size)
        assertEquals(stage.video.x.value, subtitle.boundsInRoot().left, 1f)
        assertEquals(stage.video.run { (y + height).value }, subtitle.boundsInRoot().bottom, 1f)

        change { panel = null }
        val back = untilItStands()
        assertEquals(back.sorted(), back)
        assertTrue(glide.isFull)
        assertEquals(full, glide.rect)
        assertNull(small)
    }

    /** Before and after the way the subtitles are laid out for the whole screen, and in between for the small film. */
    @Test
    fun theSubtitlesNeverJumpToAnotherSize() {
        fun textScale(): Float {
            val laidOutFor = checkNotNull(small).size.height
            return subtitleScale(laidOutFor) * subtitle.boundsInRoot().height / laidOutFor.value
        }
        start()
        val whole = subtitleScale(390.dp)
        val aside = subtitleScale(stage.video.height)
        change { panel = "Sources" }
        assertTrue(glide.isMoving && glide.aside < 0.1f, "At ${glide.aside}")
        assertEquals(whole, textScale(), 0.03f)
        untilItStands()
        assertEquals(aside, textScale(), 0.01f)

        change { panel = null }
        assertTrue(glide.isMoving && glide.aside > 0.9f, "At ${glide.aside}")
        assertEquals(aside, textScale(), 0.06f)
        while (glide.aside > 0.01f) advance(16)
        assertTrue(glide.isMoving)
        assertEquals(whole, textScale(), 0.01f)
        assertEquals(390f, subtitle.boundsInRoot().bottom, 3f)
        assertEquals(422f, subtitle.boundsInRoot().center.x, 3f)
    }

    @Test
    fun closingHalfwayTurnsAroundWithoutAJump() {
        start()
        change { panel = "Sources" }
        val way = mutableListOf(glide.rect.width.value)
        repeat(6) { advance(16); way += glide.rect.width.value }
        compose.runOnUiThread { panel = null }
        Snapshot.sendApplyNotifications()
        while (!glide.goesBack) { advance(16); way += glide.rect.width.value }
        assertTrue(glide.aside in 0.3f..0.9f, "At ${glide.aside}")
        way += untilItStands().drop(1)
        val steps = way.zipWithNext { a, b -> b - a }
        // The film still has its speed when it turns, so no step is much unlike the one before.
        val changes = steps.zipWithNext { a, b -> abs(b - a) }
        assertTrue(changes.max() < 40f, "The film jerks: $steps")
        assertTrue(abs(steps.last()) < 0.5f, "The film snaps into place: $steps")
        assertEquals(full, glide.rect)
    }

    private fun arrived() = nextFilmGlide(null, stage.video, full, canGlide = true)
    private fun back(after: FilmGlide) = nextFilmGlide(after, full, full, canGlide = true)

    /** Sends [frames], in milliseconds after each other, and looks at the film after each. */
    private fun run(glide: FilmGlide, frames: List<Long>, look: (FilmGlide) -> Unit = {}) = runBlocking {
        val clock = BroadcastFrameClock()
        val move = launch(Dispatchers.Unconfined + clock) { glide.move() }
        var now = 1_000_000_000L
        frames.forEach {
            now += it * 1_000_000L
            clock.sendFrame(now)
            look(glide)
        }
        move.cancel()
    }

    /** On the phone, building the panel holds up the first frame for 84 ms. */
    @Test
    fun aHeldUpFrameDoesNotMakeTheFilmJump() {
        val aside = nextFilmGlide(nextFilmGlide(null, full, full, true), stage.video, full, true)
        val seen = mutableListOf<Float>()
        run(aside, listOf(0L, 84L, 8L, 8L, 200L, 8L) + List(90) { 8L }) { seen += it.aside }
        assertEquals(0f, seen[0])
        assertTrue(seen[1] < 0.06f, "The film jumps to ${seen[1]}")
        assertTrue(seen.zipWithNext { a, b -> b - a }.max() < 0.12f, "$seen")
        assertEquals(stage.video, aside.rect)
        assertFalse(aside.isMoving)
    }

    @Test
    fun theFilmLooksTheSameAtEverySpeedOfTheScreen() {
        fun after(step: Long): Float {
            val glide = nextFilmGlide(nextFilmGlide(null, full, full, true), stage.video, full, true)
            run(glide, listOf(0L) + List((160 / step).toInt()) { step })
            return glide.aside
        }
        assertEquals(after(16), after(8), 0.001f)
    }

    @Test
    fun pictureInPictureDoesNotWaitForTheGlide() {
        start()
        change { panel = "Sources" }
        advance(700)
        change {
            canGlide = false
            panel = null
        }
        assertTrue(glide.isFull)
        assertEquals(full, glide.rect)
        assertGone("Sources")
        assertGone("strip")
    }

    @Test
    fun aTurnedScreenPutsTheFilmThereAtOnce() {
        val upright = SideStageRect(0.dp, 0.dp, 390.dp, 844.dp)
        assertFalse(nextFilmGlide(arrived(), upright, upright, true).isMoving)
    }

    @Test
    fun theFilmFollowsTheFingerAndGoesBackOnlyFarOrFastEnough() {
        arrived().run {
            pull(0.3f)
            assertEquals(0.7f, aside, 0.001f)
            assertTrue(isHeld && isMoving && !standsAside)
            assertFalse(letGo(0f))
            run(this, listOf(0L) + List(90) { 8L })
            assertTrue(standsAside)
            assertEquals(stage.video, rect)
        }
        arrived().run {
            pull(0.5f)
            assertTrue(letGo(0f))
        }
        arrived().run {
            pull(0.1f)
            assertTrue(letGo(4f), "A quick swipe is enough")
        }
        arrived().run {
            pull(0.5f)
            assertFalse(letGo(-4f), "Thrown back to its place")
        }
        arrived().run {
            pull(-1f)
            assertEquals(1.12f, aside, 0.001f)
            pull(1f)
            assertEquals(1f, aside, 0.001f)
        }
    }

    @Test
    fun aQuickSwipeNeverMakesTheFilmLargerThanTheScreen() {
        val pulled = arrived()
        pulled.pull(0.2f)
        assertTrue(pulled.letGo(30f))
        val back = back(pulled)
        run(back, listOf(0L) + List(90) { 8L }) {
            assertTrue(it.rect.width <= full.width && it.rect.height <= full.height && it.rect.x >= 0.dp, "${it.rect}")
        }
        assertTrue(back.isFull)
    }

    @Test
    fun theButtonsOfThePlayerAndTheStageAreNeverThereTogether() {
        val glide = arrived()
        repeat(101) {
            assertTrue(glide.controlsAlpha == 0f || glide.stageAlpha == 0f, "Both at ${glide.aside}")
            assertEquals(glide.showsStage, glide.stageAlpha > 0f)
            glide.pull(0.01f)
        }
        assertEquals(1f, glide.controlsAlpha, 0.001f)
    }

    @Test
    fun thePanelAndTheStripLeaveWithTheFilm() {
        start()
        change { panel = "Sources" }
        advance(700)
        assertThere("Sources")
        assertFalse(leaves)
        change { panel = null }
        assertThere("Sources")
        assertThere("strip")
        assertTrue(leaves)
        assertEquals(stage, stripLayout)
        // The strip is gone before the player's own buttons come, and the panel as soon as it is out of the screen.
        while (glide.showsStage) advance(16)
        advance(48)
        assertTrue(glide.isMoving)
        assertGone("strip")
        assertThere("Sources")
        while (glide.showsPanel(stage)) advance(16)
        advance(48)
        assertTrue(glide.isMoving)
        assertGone("Sources")
    }

    /** Goes there and back and looks at every frame in which the film moves. */
    private fun thereAndBack(look: (film: SideStageRect) -> Unit) {
        listOf("Sources", null).forEach { open ->
            change { panel = open }
            assertTrue(glide.isMoving)
            var frames = 0
            while (glide.isMoving) {
                if (panelAt.isAttached) {
                    look(glide.rect)
                    frames++
                }
                advance(16)
            }
            assertTrue(frames > 8, "Only $frames frames with the panel")
        }
    }

    @Test
    fun thePanelHangsOnTheEdgeOfTheFilmAllTheWay() {
        start()
        thereAndBack { film ->
            val gap = stage.panel.x - stage.video.x - stage.video.width
            assertEquals((film.x + film.width + gap).value, panelAt.positionInRoot().x, 0.6f)
            assertEquals(stage.panel.y.value, panelAt.positionInRoot().y, 0.6f)
            if (glide.showsStage && stripAt.isAttached) {
                val below = stage.info.y - stage.video.y - stage.video.height
                assertEquals((film.y + film.height + below).value, stripAt.positionInRoot().y, 0.6f)
                assertEquals(film.x.value, stripAt.positionInRoot().x, 0.6f)
            }
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun uprightThePanelComesFromBelowWithTheFilm() {
        val whole = SideStageRect(0.dp, 0.dp, 390.dp, 844.dp)
        val upright = checkNotNull(sideStageLayout(390.dp, 844.dp, 0.dp, 0.dp, 59.dp, 34.dp, 16f / 9f))
        start(upright, whole)
        thereAndBack { film ->
            val gap = upright.panel.y - upright.video.y - upright.video.height
            assertEquals((film.y + film.height + gap).value, panelAt.positionInRoot().y, 0.6f)
            assertEquals(upright.panel.x.value, panelAt.positionInRoot().x, 0.6f)
            // The title and the buttons keep their place between the two.
            if (glide.showsStage && stripAt.isAttached) {
                val strip = stripAt.positionInRoot().y
                assertEquals((upright.panel.y - upright.info.y).value, panelAt.positionInRoot().y - strip, 0.6f)
                assertEquals(upright.info.x.value, stripAt.positionInRoot().x, 0.6f)
            }
        }
        assertGone("Sources")
    }

    @Test
    fun fromRightToLeftThePanelComesFromTheOtherSide() {
        start(rightToLeft = true)
        thereAndBack { film ->
            val gap = stage.panel.x - stage.video.x - stage.video.width
            val end = panelAt.positionInRoot().x + panelAt.size.width
            assertEquals(844f - (film.x + film.width + gap).value, end, 0.6f)
        }
    }

    /** The list is built before anything moves. After that the panel is only drawn at another place. */
    @Test
    fun thePanelIsNotComposedAgainWhileItMoves() {
        start()
        change { panel = "Sources" }
        assertTrue(glide.aside < 0.05f, "At ${glide.aside}")
        var before = panelComposed
        assertTrue(before > 0)
        fun whileItMoves() {
            while (true) {
                advance(16)
                if (!glide.isMoving) break
                assertEquals(before, panelComposed, "Composed again at ${glide.aside}")
            }
        }
        whileItMoves()
        advance(64)
        change { panel = null }
        before = panelComposed
        whileItMoves()
    }

    @Test
    fun aPanelOnItsWayOutCannotBeTappedAndDoesNotCoverTheButtons() {
        start()
        change { panel = "Sources" }
        advance(700)
        fun tap(x: Float) {
            compose.onRoot().performTouchInput { click(Offset(x, 200f)) }
            advance(16)
        }
        tap(600f)
        assertEquals(1, taps)
        change { panel = null }
        advance(32)
        assertTrue(glide.showsStage && panelAt.positionInRoot().x < 600f)
        tap(700f)
        assertEquals(1, taps, "The row was tapped again")
        while (glide.showsStage) advance(16)
        advance(16)
        assertTrue(panelAt.isAttached && panelAt.positionInRoot().x < 840f)
        assertEquals(0, behindTaps)
        tap(300f)
        assertEquals(1, behindTaps, "The panel is in the way of the player's buttons")
    }

    @Test
    fun theFilmCanBeTappedToCloseThePanelBeforeItStands() {
        start()
        change { panel = "Sources" }
        advance(64)
        assertTrue(glide.isMoving && glide.aside < 0.6f, "At ${glide.aside}")
        compose.onRoot().performTouchInput { click(Offset(100f, 100f)) }
        advance(32)
        assertEquals(listOf("Sources"), dismissed)
    }

    /** Halfway back there is already a panel, so the other one fades in instead of standing there at once. */
    @Test
    fun anotherPanelOpenedOnTheWayBackDoesNotPopIn() {
        start()
        change { panel = "Sources" }
        advance(700)
        change { panel = null }
        advance(80)
        assertTrue(glide.showsPanel(stage) && glide.aside < 0.9f)
        change { panel = "Audio" }
        assertThere("Audio")
        // It slides in by itself on top of the film's way, as when only the panel changes.
        val gap = stage.panel.x - stage.video.x - stage.video.width
        assertTrue(panelAt.positionInRoot().x > (glide.rect.x + glide.rect.width + gap).value + 10f)
        advance(900)
        assertTrue(glide.standsAside)
        assertGone("Sources")
        assertEquals(stage.panel.x.value, panelAt.positionInRoot().x, 0.6f)
    }

    /** In the whole screen's own places, because the panel moves away under the finger. */
    private fun swipe(frames: Int, step: Float, waits: Boolean) = compose.onRoot().performTouchInput {
        down(Offset(560f, 200f))
        repeat(frames) { moveBy(Offset(step, 0f), delayMillis = 8) }
        if (waits) {
            advanceEventTime(400)
            moveBy(Offset(0.1f, 0f))
        }
    }

    @Test
    fun thePanelStaysUnderTheFinger() {
        start()
        change { panel = "Sources" }
        advance(700)
        val from = panelAt.positionInRoot().x
        swipe(frames = 10, step = 10f, waits = true)
        advance(16)
        val first = panelAt.positionInRoot().x - from
        // All but the few dp it takes to tell a swipe from a tap.
        assertTrue(first in 75f..101f, "$first of 100")
        repeat(5) {
            compose.onRoot().performTouchInput { moveBy(Offset(12f, 0f)) }
            advance(16)
        }
        assertEquals(first + 60f, panelAt.positionInRoot().x - from, 0.6f)
        repeat(5) {
            compose.onRoot().performTouchInput { moveBy(Offset(-12f, 0f)) }
            advance(16)
        }
        assertEquals(first, panelAt.positionInRoot().x - from, 0.6f)
        compose.onRoot().performTouchInput { advanceEventTime(400); moveBy(Offset(0.1f, 0f)); up() }
        advance(700)
        assertTrue(glide.standsAside)
        assertEquals(emptyList(), dismissed)
    }

    @Test
    fun aQuickSwipeThrowsThePanelOutAtTheSpeedOfTheFinger() {
        start()
        change { panel = "Sources" }
        advance(700)
        compose.onRoot().performTouchInput { down(Offset(560f, 200f)) }
        repeat(6) {
            // The panel is drawn at its new place between the steps, as on the phone.
            compose.onRoot().performTouchInput { moveBy(Offset(20f, 0f), delayMillis = 16) }
            advance(16)
        }
        val before = panelAt.positionInRoot().x
        compose.onRoot().performTouchInput { up() }
        advance(48)
        assertEquals(listOf("Sources"), dismissed)
        assertTrue(panelAt.positionInRoot().x - before > 24f, "It hardly goes on: ${panelAt.positionInRoot().x - before}")
        untilItStands()
        assertTrue(glide.isFull)
        assertGone("Sources")
    }

    /** Upright the way is long. The finger needs no longer way than before. */
    @Test
    fun aLongWayDoesNotNeedALongSwipe() {
        arrived().run {
            pull(0.3f)
            assertTrue(letGo(0f, staysFrom = 0.73f))
        }
        arrived().run {
            pull(0.25f)
            assertFalse(letGo(0f, staysFrom = 0.73f))
        }
    }

    @Test
    fun anotherPanelTakesThePlaceWhileTheFilmStands() {
        start()
        change { panel = "Sources" }
        advance(700)
        change { panel = "Audio" }
        assertTrue(glide.standsAside)
        assertThere("Audio")
        advance(400)
        assertGone("Sources")
        assertThere("strip")
    }

    @Test
    fun swipingThePanelAwayBringsBackTheFilm() {
        start()
        change { panel = "Sources" }
        advance(700)
        compose.onNodeWithTag("Sources", useUnmergedTree = true).performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(9f, 0f)) }
        }
        advance(16)
        assertTrue(glide.isHeld && glide.aside in 0.6f..0.9f, "At ${glide.aside}")
        compose.onNodeWithTag("Sources", useUnmergedTree = true).performTouchInput {
            // Held still, so that this is no quick swipe.
            advanceEventTime(400)
            repeat(10) { moveBy(Offset(16f, 0f)) }
            advanceEventTime(400)
            moveBy(Offset(1f, 0f))
            up()
        }
        advance(32)
        assertEquals(listOf("Sources"), dismissed)
        untilItStands()
        assertTrue(glide.isFull)
        assertGone("Sources")
    }

    @Test
    fun aSmallSwipeLeavesThePanelOpen() {
        start()
        change { panel = "Sources" }
        advance(700)
        compose.onNodeWithTag("Sources", useUnmergedTree = true).performTouchInput {
            down(center)
            repeat(6) { moveBy(Offset(9f, 0f)) }
            advanceEventTime(400)
            moveBy(Offset(1f, 0f))
            up()
        }
        advance(16)
        assertFalse(glide.isHeld)
        untilItStands()
        assertTrue(glide.standsAside)
        assertEquals(emptyList(), dismissed)
        assertThere("Sources")
    }

    @Test
    fun theCornerIsRoundAndKeepsToItsPlace() {
        val rect = Rect(10f, 20f, 210f, 130f)
        val path = Path().apply { addSmoothCorners(rect, 14f) }
        val bounds = path.getBounds()
        listOf(bounds.left - rect.left, bounds.top - rect.top, bounds.right - rect.right, bounds.bottom - rect.bottom)
            .forEach { assertEquals(0f, it, 0.05f) }
        // As large as asked for, also where the film is too small for it.
        val glide = arrived()
        assertEquals(SideStageVideoCorner, glide.corner(55.dp))
        glide.pull(1f)
        assertEquals(55.dp, glide.corner(55.dp))
        assertEquals(rect, Path().apply { addSmoothCorners(rect, 0f) }.getBounds())
        assertTrue(Path().apply { addSmoothCorners(Rect(0f, 0f, 40f, 20f), 59f) }.getBounds().width <= 40.05f)
    }

    @Test
    fun theSmallFilmMarksItsReturnAsSoonAsThePanelCloses() {
        start()
        assertNull(small)

        change { panel = "Sources" }
        assertEquals(false, small?.isReturning)
        untilItStands()
        assertEquals(false, small?.isReturning)

        change { panel = null }
        assertTrue(glide.isMoving)
        assertEquals(true, small?.isReturning)

        // Opening another panel halfway back stops the return right away.
        change { panel = "Audio" }
        assertEquals(false, small?.isReturning)
        untilItStands()

        change { panel = null }
        assertEquals(true, small?.isReturning)
        untilItStands()
        assertTrue(glide.isFull)
        assertNull(small)
    }
}
