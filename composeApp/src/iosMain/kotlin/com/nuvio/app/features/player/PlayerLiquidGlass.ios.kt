package com.nuvio.app.features.player

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.nuvio.app.core.ui.glass.NativeGlassSurfaceHost
import platform.UIKit.UIDevice
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Composable
internal actual fun rememberVideoFrameBackdrop(enabled: Boolean): VideoFrameBackdrop? = null

@Composable
internal actual fun rememberNativePlayerGlassHost(enabled: Boolean): NativeGlassSurfaceHost? {
    val host = remember { IosNativePlayerGlassHost(enabled) }
    SideEffect { host.setEnabled(enabled) }
    DisposableEffect(host) {
        onDispose { host.dispose() }
    }
    return host
}

internal fun isIos26OrNewer(): Boolean =
    (UIDevice.currentDevice.systemVersion.substringBefore(".").toIntOrNull() ?: 0) >= 26

@Stable
internal class IosNativePlayerGlassHost(initialEnabled: Boolean) : NativeGlassSurfaceHost {

    private data class TrackedRegion(
        val coordinates: LayoutCoordinates,
        val density: Density,
        val layoutDirection: LayoutDirection,
        val shape: Shape,
        val tint: Color,
        val alpha: Float,
    )

    private data class TrackedShade(
        val coordinates: LayoutCoordinates,
        val density: Density,
        val topAlpha: Float,
        val bottomAlpha: Float,
        val alpha: Float,
    )

    private data class PushedShade(
        val x: Double,
        val y: Double,
        val width: Double,
        val height: Double,
        val topAlpha: Double,
        val bottomAlpha: Double,
        val alpha: Double,
    )

    private data class PushedRegion(
        val x: Double,
        val y: Double,
        val width: Double,
        val height: Double,
        val topLeftRadius: Double,
        val topRightRadius: Double,
        val bottomLeftRadius: Double,
        val bottomRightRadius: Double,
        val tintRed: Double,
        val tintGreen: Double,
        val tintBlue: Double,
        val tintAlpha: Double,
        val alpha: Double,
    ) {
        fun closeEnoughTo(other: PushedRegion): Boolean =
            abs(x - other.x) < 0.1 &&
                abs(y - other.y) < 0.1 &&
                abs(width - other.width) < 0.1 &&
                abs(height - other.height) < 0.1 &&
                abs(topLeftRadius - other.topLeftRadius) < 0.25 &&
                abs(topRightRadius - other.topRightRadius) < 0.25 &&
                abs(bottomLeftRadius - other.bottomLeftRadius) < 0.25 &&
                abs(bottomRightRadius - other.bottomRightRadius) < 0.25 &&
                abs(tintRed - other.tintRed) < 0.003 &&
                abs(tintGreen - other.tintGreen) < 0.003 &&
                abs(tintBlue - other.tintBlue) < 0.003 &&
                abs(tintAlpha - other.tintAlpha) < 0.003 &&
                abs(alpha - other.alpha) < 0.003
    }

    private var bridge: NuvioPlayerBridge? = null
    // The same object is reported again after the video moved, so every report counts as a change. A
    // panel that draws its glass or its fallback depending on where the video is then draws again.
    private var surfaceCoordinates: LayoutCoordinates? by mutableStateOf(null, neverEqualPolicy())
    private var enabledState by mutableStateOf(initialEnabled)
    private var fullSurfaceState by mutableStateOf(true)
    private var bridgeAttachedState by mutableStateOf(false)
    private var coverState by mutableStateOf<State<Float>?>(null)
    private var panelHasGlassState by mutableStateOf(false)
    private var nextId = 1

    private val trackedRegions = LinkedHashMap<Int, TrackedRegion>()
    private val trackedPanels = LinkedHashMap<Int, TrackedRegion>()
    private val pushedRegions = HashMap<Int, PushedRegion>()
    private val trackedShades = LinkedHashMap<Int, TrackedShade>()
    private val pushedShades = HashMap<Int, PushedShade>()

    override val isActive: Boolean
        get() = enabledState && fullSurfaceState && bridgeAttachedState

