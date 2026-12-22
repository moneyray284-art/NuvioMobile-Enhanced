package com.nuvio.app.core.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.node.requireLayoutDirection
import com.nuvio.app.core.ui.background.appGlassBackdrop
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.opacity
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.isRenderEffectSupported
import com.kyant.backdrop.isRuntimeShaderSupported
import com.kyant.backdrop.shadow.Shadow

object LiquidGlassSettings {
    var userChoice: Boolean? by mutableStateOf(null)
    var glassUiActive: Boolean by mutableStateOf(false)
    var systemReduceTransparency: Boolean by mutableStateOf(false)

    val enabled: Boolean
        get() = userChoice ?: !glassUiActive
}

fun isLiquidGlassAvailable(): Boolean = isRenderEffectSupported()

fun isLiquidGlassSupported(): Boolean =
    LiquidGlassSettings.enabled && !LiquidGlassSettings.systemReduceTransparency && isLiquidGlassAvailable()

fun isLiquidRefractionSupported(): Boolean = isRuntimeShaderSupported()

interface LiquidGlassBackdropHost {
    val isReady: Boolean
    fun acquire() {}
    fun release() {}
}

/**
 * Platform-native glass backing host (used on iOS for live UIKit `UIGlassEffect` over the Metal
 * video surface). When active inside a player subtree, [ambientLiquidGlass] registers each
 * control's bounds and corner geometry with this host instead of drawing a flat fallback fill.
 */
@Stable
interface NativeGlassSurfaceHost {
    val isActive: Boolean
    val providesNativeRim: Boolean
    fun nextRegionId(): Int
    fun updateRegion(
        id: Int,
        coordinates: LayoutCoordinates,
        density: Density,
        layoutDirection: LayoutDirection,
        shape: Shape,
        tint: Color,
        alpha: Float,
    )
    fun removeRegion(id: Int)

    /** Places a vertical black gradient below the glass. */
    fun updateShade(
        id: Int,
        coordinates: LayoutCoordinates,
        density: Density,
        topAlpha: Float,
        bottomAlpha: Float,
        alpha: Float,
    )
    fun removeShade(id: Int)

    /**
     * How strongly an opaque full-screen Compose layer hides the native glass, which sits below
     * Compose. Controls draw their own backing this strongly, so the two cross-fade.
     */
    val coverAlpha: Float
    fun setCover(alpha: State<Float>?)

    /**
     * Shows one piece of glass behind a whole panel, or takes it away when [visible] is false.
     * Returns false when there can be no glass at [coordinates], for example beside the video.
     *
     * While a panel has glass, the controls lose theirs, so the two never add up.
     */
    fun updatePanel(
        id: Int,
        coordinates: LayoutCoordinates,
        density: Density,
        layoutDirection: LayoutDirection,
        shape: Shape,
        tint: Color,
        visible: Boolean,
    ): Boolean
    fun removePanel(id: Int)

    /** How strongly controls draw their own flat backing, because a cover or a panel took their glass. */
    val controlBackingAlpha: Float
}

val LocalLiquidGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }
val LocalNativeGlassSurfaceHost = staticCompositionLocalOf<NativeGlassSurfaceHost?> { null }
val LocalNativeGlassAlphaState = staticCompositionLocalOf<State<Float>?> { null }

@Stable
class NuvioBackdrop internal constructor(
    internal val graphicsLayer: GraphicsLayer,
) : Backdrop, LiquidGlassBackdropHost {

    override val isCoordinatesDependent: Boolean = true

    internal var sourceCoordinates: LayoutCoordinates? by mutableStateOf(null)

    override val isReady: Boolean
        get() = sourceCoordinates != null

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        val target = coordinates ?: return
        val source = sourceCoordinates ?: return
        if (!target.isAttached || !source.isAttached) return
        val offset = offsetBetween(source, target)
        translate(-offset.x, -offset.y) {
            drawLayer(graphicsLayer)
        }
    }

    private fun offsetBetween(source: LayoutCoordinates, target: LayoutCoordinates): Offset {
        if (source.findRootCoordinates() === target.findRootCoordinates()) {
            try {
                return source.localPositionOf(target, Offset.Zero)
            } catch (_: Exception) {
            }
        }
        val targetOnScreen = target.positionOnScreen()
        val sourceOnScreen = source.positionOnScreen()
        return if (targetOnScreen.isSpecified && sourceOnScreen.isSpecified) {
            targetOnScreen - sourceOnScreen
        } else {
            target.positionInWindow() - source.positionInWindow()
        }
    }
}

