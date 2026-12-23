package com.nuvio.app.features.player

import android.app.Application
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.test.junit4.createComposeRule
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

    private val stage = checkNotNull(sideStageLayout(844.dp, 390.dp, 59.dp, 59.dp, 0.dp, 21.dp, 16f / 9f))
    private var shown by mutableStateOf<SideStageLayout?>(null)
    private var canGlide by mutableStateOf(true)
    private val widths = mutableListOf<Int>()
    private var left = 0f
    private lateinit var glide: FilmGlide

    private fun start() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Box(Modifier.size(844.dp, 390.dp)) {
                glide = rememberFilmGlide(shown, 844.dp, 390.dp, canGlide)
                counted++
                Box(
                    Modifier.glidingFilm(glide).onGloballyPositioned {
                        if (widths.lastOrNull() != it.size.width) widths += it.size.width
                        left = it.positionInParent().x
                    },
                ) { Box(Modifier.fillMaxSize()) }
            }
        }
        compose.mainClock.advanceTimeBy(64)
    }

    private var counted = 0

    private fun change(block: () -> Unit) {
        compose.runOnUiThread(block)
        Snapshot.sendApplyNotifications()
        advance(48)
    }

    private fun advance(millis: Long) = compose.mainClock.advanceTimeBy(millis)

    @Test
    fun theFilmGlidesThereAndBackWithoutComposingAgain() {
        start()
        assertEquals(listOf(844), widths)
        assertTrue(glide.isFull)

        change { shown = stage }
        val composedAtStart = counted
        assertTrue(glide.isMoving && !glide.isFull)
        advance(180)
        val halfway = widths.last()
        assertTrue(halfway in (stage.video.width.value.toInt() + 1)..843, "$widths")
        assertEquals(composedAtStart, counted)
        advance(400)
        assertFalse(glide.isMoving || glide.isFull)
        assertEquals(stage.video.width.value.toInt(), widths.last(), "$widths")
        assertTrue(widths.size > 8 && widths == widths.sortedDescending(), "$widths")
        assertTrue(abs(left - stage.video.x.value) <= 1f)

        change { shown = null }
        advance(600)
        assertTrue(glide.isFull)
        assertEquals(844, widths.last())
    }

    @Test
    fun closingHalfwayTurnsAroundFromWhereTheFilmIs() {
        start()
        change { shown = stage }
        advance(150)
        val before = widths.last()
        change { shown = null }
        assertTrue(abs(widths.last() - before) < 120, "$widths")
        assertEquals(glide.full, glide.drawnFor)
        advance(600)
        assertTrue(glide.isFull)
    }

    /** On the phone, building the panel holds up the first frame for 84 ms. */
    @Test
    fun aHeldUpFrameDoesNotMakeTheFilmJump() = runBlocking {
        val full = SideStageRect(0.dp, 0.dp, 844.dp, 390.dp)
        val aside = nextFilmGlide(nextFilmGlide(null, full, full, true), stage.video, full, true)
        val controls = TargetBasedAnimation(aside.controlsLeave, Float.VectorConverter, 1f, 0f)
        val frames = BroadcastFrameClock()
        var now = 0L
        fun frame(millis: Long) {
            now += millis * 1_000_000L
            frames.sendFrame(now)
        }
        val move = launch(Dispatchers.Unconfined + frames) { aside.move(340) }
        frame(0)
        frame(84)
        val way = full.width - stage.video.width
        assertTrue(full.width - aside.rect.width < way * 0.25f, "The film jumps to ${aside.rect.width}")
        assertTrue(controls.getValueFromNanos(now) > 0.7f, "The shade goes at once and the picture flashes")
        repeat(5) { frame(16) }
        assertEquals(0f, controls.getValueFromNanos(now))
        assertTrue(aside.isMoving)
        repeat(20) { frame(16) }
        assertEquals(stage.video, aside.rect)
        assertFalse(aside.isMoving)
        move.join()
    }

    @Test
    fun pictureInPictureDoesNotWaitForTheGlide() {
        start()
        change { shown = stage }
        advance(600)
        change {
            canGlide = false
            shown = null
        }
        assertTrue(glide.isFull)
        assertEquals(844, widths.last())
    }

    @Test
    fun aTurnedScreenPutsTheFilmThereAtOnce() {
        val upright = SideStageRect(0.dp, 0.dp, 390.dp, 844.dp)
        val previous = nextFilmGlide(null, stage.video, SideStageRect(0.dp, 0.dp, 844.dp, 390.dp), true)
        assertFalse(previous.isMoving)
        assertFalse(nextFilmGlide(previous, upright, upright, true).isMoving)
    }

    @Test
    fun thePictureKeepsItsPlaceInTheFilm() {
        val full = SideStageRect(0.dp, 0.dp, 844.dp, 390.dp)
        val there = nextFilmGlide(nextFilmGlide(null, full, full, true), stage.video, full, true)
        // Drawn with bars left and right: the picture has the full height, so it has to cover the small film.
        assertEquals(PlayerSurfaceGlide.FillWithPicture, there.surfaceGlide(PlayerResizeMode.Fit))
        // Zoomed in, there is nothing above and below to show, so that would be black.
        assertEquals(PlayerSurfaceGlide.FillWithPicture, there.surfaceGlide(PlayerResizeMode.Zoom))

        val arrived = nextFilmGlide(null, stage.video, full, true)
        assertNull(arrived.surfaceGlide(PlayerResizeMode.Fit))
        val back = nextFilmGlide(arrived, full, full, true)
        assertEquals(PlayerSurfaceGlide.FitPicture, back.surfaceGlide(PlayerResizeMode.Fit))
        assertEquals(PlayerSurfaceGlide.FillWithPicture, back.surfaceGlide(PlayerResizeMode.Fill))
    }
}