    override val providesNativeRim: Boolean = isIos26OrNewer()

    override fun nextRegionId(): Int = nextId++

    fun setEnabled(enabled: Boolean) {
        if (enabledState == enabled) return
        enabledState = enabled
        if (!isActive) {
            clearPushedRegions()
        } else {
            reprojectAll()
        }
    }

    fun setFullSurface(fullSurface: Boolean) {
        if (fullSurfaceState == fullSurface) return
        fullSurfaceState = fullSurface
        if (!isActive) {
            clearPushedRegions()
        } else {
            reprojectAll()
        }
    }

    override val coverAlpha: Float
        get() = coverState?.value ?: 0f

    override fun setCover(alpha: State<Float>?) {
        coverState = alpha
    }

    override val controlBackingAlpha: Float
        get() = if (panelHasGlassState) 1f else coverAlpha

    fun attachBridge(newBridge: NuvioPlayerBridge) {
        if (bridge === newBridge) return
        bridge?.clearNativeGlassRegions()
        forgetPushed()
        bridge = newBridge
        bridgeAttachedState = true
        if (isActive) {
            reprojectAll()
        }
    }

    fun detachBridge(oldBridge: NuvioPlayerBridge) {
        if (bridge !== oldBridge) return
        oldBridge.clearNativeGlassRegions()
        forgetPushed()
        bridge = null
        bridgeAttachedState = false
        surfaceCoordinates = null
    }

    fun updateSurfaceCoordinates(coordinates: LayoutCoordinates) {
        if (!coordinates.isAttached) return
        surfaceCoordinates = coordinates
        if (isActive) {
            reprojectAll()
        }
    }

    fun dispose() {
        bridge?.clearNativeGlassRegions()
        forgetPushed()
        trackedRegions.clear()
        trackedPanels.clear()
        trackedShades.clear()
        bridge = null
        bridgeAttachedState = false
        surfaceCoordinates = null
    }

    override fun updateRegion(
        id: Int,
        coordinates: LayoutCoordinates,
        density: Density,
        layoutDirection: LayoutDirection,
        shape: Shape,
        tint: Color,
        alpha: Float,
    ) {
        val region = TrackedRegion(
            coordinates = coordinates,
            density = density,
            layoutDirection = layoutDirection,
            shape = shape,
            tint = tint,
            alpha = alpha,
        )
        trackedRegions[id] = region
        if (isActive) {
            projectAndPush(id, region)
        }
    }

    override fun removeRegion(id: Int) {
        trackedRegions.remove(id)
        removePushed(id)
    }

    override fun updatePanel(
        id: Int,
        coordinates: LayoutCoordinates,
        density: Density,
        layoutDirection: LayoutDirection,
        shape: Shape,
        tint: Color,
        visible: Boolean,
    ): Boolean {
        val panel = TrackedRegion(
            coordinates = coordinates,
            density = density,
            layoutDirection = layoutDirection,
            shape = shape,
            tint = tint,
            alpha = if (visible) 1f else 0f,
        )
        trackedPanels[id] = panel
        val hasGlass = placePanel(id, panel)
        refreshControlGlass()
        return hasGlass
    }

    override fun removePanel(id: Int) {
        trackedPanels.remove(id)
        removePushed(id)
        refreshControlGlass()
    }

    /** Returns true when the panel lies on the video, which is the only place with glass below it. */
    private fun placePanel(id: Int, panel: TrackedRegion): Boolean {
        val onVideo = isActive && isInsideSurface(panel.coordinates)
        if (onVideo) push(id, panel) else removePushed(id)
        return onVideo
    }

    private fun isInsideSurface(coordinates: LayoutCoordinates): Boolean {
        val surface = surfaceCoordinates?.takeIf { it.isAttached } ?: return false
        if (!coordinates.isAttached) return false
        val bounds = computeLocalBoundsPx(surface, coordinates) ?: return false
        return bounds.left >= -1f && bounds.top >= -1f &&
            bounds.right <= surface.size.width + 1f && bounds.bottom <= surface.size.height + 1f
    }