@Composable
fun rememberNuvioBackdrop(): NuvioBackdrop {
    val graphicsLayer = rememberGraphicsLayer()
    return remember(graphicsLayer) { NuvioBackdrop(graphicsLayer) }
}

fun Modifier.nuvioBackdropSource(backdrop: NuvioBackdrop): Modifier =
    this then NuvioBackdropSourceElement(backdrop)

private class NuvioBackdropSourceElement(
    val backdrop: NuvioBackdrop,
) : ModifierNodeElement<NuvioBackdropSourceNode>() {

    override fun create(): NuvioBackdropSourceNode = NuvioBackdropSourceNode(backdrop)

    override fun update(node: NuvioBackdropSourceNode) {
        if (node.backdrop != backdrop) {
            node.backdrop.sourceCoordinates = null
            node.backdrop = backdrop
        }
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "nuvioBackdropSource"
        properties["backdrop"] = backdrop
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is NuvioBackdropSourceElement) return false
        return backdrop == other.backdrop
    }

    override fun hashCode(): Int = backdrop.hashCode()
}

private class NuvioBackdropSourceNode(
    var backdrop: NuvioBackdrop,
) : DrawModifierNode, GlobalPositionAwareModifierNode, Modifier.Node() {

    override fun ContentDrawScope.draw() {
        drawContent()
        val nodeDensity = requireDensity()
        val contentScope = this
        backdrop.graphicsLayer.record {
            val previousDensity = drawContext.density
            drawContext.density = nodeDensity
            try {
                contentScope.drawContent()
            } finally {
                drawContext.density = previousDensity
            }
        }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (coordinates.isAttached) {
            backdrop.sourceCoordinates = coordinates
        }
    }

    override fun onDetach() {
        backdrop.sourceCoordinates = null
    }
}

enum class LiquidGlassMaterial(val key: String) {
    LIQUID("liquid"),
    FROSTED("frosted"),
    CLEAR("clear"),
    SOLID("solid"),
    ;

    companion object {
        fun fromKey(key: String?): LiquidGlassMaterial =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: LIQUID
    }
}

@Immutable
data class LiquidGlassStyle(
    val material: LiquidGlassMaterial = LiquidGlassMaterial.LIQUID,
    val vibrancy: Boolean = true,
    val edgeHighlight: Boolean = true,
    val shadow: Boolean = true,
    val selectionLens: Boolean = true,
) {
    val usesBackdrop: Boolean
        get() = material != LiquidGlassMaterial.SOLID

    val usesBlur: Boolean
        get() = material == LiquidGlassMaterial.LIQUID || material == LiquidGlassMaterial.FROSTED

    val usesLens: Boolean
        get() = material == LiquidGlassMaterial.LIQUID || material == LiquidGlassMaterial.CLEAR

    fun encode(): String = listOf(
        EncodingVersion,
        material.key,
        vibrancy.encodeFlag(),
        edgeHighlight.encodeFlag(),
        shadow.encodeFlag(),
        selectionLens.encodeFlag(),
    ).joinToString(Separator)

    companion object {
        val Default = LiquidGlassStyle()

        private const val EncodingVersion = "2"
        private const val LegacyEncodingVersion = "1"
        internal const val Separator = ";"

        fun decode(raw: String?): LiquidGlassStyle {
            if (raw.isNullOrBlank()) return Default
            val parts = raw.split(Separator)
            val (vibrancyAt, highlightAt, shadowAt, lensAt) = when (parts.firstOrNull()) {
                EncodingVersion -> listOf(2, 3, 4, 5)
                LegacyEncodingVersion -> listOf(5, 7, 8, 9)
                else -> return Default
            }
            fun flag(index: Int, fallback: Boolean): Boolean =
                when (parts.getOrNull(index)) {
                    "1" -> true
                    "0" -> false
                    else -> fallback
                }
            return LiquidGlassStyle(
                material = LiquidGlassMaterial.fromKey(parts.getOrNull(1)),
                vibrancy = flag(vibrancyAt, Default.vibrancy),
                edgeHighlight = flag(highlightAt, Default.edgeHighlight),
                shadow = flag(shadowAt, Default.shadow),
                selectionLens = flag(lensAt, Default.selectionLens),
            )
        }

        internal fun isLegacyEncoding(raw: String?): Boolean =
            raw?.split(Separator)?.firstOrNull() == LegacyEncodingVersion

        private fun Boolean.encodeFlag(): String = if (this) "1" else "0"
    }
}

