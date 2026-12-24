package com.nuvio.app.features.player

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.nuvio.app.core.ui.glass.PanelArtwork
import com.nuvio.app.core.ui.glass.panelArtwork
import com.nuvio.app.core.ui.glass.LiquidGlassBackdropHost
import com.nuvio.app.core.ui.glass.LocalLiquidGlassBackdrop
import com.nuvio.app.core.ui.glass.LocalNativeGlassSurfaceHost
import com.nuvio.app.core.ui.glass.NativeGlassSurfaceHost
import com.nuvio.app.core.ui.glass.ambientLiquidGlass
import com.nuvio.app.core.ui.glass.isLiquidGlassSupported
import com.nuvio.app.core.ui.glass.liquidGlassSurface
import kotlin.math.roundToInt

internal val PlayerGlassTint = Color(0xFF101014).copy(alpha = 0.52f)

// ---------------------------------------------------------------------------------------------
// Player liquid glass: clear glass with a light blur over the live video.
// ---------------------------------------------------------------------------------------------

/** Light blur so the video stays readable through the glass. */
internal val PlayerGlassBlur: Dp = 6.dp

/** Near-clear: a faint white sheen instead of a dark fill. */
internal val PlayerGlassSurfaceTint = Color.White.copy(alpha = 0.05f)

/**
 * How strongly the blurred video copy is drawn inside the glass. Below 1 the live video shows through,
 * so the glass stays translucent (and never turns dark if a captured frame comes back black).
 */
internal const val PlayerGlassBackdropOpacity = 0.55f

/** Used when there is no live backdrop (Android < 12, protected/DRM video, glass turned off). */
internal val PlayerGlassFallback = Color.White.copy(alpha = 0.08f)

/** Hairline rim that sells the glass edge on top of Kyant's highlight. */
internal val PlayerGlassRim = Color.White.copy(alpha = 0.22f)

/** False when "Glass Backgrounds on Controls" is off: player buttons and pills draw no backing. */
internal val LocalPlayerControlGlassEnabled = staticCompositionLocalOf { true }
internal val LocalPlayerAvoidDisplayCutout = staticCompositionLocalOf { false }

@Composable
internal fun isNativeGlassRimProvided(): Boolean {
    val nativeHost = LocalNativeGlassSurfaceHost.current
    return nativeHost != null && nativeHost.isActive && nativeHost.providesNativeRim && isLiquidGlassSupported()
}

/**
 * White words on clear glass, which over a white picture is as white as they are: a wide and a tight
 * shadow keep them readable. Without [shadowed] it is ordinary text.
 */
@Composable
internal fun PlayerGlassText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    shadowed: Boolean = true,
) {
    val density = LocalDensity.current
    val shadows = remember(density, shadowed) {
        with(density) {
            if (shadowed) {
                listOf(
                    Shadow(Color.Black.copy(alpha = 0.9f), Offset.Zero, 6.dp.toPx()),
                    Shadow(Color.Black, Offset(0f, 0.5.dp.toPx()), 2.5.dp.toPx()),
                )
            } else {
                listOf(null)
            }
        }
    }
    Box(modifier) {
        shadows.forEachIndexed { index, shadow ->
            Text(
                text = text,
                color = color,
                style = style.copy(shadow = shadow),
                maxLines = 1,
                softWrap = false,
                // One of the two is enough to be read aloud.
                modifier = if (index == shadows.lastIndex) Modifier else Modifier.clearAndSetSemantics {},
            )
        }
    }
}

/**
 * An outline for glass that is clipped to [shape]. Apple's own glass already draws one, so there it
 * only shows while something covers that glass.
 */
@Composable
internal fun Modifier.glassOutline(width: Dp, color: Color, shape: Shape): Modifier {
    val nativeHost = LocalNativeGlassSurfaceHost.current
    if (nativeHost == null || !isNativeGlassRimProvided()) return border(width, color, shape)
    return drawWithContent {
        drawContent()
        val coverAlpha = nativeHost.coverAlpha
        if (coverAlpha > 0f) {
            drawOutline(
                outline = shape.createOutline(size, layoutDirection, this),
                color = color,
                alpha = coverAlpha,
                // Centered on the edge, so the clip hides the outer half.
                style = Stroke(width.toPx() * 2f),
            )
        }
    }
}

/**
 * The one glass recipe every player control uses: Kyant backdrop with vibrancy, a light blur, lens
 * refraction and edge highlight, sampled from the live video frame provided by
 * [rememberVideoFrameBackdrop]. Falls back to a translucent fill when the backdrop isn't available.
 */
