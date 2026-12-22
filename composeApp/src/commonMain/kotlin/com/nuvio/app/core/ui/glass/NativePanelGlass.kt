package com.nuvio.app.core.ui.glass

import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireLayoutDirection
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.dp

/**
 * Backs a whole panel with one piece of the platform's own glass.
 *
 * Keep it on a box that does not move: the glass is placed once when the panel opens and taken away
 * once when it closes, and only the panel's content slides. Moving a big piece of live glass over a
 * playing video costs too much on every frame.
 *
 * The glass sits below Compose, so everything Compose has drawn under the panel (subtitles, the
 * dimmed background) is cut out, following [reveal]. Where the host has no glass to offer, for
 * example because the panel reaches past the video, [fallbackArtwork], or [fallback] without a picture,
 * and [fallbackRim] are drawn instead.
 */
internal fun Modifier.nativePanelGlass(
    host: NativeGlassSurfaceHost,
    shape: Shape,
    tint: Color,
    visible: Boolean,
    reveal: State<Float>,
    fallback: Brush,
    fallbackRim: Brush,
    fallbackArtwork: PanelArtwork? = null,
): Modifier = this then
    NativePanelGlassElement(host, shape, tint, visible, reveal, fallback, fallbackRim, fallbackArtwork)

private data class NativePanelGlassElement(
    val host: NativeGlassSurfaceHost,
    val shape: Shape,
    val tint: Color,
    val visible: Boolean,
    val reveal: State<Float>,
    val fallback: Brush,
    val fallbackRim: Brush,
    val fallbackArtwork: PanelArtwork?,
) : ModifierNodeElement<NativePanelGlassNode>() {

    override fun create(): NativePanelGlassNode =
        NativePanelGlassNode(host, shape, tint, visible, reveal, fallback, fallbackRim, fallbackArtwork)

    override fun update(node: NativePanelGlassNode) {
        if (node.host !== host) {
            node.release()
            node.host = host
        }
        node.shape = shape
        node.tint = tint
        node.visible = visible
        node.reveal = reveal
        node.fallback = fallback
        node.fallbackRim = fallbackRim
        node.fallbackArtwork = fallbackArtwork
        node.place()
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "nativePanelGlass"
        properties["shape"] = shape
        properties["tint"] = tint
        properties["visible"] = visible
    }
}

private class NativePanelGlassNode(
    var host: NativeGlassSurfaceHost,
    var shape: Shape,
    var tint: Color,
    var visible: Boolean,
    var reveal: State<Float>,
    var fallback: Brush,
    var fallbackRim: Brush,
    var fallbackArtwork: PanelArtwork?,
) : DrawModifierNode, GlobalPositionAwareModifierNode, Modifier.Node() {

    private var panelId: Int = 0
    private var coordinates: LayoutCoordinates? = null

    /** Returns true when the host has glass for the panel where it is now. */
    fun place(): Boolean {
        val target = coordinates ?: return false
        if (!isAttached || !target.isAttached) return false
        if (panelId == 0) panelId = host.nextRegionId()
        return host.updatePanel(
            id = panelId,
            coordinates = target,
            density = requireDensity(),
            layoutDirection = requireLayoutDirection(),
            shape = shape,
            tint = tint,
            visible = visible,
        )
    }

    fun release() {
        if (panelId != 0) {
            host.removePanel(panelId)
            panelId = 0
        }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
        place()
        invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        // Placing again here also picks up a video surface that moved or lost its glass.
        val hasGlass = place()
        val alpha = reveal.value.coerceIn(0f, 1f)
        if (alpha > 0f) {
            val outline = shape.createOutline(size, layoutDirection, this)
            if (hasGlass) {
                drawOutline(outline, Color.Black, alpha = alpha, blendMode = BlendMode.DstOut)
            } else {
                val artwork = fallbackArtwork
                if (artwork != null) {
                    clipPath(Path().apply { addOutline(outline) }) { drawPanelArtwork(artwork, alpha) }
                } else {
                    drawOutline(outline, fallback, alpha = alpha)
                }
                drawOutline(outline, fallbackRim, alpha = alpha, style = Stroke(0.85.dp.toPx()))
            }
        }
        drawContent()
    }

    override fun onDetach() {
        release()
        coordinates = null
    }
}