internal val DefaultGlassHighlight: () -> Highlight? = { Highlight.Default }

internal val DefaultGlassShadow: () -> Shadow? = { Shadow.Default }

internal fun Modifier.liquidGlassSurface(
    backdrop: Backdrop?,
    shape: Shape,
    tint: Color,
    fallback: Color,
    blurRadius: Dp,
    refractionHeight: Dp = 0.dp,
    refractionAmount: Dp = refractionHeight,
    withVibrancy: Boolean = true,
    withHighlight: Boolean = true,
    withShadow: Boolean = false,
    fallbackBrush: Brush? = null,
    backdropOpacity: Float = 1f,
    strength: State<Float>? = null,
): Modifier =
    if (backdrop == null || !isLiquidGlassSupported()) {
        val staticGlass = clip(shape).composed { appGlassBackdrop(shape) }
        if (fallbackBrush != null) staticGlass.background(fallbackBrush) else staticGlass.background(fallback)
    } else {
        drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                // Read here, not in composition: the backdrop node re-applies its effects when
                // this changes, without recomposing or re-creating the surface.
                val effectStrength = strength?.value?.coerceIn(0f, 1f) ?: 1f
                if (withVibrancy) vibrancy()
                if (blurRadius > 0.dp && effectStrength > 0f) blur(blurRadius.toPx() * effectStrength)
                if (shape is CornerBasedShape && refractionHeight > 0.dp && refractionAmount > 0.dp && effectStrength > 0f) {
                    lens(
                        refractionHeight = refractionHeight.toPx().coerceAtMost(size.minDimension / 2f),
                        refractionAmount = refractionAmount.toPx() * effectStrength,
                    )
                }
                if (backdropOpacity < 1f) opacity(backdropOpacity.coerceIn(0f, 1f))
            },
            highlight = if (withHighlight) DefaultGlassHighlight else null,
            shadow = if (withShadow) DefaultGlassShadow else null,
            onDrawSurface = if (tint.alpha > 0f) {
                { drawRect(tint) }
            } else {
                null
            },
        )
    }

internal fun Modifier.liquidGlassBlur(
    backdrop: Backdrop?,
    radius: Dp,
    alphaProvider: () -> Float = { 1f },
): Modifier =
    if (backdrop == null || !isLiquidGlassAvailable()) {
        this
    } else {
        graphicsLayer { alpha = alphaProvider() }
            .drawPlainBackdrop(
                backdrop = backdrop,
                shape = { RectangleShape },
                effects = { blur(radius.toPx()) },
            )
    }

/** Draws [backdrop] as it is, so what is behind this element is hidden without a visible patch. */
internal fun Modifier.liquidGlassBackdropCopy(backdrop: Backdrop?): Modifier =
    if (backdrop == null || !isLiquidGlassAvailable()) {
        this
    } else {
        drawPlainBackdrop(
            backdrop = backdrop,
            shape = { RectangleShape },
            effects = {},
        )
    }

@Composable
internal fun isNativeLiquidGlassActive(): Boolean {
    val nativeHost = LocalNativeGlassSurfaceHost.current
    return nativeHost != null && nativeHost.isActive && isLiquidGlassSupported()
}

@Composable
internal fun isAmbientLiquidGlassActive(): Boolean {
    if (isNativeLiquidGlassActive()) return true
    val backdrop = LocalLiquidGlassBackdrop.current ?: return false
    val host = backdrop as? LiquidGlassBackdropHost
    return isLiquidGlassSupported() && (host?.isReady ?: true)
}

