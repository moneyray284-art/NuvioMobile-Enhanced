package com.nuvio.app.features.player.seekpreview

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.glass.LocalNativeGlassSurfaceHost
import com.nuvio.app.features.player.PlayerResizeMode
import kotlin.math.abs
import kotlin.time.TimeSource

/** A picture this close to where you let go is good enough to stand in for the video. */
private const val LandingPictureWithinMs = 15_000L

/**
 * After you let go of the seek bar, the picture you chose covers the screen until the video has
 * really got there. Without it the old frame stays up for a second or two while the stream loads,
 * which looks like the wrong scene opened.
 */
internal class SeekLanding(val targetMs: Long, val bitmap: ImageBitmap) {
    val started = TimeSource.Monotonic.markNow()
}

/** The landing for a release at [targetMs], or null when no picture close to it is showing. */
internal fun SeekPreviewController.landingFor(targetMs: Long): SeekLanding? {
    val shown = frame ?: return null
    if (abs(shown.positionMs - targetMs) > LandingPictureWithinMs) return null
    return SeekLanding(targetMs, shown.bitmap)
}

/**
 * Why the cover can come off now, or null to keep it. The video has got there when it plays on
 * from the new spot, or (when paused) once loading has finished. Gives up after 8 s.
 */
internal fun SeekLanding.doneReason(
    positionMs: Long,
    isPlaying: Boolean,
    isLoading: Boolean,
    sawLoading: Boolean,
): String? {
    val elapsedMs = started.elapsedNow().inWholeMilliseconds
    val ahead = positionMs - targetMs
    return when {
        elapsedMs >= 8_000L -> "gave up waiting"
        isPlaying && !isLoading && ahead in 250L..5_000L -> "video is playing from there"
        !isPlaying && !isLoading && sawLoading && abs(ahead) <= 2_000L -> "video loaded there (paused)"
        !isPlaying && !isLoading && elapsedMs >= 1_500L && abs(ahead) <= 2_000L -> "video is there (paused)"
        else -> null
    }
}

/** [resizeMode] and [zoom] are the video's, so the picture takes up the same space the video does. */
@Composable
internal fun SeekPreviewLandingCover(
    landing: SeekLanding?,
    resizeMode: PlayerResizeMode,
    zoom: Float,
    modifier: Modifier = Modifier,
) = SeekPreviewCover(picture = landing?.bitmap, resizeMode = resizeMode, zoom = zoom, shade = 0.25f, modifier = modifier)

/** Lays [picture] over the video while there is one, darkened by [shade] for buttons on top of it. */
@Composable
internal fun SeekPreviewCover(
    picture: ImageBitmap?,
    resizeMode: PlayerResizeMode,
    zoom: Float,
    shade: Float,
    modifier: Modifier = Modifier,
) {
    // Keep the last picture while fading out, so it doesn't vanish before the fade ends.
    var lastBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    if (picture != null) lastBitmap = picture
    AnimatedVisibility(
        visible = picture != null,
        enter = fadeIn(tween(120)),
        exit = fadeOut(tween(220)),
        modifier = modifier,
    ) {
        // Follows the fade above, so the buttons change backing exactly as the picture comes and goes.
        @OptIn(ExperimentalAnimationApi::class)
        val coverAlpha = transition.animateFloat(
            transitionSpec = { tween(if (targetState == EnterExitState.Visible) 120 else 220) },
            label = "seek_landing_cover_alpha",
        ) { state -> if (state == EnterExitState.Visible) 1f else 0f }
        val nativeGlassHost = LocalNativeGlassSurfaceHost.current
        DisposableEffect(nativeGlassHost, coverAlpha) {
            nativeGlassHost?.setCover(coverAlpha)
            onDispose { nativeGlassHost?.setCover(null) }
        }
        Box(Modifier.fillMaxSize().clipToBounds().background(Color.Black)) {
            lastBitmap?.let { bitmap ->
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = resizeMode.pictureContentScale(),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                        },
                )
            }
            if (shade > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = shade)))
        }
    }
}

internal fun PlayerResizeMode.pictureContentScale(): ContentScale = when (this) {
    PlayerResizeMode.Fit -> ContentScale.Fit
    PlayerResizeMode.Fill -> ContentScale.FillBounds
    PlayerResizeMode.Zoom -> ContentScale.Crop
}