    /** Takes the glass of the controls away while a panel has glass, and gives it back afterwards. */
    private fun refreshControlGlass() {
        val panelHasGlass = trackedPanels.keys.any { it in pushedRegions }
        if (panelHasGlassState == panelHasGlass) return
        panelHasGlassState = panelHasGlass
        for ((id, region) in trackedRegions.entries.toList()) {
            projectAndPush(id, region)
        }
    }

    override fun updateShade(
        id: Int,
        coordinates: LayoutCoordinates,
        density: Density,
        topAlpha: Float,
        bottomAlpha: Float,
        alpha: Float,
    ) {
        val shade = TrackedShade(coordinates, density, topAlpha, bottomAlpha, alpha)
        trackedShades[id] = shade
        if (isActive) {
            projectAndPushShade(id, shade)
        }
    }

    override fun removeShade(id: Int) {
        trackedShades.remove(id)
        removePushedShade(id)
    }

    private fun forgetPushed() {
        pushedRegions.clear()
        pushedShades.clear()
        panelHasGlassState = false
    }

    private fun clearPushedRegions() {
        if (pushedRegions.isNotEmpty() || pushedShades.isNotEmpty()) {
            forgetPushed()
            bridge?.clearNativeGlassRegions()
        }
    }

    private fun removePushedShade(id: Int) {
        if (pushedShades.remove(id) != null) {
            bridge?.removeNativeGlassShade(id)
        }
    }

    private fun projectAndPushShade(id: Int, shade: TrackedShade) {
        val activeBridge = bridge ?: return
        val surface = surfaceCoordinates ?: return
        if (!surface.isAttached || !shade.coordinates.isAttached || shade.alpha <= 0.001f) {
            removePushedShade(id)
            return
        }
        val bounds = computeLocalBoundsPx(surface, shade.coordinates) ?: return
        val scale = shade.density.density.coerceAtLeast(1f).toDouble()
        val next = PushedShade(
            x = bounds.left.toDouble() / scale,
            y = bounds.top.toDouble() / scale,
            width = bounds.width.toDouble() / scale,
            height = bounds.height.toDouble() / scale,
            topAlpha = shade.topAlpha.toDouble(),
            bottomAlpha = shade.bottomAlpha.toDouble(),
            alpha = shade.alpha.coerceIn(0f, 1f).toDouble(),
        )
        if (pushedShades[id] == next) return
        pushedShades[id] = next
        activeBridge.setNativeGlassShade(
            id = id,
            x = next.x,
            y = next.y,
            width = next.width,
            height = next.height,
            topAlpha = next.topAlpha,
            bottomAlpha = next.bottomAlpha,
            alpha = next.alpha,
        )
    }

    private fun removePushed(id: Int) {
        if (pushedRegions.remove(id) != null) {
            bridge?.removeNativeGlassRegion(id)
        }
    }

    private fun reprojectAll() {
        for ((id, shade) in trackedShades.entries.toList()) {
            projectAndPushShade(id, shade)
        }
        for ((id, panel) in trackedPanels.entries.toList()) {
            placePanel(id, panel)
        }
        refreshControlGlass()
        for ((id, region) in trackedRegions.entries.toList()) {
            projectAndPush(id, region)
        }
    }

    private fun projectAndPush(id: Int, region: TrackedRegion) {
        if (panelHasGlassState) removePushed(id) else push(id, region)
    }

