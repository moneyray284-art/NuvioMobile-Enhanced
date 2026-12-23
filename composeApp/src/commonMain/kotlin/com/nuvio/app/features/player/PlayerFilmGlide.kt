package com.nuvio.app.features.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import kotlinx.coroutines.delay

private const val GlideAsideMillis = 340
private const val GlideBackMillis = 290
private const val GlideLongestStepMillis = 20f
private const val StageEnterDelayMillis = 70
private const val StageEnterMillis = 220
private const val StageExitMillis = 110
/** The player's own buttons leave quickly, so that the title never shows twice. */
private const val ControlsLeaveForStageMillis = 80f
/** Time for the first picture at the new size, before the way the film fits its space may change. */
private const val FitAfterGlideMillis = 150L

private val GlideEasing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

/** How the picture a surface already has is shown while its size changes. */
enum class PlayerSurfaceGlide {
    /** As large as fits into the space. */
    FitPicture,

    /** As small as still covers the space. */
    FillWithPicture,
}

/**
 * One way of the film between the whole screen and its place on the stage. The [rect] is only read while
 * placing, so nothing is composed again while the film moves.
 */
@Stable
internal class FilmGlide(
    val from: SideStageRect,
    val to: SideStageRect,
    val full: SideStageRect,
    /** The size the picture was drawn for. It is kept until the film has arrived. */
    val drawnFor: SideStageRect,
    private val moves: Boolean,
) {
    private var fraction by mutableFloatStateOf(if (moves) 0f else 1f)
    private var playedMillis = 0f
    var isMoving by mutableStateOf(moves)
        private set

    val rect: SideStageRect
        get() = fraction.let { at ->
            SideStageRect(
                x = lerp(from.x, to.x, at),
                y = lerp(from.y, to.y, at),
                width = lerp(from.width, to.width, at),
                height = lerp(from.height, to.height, at),
            )
        }

    val goesBack: Boolean get() = to == full

    /** The film has the whole screen and stands still. */
    val isFull: Boolean get() = goesBack && !isMoving

    /**
     * The picture keeps its shape on the way. It always covers the small film: what a zoomed picture lacks above
     * and below would be black until the first picture of the new size.
     */
    fun surfaceGlide(resizeMode: PlayerResizeMode): PlayerSurfaceGlide? = when {
        !isMoving -> null
        drawnFor == full || resizeMode != PlayerResizeMode.Fit -> PlayerSurfaceGlide.FillWithPicture
        else -> PlayerSurfaceGlide.FitPicture
    }

    /**
     * The player's own buttons and the shade below them go with the film's clock. Otherwise a held up frame takes
     * the shade away at once, and the whole picture flashes.
     */
    val controlsLeave: FiniteAnimationSpec<Float> = tween(GlideAsideMillis) { at ->
        if (at >= 1f || !moves) 1f else (playedMillis / ControlsLeaveForStageMillis).coerceAtMost(1f)
    }

    /**
     * Building the panel can hold up the first frames. The film then waits instead of jumping to where it
     * would have been by now.
     */
    suspend fun move(durationMillis: Int) {
        var last = withFrameNanos { it }
        while (playedMillis < durationMillis) {
            val now = withFrameNanos { it }
            playedMillis += ((now - last) / 1_000_000f).coerceIn(0f, GlideLongestStepMillis)
            last = now
            fraction = GlideEasing.transform((playedMillis / durationMillis).coerceAtMost(1f))
        }
        // The last step is on screen first, so that the player gets the final size and no other.
        withFrameNanos { }
        isMoving = false
    }
}

/** A turned screen, or anything else that is not a panel opening or closing, puts the film there at once. */
internal fun nextFilmGlide(previous: FilmGlide?, goal: SideStageRect, full: SideStageRect, canGlide: Boolean): FilmGlide =
    if (previous == null || previous.full != full || !canGlide || full.width <= 0.dp || full.height <= 0.dp) {
        FilmGlide(from = goal, to = goal, full = full, drawnFor = goal, moves = false)
    } else {
        FilmGlide(
            from = previous.rect,
            to = goal,
            full = full,
            drawnFor = if (previous.isMoving) previous.drawnFor else previous.to,
            moves = true,
        )
    }

private class LastGlide {
    var glide: FilmGlide? = null
}

@Composable
internal fun rememberFilmGlide(stage: SideStageLayout?, width: Dp, height: Dp, canGlide: Boolean): FilmGlide {
    val full = SideStageRect(0.dp, 0.dp, width, height)
    val goal = stage?.video ?: full
    val last = remember { LastGlide() }
    val glide = remember(goal, full) {
        Snapshot.withoutReadObservation { nextFilmGlide(last.glide, goal, full, canGlide) }
    }
    SideEffect { last.glide = glide }
    LaunchedEffect(glide) {
        if (!glide.isMoving) return@LaunchedEffect
        glide.move(if (glide.goesBack) GlideBackMillis else GlideAsideMillis)
    }
    return glide
}

/** True once the film stands on the stage and its picture has the size it needs there. */
@Composable
internal fun rememberFilmFitsStage(onStage: Boolean, glide: FilmGlide): Boolean {
    var fits by remember { mutableStateOf(false) }
    LaunchedEffect(onStage, glide.isMoving) {
        if (!onStage) {
            fits = false
        } else if (!glide.isMoving) {
            delay(FitAfterGlideMillis)
            fits = true
        }
    }
    return onStage && fits
}

internal fun Modifier.glidingFilm(glide: FilmGlide): Modifier = layout { measurable, _ ->
    val rect = glide.rect
    val width = rect.width.roundToPx().coerceAtLeast(0)
    val height = rect.height.roundToPx().coerceAtLeast(0)
    val film = measurable.measure(Constraints.fixed(width, height))
    layout(width, height) { film.placeRelative(rect.x.roundToPx(), rect.y.roundToPx()) }
}

/** What stands around the small film. It waits until the player's own buttons are gone. */
@Composable
internal fun BesideFilm(layout: SideStageLayout?, content: @Composable (SideStageLayout) -> Unit) {
    // Kept while it fades out.
    var shown by remember { mutableStateOf(layout) }
    SideEffect { if (layout != null) shown = layout }
    AnimatedVisibility(
        visible = layout != null,
        enter = fadeIn(tween(StageEnterMillis, delayMillis = StageEnterDelayMillis)),
        exit = fadeOut(tween(StageExitMillis)),
    ) {
        (layout ?: shown)?.let { Box(Modifier.fillMaxSize()) { content(it) } }
    }
}

internal fun sideStagePanelFadeIn(): EnterTransition =
    fadeIn(tween(StageEnterMillis, delayMillis = StageEnterDelayMillis))

internal fun sideStagePanelFadeOut(): ExitTransition = fadeOut(tween(StageExitMillis))

/** The panel follows the film's way: it comes from the side the film makes room for. */
internal fun sideStagePanelEnter(slideDirection: Int, density: Density): EnterTransition {
    val distance = with(density) { 36.dp.roundToPx() } * slideDirection
    return slideInHorizontally(tween(GlideAsideMillis, StageEnterDelayMillis, GlideEasing)) { distance }
}

internal fun sideStagePanelExit(slideDirection: Int, density: Density): ExitTransition {
    val distance = with(density) { 28.dp.roundToPx() } * slideDirection
    return slideOutHorizontally(tween(StageExitMillis)) { distance }
}