@Composable
internal fun Modifier.ambientLiquidGlass(
    shape: Shape,
    tint: Color,
    fallback: Color,
    blurRadius: Dp = 16.dp,
    refractionHeight: Dp = 10.dp,
    refractionAmount: Dp = refractionHeight * 1.6f,
    withVibrancy: Boolean = true,
    withHighlight: Boolean = true,
    withShadow: Boolean = false,
    fallbackBrush: Brush? = null,
    backdropOpacity: Float = 1f,
    staticFromBackdrop: Boolean = false,
): Modifier {
    val nativeHost = LocalNativeGlassSurfaceHost.current
    if (nativeHost != null && nativeHost.isActive && isLiquidGlassSupported()) {
        val alphaState = LocalNativeGlassAlphaState.current
        return clip(shape) then NativeGlassRegionElement(
            host = nativeHost,
            shape = shape,
            tint = tint,
            fallback = fallback,
            alphaState = alphaState,
        )
    }
    val backdrop = LocalLiquidGlassBackdrop.current
    val host = backdrop as? LiquidGlassBackdropHost
    if (host != null) {
        DisposableEffect(host) {
            host.acquire()
            onDispose { host.release() }
        }
    }
    val ready = backdrop != null && (host?.isReady ?: true)
    if (staticFromBackdrop && ready && backdrop is NuvioBackdrop && !isLiquidGlassSupported()) {
        return clip(shape) then StaticBackdropGlassElement(backdrop, tint)
    }
    return liquidGlassSurface(
        backdrop = if (ready) backdrop else null,
        shape = shape,
        tint = tint,
        fallback = fallback,
        blurRadius = blurRadius,
        refractionHeight = refractionHeight,
        refractionAmount = refractionAmount,
        withVibrancy = withVibrancy,
        withHighlight = withHighlight,
        withShadow = withShadow,
        fallbackBrush = fallbackBrush,
        backdropOpacity = backdropOpacity,
        strength = LocalLiquidGlassScrollMotion.current
            ?.takeIf { it.backdrop === backdrop }
            ?.strength,
    )
}

/**
 * Darkens the video behind the controls, from [topAlpha] down to [bottomAlpha]. Native glass sits
 * below Compose, so there the shade goes below the glass; drawn here it would dull the glass too.
 */
@Composable
internal fun Modifier.shadeBehindGlass(topAlpha: Float, bottomAlpha: Float): Modifier {
    val nativeHost = LocalNativeGlassSurfaceHost.current
    if (nativeHost == null || !isNativeLiquidGlassActive()) {
        return background(shadeBrush(topAlpha, bottomAlpha))
    }
    return this then NativeShadeElement(nativeHost, topAlpha, bottomAlpha, LocalNativeGlassAlphaState.current)
}

private fun shadeBrush(topAlpha: Float, bottomAlpha: Float): Brush =
    Brush.verticalGradient(listOf(Color.Black.copy(alpha = topAlpha), Color.Black.copy(alpha = bottomAlpha)))

private class StaticBackdropGlassElement(
    val backdrop: NuvioBackdrop,
    val tint: Color,
) : ModifierNodeElement<StaticBackdropGlassNode>() {

    override fun create(): StaticBackdropGlassNode = StaticBackdropGlassNode(backdrop, tint)

    override fun update(node: StaticBackdropGlassNode) {
        node.backdrop = backdrop
        node.tint = tint
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "staticBackdropGlass"
        properties["backdrop"] = backdrop
        properties["tint"] = tint
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is StaticBackdropGlassElement) return false
        return backdrop == other.backdrop && tint == other.tint
    }

    override fun hashCode(): Int = 31 * backdrop.hashCode() + tint.hashCode()
}

private class StaticBackdropGlassNode(
    var backdrop: NuvioBackdrop,
    var tint: Color,
) : DrawModifierNode, GlobalPositionAwareModifierNode, Modifier.Node() {

    private var coordinates: LayoutCoordinates? = null

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
        invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        val target = coordinates
        if (target != null) {
            with(backdrop) { drawBackdrop(requireDensity(), target, null) }
        }
        if (tint.alpha > 0f) drawRect(tint)
        drawContent()
    }
}

private class NativeGlassRegionElement(
    val host: NativeGlassSurfaceHost,
    val shape: Shape,
    val tint: Color,
    val fallback: Color,
    val alphaState: State<Float>?,
) : ModifierNodeElement<NativeGlassRegionNode>() {

    override fun create(): NativeGlassRegionNode = NativeGlassRegionNode(host, shape, tint, fallback, alphaState)

    override fun update(node: NativeGlassRegionNode) {
        val hostChanged = node.host !== host
        if (hostChanged) {
            node.releaseRegion()
            node.host = host
        }
        node.shape = shape
        node.tint = tint
        node.fallback = fallback
        node.alphaState = alphaState
        node.pushIfPositioned()
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "nativeGlassRegion"
        properties["shape"] = shape
        properties["tint"] = tint
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is NativeGlassRegionElement) return false
        return host === other.host &&
            shape == other.shape &&
            tint == other.tint &&
            fallback == other.fallback &&
            alphaState === other.alphaState
    }

    override fun hashCode(): Int {
        var result = host.hashCode()
        result = 31 * result + shape.hashCode()
        result = 31 * result + tint.hashCode()
        result = 31 * result + fallback.hashCode()
        result = 31 * result + (alphaState?.hashCode() ?: 0)
        return result
    }
}

