package com.nuvio.app.features.player

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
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
@Config(sdk = [34], application = Application::class, qualifiers = "w800dp-h360dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayerSidePanelArtworkTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var view: View

    /** Red stands for the video. The panel covers x from 500 to 800. */
    private fun openPanel(artwork: PanelArtwork?, titleArtwork: Boolean = true) {
        compose.setContent {
            view = LocalView.current
            MaterialTheme {
                CompositionLocalProvider(LocalPlayerPanelArtwork provides artwork) {
                    Box(Modifier.size(800.dp, 360.dp).background(Color.Red)) {
                        PlayerSidePanel(
                            visible = true,
                            onDismiss = {},
                            width = 300.dp,
                            titleArtwork = titleArtwork,
                        ) {
                            Box(Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun pixel(x: Int, y: Int): Color {
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { view.draw(Canvas(bitmap)) }
        return Color(bitmap.getPixel(x, y))
    }

    private fun greenPicture(): PanelArtwork {
        val bitmap = Bitmap.createBitmap(40, 22, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF00FF00.toInt()) }
        return PanelArtwork(bitmap.asImageBitmap(), ColorMatrix().apply { setToScale(0.5f, 0.5f, 0.5f, 1f) })
    }

    private fun assertDarkPanel() {
        val panel = pixel(650, 180)
        assertEquals(1f, panel.alpha)
        assertTrue(panel.red < 0.25f && panel.green < 0.25f, "dark panel, was $panel")
    }

    @Test
    fun thePanelShowsTheDimmedPictureAndNothingUnderIt() {
        openPanel(greenPicture())

        for ((x, y) in listOf(520 to 30, 650 to 180, 795 to 330)) {
            val panel = pixel(x, y)
            assertEquals(1f, panel.alpha)
            assertEquals(0f, panel.red, 0.01f)
            assertEquals(0.5f, panel.green, 0.01f)
        }
        val corner = pixel(501, 1)
        assertTrue(corner.red > corner.green, "rounded corner, was $corner")
        val beside = pixel(100, 180)
        assertTrue(beside.red in 0.6f..0.7f, "dimmed video, was $beside")
    }

    @Test
    fun withoutAPictureThePanelStaysDark() {
        openPanel(artwork = null)

        assertDarkPanel()
    }

    @Test
    fun otherPanelsStayDarkEvenWithAPicture() {
        openPanel(greenPicture(), titleArtwork = false)

        assertDarkPanel()
    }

    /** Yellow stands for the video, and the menu covers all but its corners. */
    private fun openMenu(panelsGoBesideFilm: Boolean) {
        compose.setContent {
            view = LocalView.current
            MaterialTheme {
                CompositionLocalProvider(
                    LocalPlayerPanelArtwork provides greenPicture(),
                    LocalPanelsGoBesideFilm provides panelsGoBesideFilm,
                ) {
                    Box(Modifier.size(360.dp).background(Color.Yellow)) {
                        Box(Modifier.fillMaxSize().cinemaMenuSurface(RoundedCornerShape(22.dp)))
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun theMenuOverTheFilmHasTheColorOfThePanelsBesideTheFilm() {
        openMenu(panelsGoBesideFilm = true)

        assertEquals(Color(0xFF1A2238), pixel(180, 60))
        assertEquals(Color(0xFF1A2238), pixel(180, 300))
        assertEquals(Color.Yellow, pixel(1, 1))
    }

    @Test
    fun theMenuShowsThePictureWherePanelsDoToo() {
        openMenu(panelsGoBesideFilm = false)

        val menu = pixel(180, 180)
        assertEquals(0f, menu.red, 0.01f)
        assertEquals(0.5f, menu.green, 0.01f)
    }
}