    private fun push(id: Int, region: TrackedRegion) {
        val activeBridge = bridge ?: return
        val surface = surfaceCoordinates ?: return
        if (!isActive || !surface.isAttached || !region.coordinates.isAttached) {
            removePushed(id)
            return
        }
        if (region.alpha <= 0.001f) {
            removePushed(id)
            return
        }

        val boundsPx = computeLocalBoundsPx(surface, region.coordinates) ?: return
        if (boundsPx.width <= 1f || boundsPx.height <= 1f) {
            removePushed(id)
            return
        }

        val scale = region.density.density.coerceAtLeast(1f).toDouble()
        val sizePx = Size(boundsPx.width, boundsPx.height)
        val (tlPx, trPx, blPx, brPx) = resolveCornerRadiiPx(
            shape = region.shape,
            size = sizePx,
            density = region.density,
            layoutDirection = region.layoutDirection,
        )

        val next = PushedRegion(
            x = boundsPx.left.toDouble() / scale,
            y = boundsPx.top.toDouble() / scale,
            width = boundsPx.width.toDouble() / scale,
            height = boundsPx.height.toDouble() / scale,
            topLeftRadius = tlPx.toDouble() / scale,
            topRightRadius = trPx.toDouble() / scale,
            bottomLeftRadius = blPx.toDouble() / scale,
            bottomRightRadius = brPx.toDouble() / scale,
            tintRed = region.tint.red.toDouble(),
            tintGreen = region.tint.green.toDouble(),
            tintBlue = region.tint.blue.toDouble(),
            tintAlpha = region.tint.alpha.toDouble(),
            alpha = region.alpha.coerceIn(0f, 1f).toDouble(),
        )

        val previous = pushedRegions[id]
        if (previous != null && previous.closeEnoughTo(next)) return

        pushedRegions[id] = next
        activeBridge.setNativeGlassRegion(
            id = id,
            x = next.x,
            y = next.y,
            width = next.width,
            height = next.height,
            topLeftRadius = next.topLeftRadius,
            topRightRadius = next.topRightRadius,
            bottomLeftRadius = next.bottomLeftRadius,
            bottomRightRadius = next.bottomRightRadius,
            tintRed = next.tintRed,
            tintGreen = next.tintGreen,
            tintBlue = next.tintBlue,
            tintAlpha = next.tintAlpha,
            alpha = next.alpha,
        )
    }

    private fun computeLocalBoundsPx(
        surface: LayoutCoordinates,
        target: LayoutCoordinates,
    ): Rect? = try {
        if (surface.findRootCoordinates() === target.findRootCoordinates()) {
            surface.localBoundingBoxOf(target, clipBounds = false)
        } else {
            val targetTopLeft = target.localToScreen(Offset.Zero)
            val targetBottomRight = target.localToScreen(
                Offset(target.size.width.toFloat(), target.size.height.toFloat()),
            )
            val surfaceOrigin = surface.positionOnScreen().takeIf { it.isSpecified } ?: surface.positionInWindow()
            if (targetTopLeft.isSpecified && targetBottomRight.isSpecified) {
                val left = min(targetTopLeft.x, targetBottomRight.x) - surfaceOrigin.x
                val top = min(targetTopLeft.y, targetBottomRight.y) - surfaceOrigin.y
                val right = max(targetTopLeft.x, targetBottomRight.x) - surfaceOrigin.x
                val bottom = max(targetTopLeft.y, targetBottomRight.y) - surfaceOrigin.y
                Rect(left = left, top = top, right = right, bottom = bottom)
            } else {
                val targetOrigin = target.positionOnScreen().takeIf { it.isSpecified } ?: target.positionInWindow()
                val offset = targetOrigin - surfaceOrigin
                Rect(
                    left = offset.x,
                    top = offset.y,
                    right = offset.x + target.size.width.toFloat(),
                    bottom = offset.y + target.size.height.toFloat(),
                )
            }
        }
    } catch (_: Exception) {
        null
    }

    private fun resolveCornerRadiiPx(
        shape: Shape,
        size: Size,
        density: Density,
        layoutDirection: LayoutDirection,
    ): FloatArray {
        if (shape !is CornerBasedShape) return floatArrayOf(0f, 0f, 0f, 0f)
        val topStart = shape.topStart.toPx(size, density)
        val topEnd = shape.topEnd.toPx(size, density)
        val bottomEnd = shape.bottomEnd.toPx(size, density)
        val bottomStart = shape.bottomStart.toPx(size, density)
        return if (layoutDirection == LayoutDirection.Rtl) {
            floatArrayOf(topEnd, topStart, bottomEnd, bottomStart)
        } else {
            floatArrayOf(topStart, topEnd, bottomStart, bottomEnd)
        }
    }
}