private class NativeGlassRegionNode(
    var host: NativeGlassSurfaceHost,
    var shape: Shape,
    var tint: Color,
    var fallback: Color,
    var alphaState: State<Float>?,
) : DrawModifierNode, GlobalPositionAwareModifierNode, Modifier.Node() {

    private var regionId: Int = 0
    private var coordinates: LayoutCoordinates? = null

    private fun ensureRegionId(): Int {
        if (regionId == 0) {
            regionId = host.nextRegionId()
        }
        return regionId
    }

    fun pushIfPositioned() {
        val coords = coordinates ?: return
        if (!isAttached || !coords.isAttached) return
        val alpha = (alphaState?.value ?: 1f).coerceIn(0f, 1f)
        host.updateRegion(
            id = ensureRegionId(),
            coordinates = coords,
            density = requireDensity(),
            layoutDirection = requireLayoutDirection(),
            shape = shape,
            tint = tint,
            alpha = alpha,
        )
    }

    fun releaseRegion() {
        if (regionId != 0) {
            host.removeRegion(regionId)
            regionId = 0
        }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
        pushIfPositioned()
    }

    override fun ContentDrawScope.draw() {
        // Reading alphaState inside draw() automatically tracks AnimatedVisibility transitions
        // without causing recompositions.
        val alpha = (alphaState?.value ?: 1f).coerceIn(0f, 1f)
        val coords = coordinates
        if (coords != null && coords.isAttached) {
            host.updateRegion(
                id = ensureRegionId(),
                coordinates = coords,
                density = requireDensity(),
                layoutDirection = requireLayoutDirection(),
                shape = shape,
                tint = tint,
                alpha = alpha,
            )
        }
        val backingAlpha = host.controlBackingAlpha
        if (backingAlpha > 0f) drawRect(fallback, alpha = backingAlpha)
        drawContent()
    }

    override fun onDetach() {
        releaseRegion()
        coordinates = null
    }
}

private class NativeShadeElement(
    val host: NativeGlassSurfaceHost,
    val topAlpha: Float,
    val bottomAlpha: Float,
    val alphaState: State<Float>?,
) : ModifierNodeElement<NativeShadeNode>() {

    override fun create(): NativeShadeNode = NativeShadeNode(host, topAlpha, bottomAlpha, alphaState)

    override fun update(node: NativeShadeNode) {
        if (node.host !== host) {
            node.releaseShade()
            node.host = host
        }
        node.topAlpha = topAlpha
        node.bottomAlpha = bottomAlpha
        node.alphaState = alphaState
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "nativeShade"
        properties["topAlpha"] = topAlpha
        properties["bottomAlpha"] = bottomAlpha
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is NativeShadeElement) return false
        return host === other.host &&
            topAlpha == other.topAlpha &&
            bottomAlpha == other.bottomAlpha &&
            alphaState === other.alphaState
    }

    override fun hashCode(): Int {
        var result = host.hashCode()
        result = 31 * result + topAlpha.hashCode()
        result = 31 * result + bottomAlpha.hashCode()
        result = 31 * result + (alphaState?.hashCode() ?: 0)
        return result
    }
}

private class NativeShadeNode(
    var host: NativeGlassSurfaceHost,
    var topAlpha: Float,
    var bottomAlpha: Float,
    var alphaState: State<Float>?,
) : DrawModifierNode, GlobalPositionAwareModifierNode, Modifier.Node() {

    private var shadeId: Int = 0
    private var coordinates: LayoutCoordinates? = null

    private fun push() {
        val target = coordinates ?: return
        if (!isAttached || !target.isAttached) return
        if (shadeId == 0) shadeId = host.nextRegionId()
        host.updateShade(
            id = shadeId,
            coordinates = target,
            density = requireDensity(),
            topAlpha = topAlpha,
            bottomAlpha = bottomAlpha,
            alpha = (alphaState?.value ?: 1f).coerceIn(0f, 1f),
        )
    }

    fun releaseShade() {
        if (shadeId != 0) {
            host.removeShade(shadeId)
            shadeId = 0
        }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
        push()
    }

    override fun ContentDrawScope.draw() {
        // Reads alphaState, so this runs again on every frame of a fade.
        push()
        val coverAlpha = host.coverAlpha
        if (coverAlpha > 0f) drawRect(shadeBrush(topAlpha, bottomAlpha), alpha = coverAlpha)
        drawContent()
    }

    override fun onDetach() {
        releaseShade()
        coordinates = null
    }
}