@Composable
internal fun Modifier.playerLiquidGlass(
    shape: Shape,
    blurRadius: Dp = PlayerGlassBlur,
    refractionHeight: Dp = 8.dp,
    refractionAmount: Dp = 12.dp,
    tint: Color = PlayerGlassSurfaceTint,
    fallback: Color = PlayerGlassFallback,
    backdropOpacity: Float = PlayerGlassBackdropOpacity,
    rim: Boolean = true,
    // Panels (e.g. chapters) keep their glass when the control backings are turned off: their
    // text needs a backing to stay readable over the video.
    isControl: Boolean = true,
): Modifier {
    if (isControl && !LocalPlayerControlGlassEnabled.current) return this
    val glass = clip(shape).ambientLiquidGlass(
        shape = shape,
        tint = tint,
        fallback = fallback,
        blurRadius = blurRadius,
        refractionHeight = refractionHeight,
        refractionAmount = refractionAmount,
        withVibrancy = true,
        withHighlight = true,
        withShadow = false,
        backdropOpacity = backdropOpacity,
    )
    return if (rim) glass.glassOutline(0.75.dp, PlayerGlassRim, shape) else glass
}

private val FrostedPanelSurfaceBrush = Brush.verticalGradient(
    0f to Color(0xFF222531).copy(alpha = 0.84f),
    0.48f to Color(0xFF13151D).copy(alpha = 0.87f),
    1f to Color(0xFF0C0D12).copy(alpha = 0.90f),
)

private val FrostedPanelRimBrush = Brush.verticalGradient(
    0f to Color.White.copy(alpha = 0.22f),
    0.4f to Color.White.copy(alpha = 0.13f),
    1f to Color.White.copy(alpha = 0.08f),
)

/**
 * Pure Compose frosted surface for player panels, modals, and popups.
 *
 * Intentionally bypasses [LocalNativeGlassSurfaceHost] so iOS panels never register live
 * `UIGlassEffect` regions (preventing open/close frame drops over MoltenVK video). On Android,
 * when a live [LocalLiquidGlassBackdrop] is ready, it renders real frosted blur without lens
 * refraction. Where there is no live backdrop at all (including iOS) it shows [artwork], and without
 * a picture a smoked translucent vertical sheen. Both get a specular hairline rim.
 */
@Composable
internal fun Modifier.playerFrostedPanelSurface(
    shape: Shape,
    blurRadius: Dp = 28.dp,
    tint: Color = Color(0xFF0E0F13).copy(alpha = 0.66f),
    rim: Boolean = true,
    artwork: PanelArtwork? = null,
): Modifier {
    val backdrop = LocalLiquidGlassBackdrop.current
    val host = backdrop as? LiquidGlassBackdropHost
    if (host != null) {
        DisposableEffect(host) {
            host.acquire()
            onDispose { host.release() }
        }
    }
    val ready = backdrop != null && (host?.isReady ?: true) && isLiquidGlassSupported()
    val surface = if (ready) {
        liquidGlassSurface(
            backdrop = backdrop,
            shape = shape,
            tint = tint,
            fallback = Color(0xFF13151D).copy(alpha = 0.87f),
            blurRadius = blurRadius,
            refractionHeight = 0.dp,
            refractionAmount = 0.dp,
            withVibrancy = true,
            withHighlight = true,
            withShadow = false,
            fallbackBrush = FrostedPanelSurfaceBrush,
            backdropOpacity = 1f,
        )
    } else if (artwork != null && backdrop == null) {
        clip(shape).panelArtwork(artwork)
    } else {
        clip(shape).background(FrostedPanelSurfaceBrush)
    }
    return if (rim) surface.border(0.85.dp, FrostedPanelRimBrush, shape) else surface
}

// ---------------------------------------------------------------------------------------------
// Frosted panel reveal motion: short GPU-only transforms (small travel + subtle scale + fade)
// so opening frames stay smooth over live video decode without full-width slide judder.
// ---------------------------------------------------------------------------------------------

internal const val PlayerPanelEnterDurationMillis = 180
internal const val PlayerPanelExitDurationMillis = 140

private val PlayerPanelEnterEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val PlayerPanelExitEasing = CubicBezierEasing(0.4f, 0f, 1f, 1f)

internal fun playerPanelScrimEnter(): EnterTransition =
    fadeIn(tween(PlayerPanelEnterDurationMillis, easing = PlayerPanelEnterEasing))

internal fun playerPanelScrimExit(): ExitTransition =
    fadeOut(tween(PlayerPanelExitDurationMillis, easing = PlayerPanelExitEasing))

/** Edge Pop-In: short 28dp horizontal slide + subtle 0.96 -> 1.0 scale anchored to the panel edge. */
internal fun playerSidePanelEnter(slideDirection: Int, density: Density): EnterTransition {
    val offsetPx = with(density) { 28.dp.roundToPx() } * slideDirection
    val origin = TransformOrigin(if (slideDirection > 0) 1f else 0f, 0.5f)
    return slideInHorizontally(tween(PlayerPanelEnterDurationMillis, easing = PlayerPanelEnterEasing)) { offsetPx } +
        scaleIn(tween(PlayerPanelEnterDurationMillis, easing = PlayerPanelEnterEasing), initialScale = 0.96f, transformOrigin = origin) +
        fadeIn(tween(PlayerPanelEnterDurationMillis, easing = PlayerPanelEnterEasing))
}

