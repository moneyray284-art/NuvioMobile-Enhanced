package com.nuvio.app.features.player

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.glass.PanelArtwork
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w844dp-h390dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayerSideStageUiTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var view: View
    private val stage = checkNotNull(sideStageLayout(844.dp, 390.dp, 59.dp, 59.dp, 0.dp, 21.dp, 16f / 9f))
    private val glide =
        nextFilmGlide(null, stage.video, SideStageRect(0.dp, 0.dp, 844.dp, 390.dp), canGlide = true)
    private var playPauseTaps = 0
    private var dismissals = 0

    /** Red stands for the video, green for the title's picture. */
    private fun openStage() {
        val picture = Bitmap.createBitmap(40, 22, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF00FF00.toInt()) }
        val artwork = PanelArtwork(picture.asImageBitmap(), ColorMatrix().apply { setToScale(0.5f, 0.5f, 0.5f, 1f) })
        compose.setContent {
            view = LocalView.current
            MaterialTheme {
                Box(Modifier.size(844.dp, 390.dp)) {
                    // The film's own view is larger than its place. What is drawn around it covers the rest.
                    Box(Modifier.fillMaxSize().background(Color.Red))
                    SideStageBackdrop(glide = glide, artwork = artwork, modifier = Modifier.fillMaxSize())
                    CompositionLocalProvider(
                        LocalPlayerPanelArtwork provides artwork,
                        LocalPlayerSideStage provides stage,
                    ) {
                        PlayerSidePanel(visible = true, onDismiss = { dismissals++ }, titleArtwork = true) {
                            Box(Modifier.fillMaxSize())
                        }
                    }
                    SideStageInfo(
                        layout = stage,
                        title = "The Title",
                        subtitle = "S1E4",
                        isPlaying = true,
                        isLoading = false,
                        positionMs = { 60_000L },
                        snapshot = { PlayerPlaybackSnapshot(durationMs = 600_000L) },
                        onScrubChange = {},
                        onScrubFinished = {},
                        onTogglePlayback = { playPauseTaps++ },
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun pixel(x: Float, y: Float): Color {
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { view.draw(Canvas(bitmap)) }
        return Color(bitmap.getPixel(x.toInt(), y.toInt()))
    }

    private fun SideStageRect.center() = pixel((x + width / 2f).value, (y + height / 2f).value)

    @Test
    fun theVideoIsNotCoveredOrDimmedAndThePictureShowsThroughThePanel() {
        openStage()

        assertEquals(Color.Red, stage.video.center())
        assertEquals(Color.Red, pixel(stage.video.x.value + 6f, stage.video.y.value + 6f))
        val corner = pixel(stage.video.x.value + 1f, stage.video.y.value + 1f)
        assertTrue(corner.red < 0.2f && corner.green > 0.4f, "The corner of the film is not round, was $corner")
        val around = pixel(844f - 20f, 195f)
        val panel = stage.panel.center()
        assertEquals(0.5f, around.green, 0.02f)
        assertTrue(panel.green in 0.2f..0.4f && panel.green > panel.red * 1.5f, "see-through panel, was $panel")
    }

    @Test
    fun playPauseWorksWhileThePanelIsOpen() {
        openStage()

        compose.onNodeWithText("The Title").assertExists()
        compose.onNodeWithText("-09:00").assertExists()
        compose.onNodeWithContentDescription("Pause").performClick()
        assertEquals(1, playPauseTaps)
        assertEquals(0, dismissals)
    }
}
