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
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.glass.LocalNativeGlassSurfaceHost
import com.nuvio.app.core.ui.glass.NativeGlassSurfaceHost
import com.nuvio.app.core.ui.glass.PanelArtwork
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w800dp-h360dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayerSidePanelGlassTest {
    @get:Rule val compose = createComposeRule()

    private val host = FakeGlassHost()
    private var open by mutableStateOf(false)
    private var glassEnabled by mutableStateOf(true)
    private var artwork by mutableStateOf<PanelArtwork?>(null)
    private var hostSeenByContent: NativeGlassSurfaceHost? = host
    private val contentInstances = mutableListOf<Any>()
    private lateinit var view: View

    /** Red stands for whatever the app draws over the video, such as subtitles. */
    private fun setPlayer(nativeGlass: Boolean = true) {
        compose.setContent {
            view = LocalView.current
            MaterialTheme {
                CompositionLocalProvider(
                    LocalNativeGlassSurfaceHost provides host,
                    LocalPlayerPanelGlassEnabled provides glassEnabled,
                    LocalPlayerPanelArtwork provides artwork,
                ) {
                    Box(Modifier.size(800.dp, 360.dp).background(Color.Red)) {
                        PlayerSidePanel(
                            visible = open,
                            onDismiss = { open = false },
                            width = 300.dp,
                            nativeGlass = nativeGlass,
                        ) {
                            hostSeenByContent = LocalNativeGlassSurfaceHost.current
                            val instance = remember { Any() }
                            if (contentInstances.lastOrNull() !== instance) contentInstances += instance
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

    @Test
    fun theGlassStaysStillWhileThePanelOpensAndCloses() {
        setPlayer()
        compose.mainClock.autoAdvance = false
        for (next in listOf(true, false)) {
            compose.runOnUiThread { open = next }
            repeat(20) {
                compose.mainClock.advanceTimeByFrame()
                pixel(650, 180)
            }
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        assertEquals(setOf(Rect(500f, 0f, 800f, 360f)), host.placements.map { it.bounds }.toSet())
        assertEquals(listOf(true, false), host.placements.map { it.visible }.dedupe())
        assertEquals(1, host.placements.map { it.id }.toSet().size)
        assertTrue(host.openPanels.isEmpty())
    }

    @Test
    fun theOpenPanelCutsOutWhatIsDrawnUnderIt() {
        setPlayer()
        open = true
        compose.waitForIdle()

        assertEquals(0f, pixel(650, 180).alpha)
        val beside = pixel(100, 180)
        assertEquals(1f, beside.alpha)
        assertTrue(beside.red in 0.6f..0.7f, "dimmed background, was $beside")
    }

    @Test
    fun theCutOutFollowsTheOpeningInsteadOfJumping() {
        setPlayer()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { open = true }
        val alphas = (1..20).map {
            compose.mainClock.advanceTimeByFrame()
            pixel(650, 180).alpha
        }

        assertEquals(alphas.sortedDescending(), alphas)
        assertTrue(alphas.count { it in 0.05f..0.95f } >= 3, "alphas were $alphas")
        assertEquals(0f, alphas.last())
    }

    @Test
    fun besideTheVideoThePanelIsFrostedInstead() {
        host.onVideo = false
        setPlayer()
        open = true
        compose.waitForIdle()

        val panel = pixel(650, 180)
        assertEquals(1f, panel.alpha)
        assertTrue(panel.red < 0.25f, "frosted panel, was $panel")
    }

    @Test
    fun losingTheGlassWhileOpenKeepsThePanelAndItsContent() {
        setPlayer()
        open = true
        compose.waitForIdle()
        assertEquals(1, host.openPanels.size)

        glassEnabled = false
        compose.waitForIdle()

        assertTrue(host.openPanels.isEmpty())
        assertTrue(pixel(650, 180).let { it.alpha == 1f && it.red < 0.25f })
        assertSame(contentInstances.single(), contentInstances.last())
    }

    @Test
    fun cardsInThePanelGetNoGlassOfTheirOwn() {
        setPlayer()
        open = true
        compose.waitForIdle()

        assertNull(hostSeenByContent)
    }

    @Test
    fun aPanelThatDoesNotAskForGlassStaysFrosted() {
        setPlayer(nativeGlass = false)
        open = true
        compose.waitForIdle()

        assertTrue(host.placements.isEmpty())
        assertTrue(pixel(650, 180).let { it.alpha == 1f && it.red < 0.25f })
    }

    private fun greenPicture(colors: ColorMatrix = ColorMatrix()): PanelArtwork {
        val bitmap = Bitmap.createBitmap(40, 22, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF00FF00.toInt()) }
        return PanelArtwork(bitmap.asImageBitmap(), colors)
    }

    @Test
    fun withoutGlassThePanelShowsTheDimmedPictureAndNothingUnderIt() {
        glassEnabled = false
        artwork = greenPicture(ColorMatrix().apply { setToScale(0.5f, 0.5f, 0.5f, 1f) })
        setPlayer()
        open = true
        compose.waitForIdle()

        for ((x, y) in listOf(520 to 30, 650 to 180, 795 to 330)) {
            val panel = pixel(x, y)
            assertEquals(1f, panel.alpha)
            assertEquals(0f, panel.red, 0.01f)
            assertEquals(0.5f, panel.green, 0.01f)
        }
        val corner = pixel(501, 1)
        assertTrue(corner.red > corner.green, "rounded corner, was $corner")
    }

    @Test
    fun besideTheVideoThePictureStandsInForTheGlass() {
        host.onVideo = false
        artwork = greenPicture()
        setPlayer()
        open = true
        compose.waitForIdle()

        assertEquals(Color.Green, pixel(650, 180))
        val corner = pixel(501, 1)
        assertTrue(corner.red > corner.green, "rounded corner, was $corner")
    }

    @Test
    fun glassOnTheVideoIsNotCoveredByThePicture() {
        artwork = greenPicture()
        setPlayer()
        open = true
        compose.waitForIdle()

        assertEquals(0f, pixel(650, 180).alpha)
    }

    @Test
    fun otherPanelsKeepTheDarkLookEvenWithAPicture() {
        artwork = greenPicture()
        setPlayer(nativeGlass = false)
        open = true
        compose.waitForIdle()

        assertTrue(pixel(650, 180).let { it.alpha == 1f && it.green < 0.25f })
    }

    private fun <T> List<T>.dedupe(): List<T> = filterIndexed { index, item -> index == 0 || this[index - 1] != item }
}

private class FakeGlassHost : NativeGlassSurfaceHost {
    data class Placement(val id: Int, val bounds: Rect, val visible: Boolean)

    var onVideo = true
    val placements = mutableListOf<Placement>()
    val openPanels = mutableSetOf<Int>()
    private var nextId = 1

    override val isActive = true
    override val providesNativeRim = true
    override val coverAlpha = 0f
    override val controlBackingAlpha = 0f

    override fun nextRegionId(): Int = nextId++

    override fun updatePanel(
        id: Int,
        coordinates: LayoutCoordinates,
        density: Density,
        layoutDirection: LayoutDirection,
        shape: Shape,
        tint: Color,
        visible: Boolean,
    ): Boolean {
        placements += Placement(id, coordinates.boundsInRoot(), visible)
        if (visible) openPanels += id else openPanels -= id
        return onVideo
    }

    override fun removePanel(id: Int) {
        openPanels -= id
    }

    override fun updateRegion(
        id: Int,
        coordinates: LayoutCoordinates,
        density: Density,
        layoutDirection: LayoutDirection,
        shape: Shape,
        tint: Color,
        alpha: Float,
    ) = Unit

    override fun removeRegion(id: Int) = Unit

    override fun updateShade(
        id: Int,
        coordinates: LayoutCoordinates,
        density: Density,
        topAlpha: Float,
        bottomAlpha: Float,
        alpha: Float,
    ) = Unit

    override fun removeShade(id: Int) = Unit

    override fun setCover(alpha: State<Float>?) = Unit
}