internal fun playerSidePanelExit(slideDirection: Int, density: Density): ExitTransition {
    val offsetPx = with(density) { 28.dp.roundToPx() } * slideDirection
    val origin = TransformOrigin(if (slideDirection > 0) 1f else 0f, 0.5f)
    return slideOutHorizontally(tween(PlayerPanelExitDurationMillis, easing = PlayerPanelExitEasing)) { offsetPx } +
        scaleOut(tween(PlayerPanelExitDurationMillis, easing = PlayerPanelExitEasing), targetScale = 0.96f, transformOrigin = origin) +
        fadeOut(tween(PlayerPanelExitDurationMillis, easing = PlayerPanelExitEasing))
}

/** Subtle Lift: gentle 18dp upward drift + 0.97 -> 1.0 scale anchored bottom-end for floating cards. */
internal fun playerFloatingPanelEnter(density: Density): EnterTransition {
    val offsetPx = with(density) { 18.dp.roundToPx() }
    val origin = TransformOrigin(1f, 1f)
    return slideInVertically(tween(PlayerPanelEnterDurationMillis, easing = PlayerPanelEnterEasing)) { offsetPx } +
        scaleIn(tween(PlayerPanelEnterDurationMillis, easing = PlayerPanelEnterEasing), initialScale = 0.97f, transformOrigin = origin) +
        fadeIn(tween(PlayerPanelEnterDurationMillis, easing = PlayerPanelEnterEasing))
}

internal fun playerFloatingPanelExit(density: Density): ExitTransition {
    val offsetPx = with(density) { 18.dp.roundToPx() }
    val origin = TransformOrigin(1f, 1f)
    return slideOutVertically(tween(PlayerPanelExitDurationMillis, easing = PlayerPanelExitEasing)) { offsetPx } +
        scaleOut(tween(PlayerPanelExitDurationMillis, easing = PlayerPanelExitEasing), targetScale = 0.97f, transformOrigin = origin) +
        fadeOut(tween(PlayerPanelExitDurationMillis, easing = PlayerPanelExitEasing))
}

/** Centered modal Subtle Lift: 18dp upward drift + 0.97 -> 1.0 scale anchored center. */
internal fun playerModalPanelEnter(density: Density): EnterTransition {
    val offsetPx = with(density) { 18.dp.roundToPx() }
    return slideInVertically(tween(PlayerPanelEnterDurationMillis, easing = PlayerPanelEnterEasing)) { offsetPx } +
        scaleIn(tween(PlayerPanelEnterDurationMillis, easing = PlayerPanelEnterEasing), initialScale = 0.97f, transformOrigin = TransformOrigin.Center) +
        fadeIn(tween(PlayerPanelEnterDurationMillis, easing = PlayerPanelEnterEasing))
}

internal fun playerModalPanelExit(density: Density): ExitTransition {
    val offsetPx = with(density) { 18.dp.roundToPx() }
    return slideOutVertically(tween(PlayerPanelExitDurationMillis, easing = PlayerPanelExitEasing)) { offsetPx } +
        scaleOut(tween(PlayerPanelExitDurationMillis, easing = PlayerPanelExitEasing), targetScale = 0.97f, transformOrigin = TransformOrigin.Center) +
        fadeOut(tween(PlayerPanelExitDurationMillis, easing = PlayerPanelExitEasing))
}

// Keep the captured frame identical to the real picture so the glass reads as transparent (no dimming).
private val VideoFrameColorFilter: ColorFilter? = null

@Stable
class VideoFrameBackdrop : Backdrop, LiquidGlassBackdropHost {

    override val isCoordinatesDependent: Boolean = true

    private var frame: ImageBitmap? by mutableStateOf(null, neverEqualPolicy())

    private var frameBounds: Rect = Rect.Zero

    private var ready: Boolean by mutableStateOf(false)

    override val isReady: Boolean
        get() = ready

    internal var consumers by mutableIntStateOf(0)
        private set

    override fun acquire() {
        consumers += 1
    }

    override fun release() {
        consumers = (consumers - 1).coerceAtLeast(0)
    }

    internal fun publishFrame(image: ImageBitmap, boundsOnScreen: Rect) {
        frameBounds = boundsOnScreen
        frame = image
        if (!ready) ready = true
    }

    internal fun clearFrame() {
        frame = null
        frameBounds = Rect.Zero
        if (ready) ready = false
    }

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        val target = coordinates ?: return
        if (!target.isAttached) return
        val image = frame ?: return
        val bounds = frameBounds
        if (bounds.isEmpty) return
        val onScreen = target.positionOnScreen()
        val origin = if (onScreen.isSpecified) onScreen else target.positionInWindow()
        drawImage(
            image = image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(image.width, image.height),
            dstOffset = IntOffset(
                (bounds.left - origin.x).roundToInt(),
                (bounds.top - origin.y).roundToInt(),
            ),
            dstSize = IntSize(bounds.width.roundToInt(), bounds.height.roundToInt()),
            colorFilter = VideoFrameColorFilter,
            filterQuality = FilterQuality.Medium,
        )
    }
}

@Composable
internal expect fun rememberVideoFrameBackdrop(enabled: Boolean): VideoFrameBackdrop?

@Composable
internal expect fun rememberNativePlayerGlassHost(enabled: Boolean): NativeGlassSurfaceHost?
