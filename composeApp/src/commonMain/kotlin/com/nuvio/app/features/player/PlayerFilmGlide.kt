package com.nuvio.app.features.player

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.width
import kotlin.math.abs
import kotlin.math.exp

/** How strongly the spring pulls the film. It is damped so that by itself it never swings past its goal. */
private const val GlideSpring = 15f
private const val GlideLongestStepMillis = 20f
/** So close, in dp, and so slow, in dp a second, that the film is there. */
private const val GlideRestDistance = 0.15f
private const val GlideRestSpeed = 10f

/** Shares of the way aside. The player's own buttons are gone before the stage shows, so the title is never there twice. */
private const val ControlsGoneAt = 0.28f
private const val StageShowsFrom = 0.42f
private const val StageShowsWithin = 0.5f

/** Where the way is longer, the finger still only has to go as far as on a way of this length to close the panel. */
private val LongestPull = 420.dp
private const val PullPastTheEnd = 0.12f
/** How much of a quick swipe counts as way that is already made. */
private const val FlickSeconds = 0.12f
private const val FastestFlick = 8f
private const val StaysAsideFrom = 0.6f

private const val PanelSwapDelayMillis = 70
private const val PanelSwapInMillis = 220
private const val PanelSwapSlideMillis = 340
private const val PanelSwapOutMillis = 110
private val PanelSwapEasing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

/** Where the film is, in dp, and how far it has moved [aside]: 0 is the whole screen, 1 its place on the stage. */
@Immutable
internal data class FilmPlace(val x: Float, val y: Float, val width: Float, val height: Float, val aside: Float) {
    constructor(rect: SideStageRect, aside: Float) :
        this(rect.x.value, rect.y.value, rect.width.value, rect.height.value, aside)

    val rect: SideStageRect get() = SideStageRect(x.dp, y.dp, width.dp, height.dp)

    inline fun with(other: FilmPlace, combine: (Float, Float) -> Float): FilmPlace = FilmPlace(
        x = combine(x, other.x),
        y = combine(y, other.y),
        width = combine(width, other.width),
        height = combine(height, other.height),
        aside = combine(aside, other.aside),
    )

    fun largest(): Float = maxOf(maxOf(abs(x), abs(y)), maxOf(abs(width), abs(height)))
}

private val Still = FilmPlace(0f, 0f, 0f, 0f, 0f)

/**
 * One way of the film between the whole screen and its place on the stage. A spring moves it, and the panel and the
 * buttons go with it. A new way starts where the film is and as fast as it is, so it can turn around at any moment.
 * The place is only read while drawing, so nothing is composed or measured again while the film moves.
 */
@Stable
internal class FilmGlide(after: FilmGlide?, val to: SideStageRect, val full: SideStageRect) {
    val goesBack: Boolean = to == full
    private val whole = FilmPlace(full, aside = 0f)
    private val goal = FilmPlace(to, aside = if (goesBack) 0f else 1f)

    private var place: FilmPlace by mutableStateOf(after?.place ?: goal)
    private var speed: FilmPlace = after?.speed ?: Still
    /** Handed on, so that a film that turns around does not stop for a frame. */
    private var lastFrameNanos: Long? = after?.lastFrameNanos
    private var pulledTo = 0f

    var isMoving by mutableStateOf(after != null)
        private set

    /** The finger pulls the panel, and the film with it. */
    var isHeld by mutableStateOf(false)
        private set

    val rect: SideStageRect get() = place.rect
    val aside: Float get() = place.aside

    /** The film has the whole screen and stands still. */
    val isFull: Boolean get() = goesBack && !isMoving

    /** The film stands in its place on the stage. */
    val standsAside: Boolean get() = !goesBack && !isMoving

    val controlsAlpha: Float get() = eased((ControlsGoneAt - aside) / ControlsGoneAt)
    val stageAlpha: Float get() = eased((aside - StageShowsFrom) / StageShowsWithin)
    val showsStage: Boolean by derivedStateOf { aside > StageShowsFrom }

    /** How far the edge of the film that the panel hangs on still is from where it will be on the [stage]. */
    fun edgeShift(stage: SideStageLayout): Dp =
        if (stage.panelIsBelow()) {
            (place.y + place.height).dp - stage.video.y - stage.video.height
        } else {
            (place.x + place.width).dp - stage.video.x - stage.video.width
        }

    /** The film has made so much room that some of the panel is on the screen. */
    fun showsPanel(stage: SideStageLayout): Boolean =
        if (stage.panelIsBelow()) {
            stage.panel.y + edgeShift(stage) < full.height
        } else {
            stage.panel.x + edgeShift(stage) < full.width
        }

    fun corner(screenCorner: Dp): Dp = lerp(screenCorner, SideStageVideoCorner, aside.coerceIn(0f, 1f))

    /** [rect] from the left side, also where people read from right to left. */
    fun frame(direction: LayoutDirection): DpRect {
        val now = rect
        val left = if (direction == LayoutDirection.Ltr) now.x else full.width - now.x - now.width
        return DpRect(left, now.y, left + now.width, now.y + now.height)
    }

    /**
     * Building the panel can hold up the first frames. The film then waits instead of jumping to where it
     * would have been by now.
     */
    suspend fun move() {
        while (isMoving && !isHeld) {
            // Moves within the frame, before it is composed. A new way that starts in this frame then has this step too.
            withFrameNanos { now ->
                val millis = (now - (lastFrameNanos ?: now)) / 1_000_000f
                lastFrameNanos = now
                if (isMoving && !isHeld) step(millis.coerceIn(0f, GlideLongestStepMillis) / 1_000f)
            }
        }
    }

    private fun step(seconds: Float) {
        val fade = exp(-GlideSpring * seconds)
        val distance = place.with(goal) { at, end -> at - end }
        val push = speed.with(distance) { fast, far -> fast + far * GlideSpring }
        val left = distance.with(push) { far, pushed -> (far + pushed * seconds) * fade }
        speed = push.with(left) { pushed, far -> pushed * fade - far * GlideSpring }
        place = goal.with(left) { end, far -> end + far }
        val isThere = left.largest() < GlideRestDistance && speed.largest() < GlideRestSpeed
        // A quick swipe must not make the film larger than the screen.
        if (isThere || (goesBack && place.aside <= 0f)) {
            place = goal
            speed = Still
            isMoving = false
        }
    }

    private fun hold() {
        isHeld = true
        isMoving = true
        pulledTo = place.aside
        speed = Still
    }

    /** Takes the film back by this [share] of the whole way. Pulled the other way it gives only a little. */
    fun pull(share: Float) {
        if (goesBack) return
        if (!isHeld) hold()
        pulledTo = (pulledTo - share).coerceAtLeast(0f)
        val aside = if (pulledTo > 1f) 1f + (pulledTo - 1f) * PullPastTheEnd else pulledTo
        place = whole.with(goal) { start, end -> start + (end - start) * aside }
    }

    /**
     * The film goes on as fast as the finger was. True when that was far or fast enough for the whole screen: it
     * stays aside from [staysFrom] on.
     */
    fun letGo(sharePerSecond: Float = 0f, staysFrom: Float = StaysAsideFrom): Boolean {
        if (!isHeld) return false
        isHeld = false
        val flick = sharePerSecond.coerceIn(-FastestFlick, FastestFlick)
        speed = whole.with(goal) { start, end -> (start - end) * flick }
        return place.aside - flick * FlickSeconds < staysFrom
    }
}

private fun eased(share: Float): Float = FastOutSlowInEasing.transform(share.coerceIn(0f, 1f))

/** A turned screen, or anything else that is not a panel opening or closing, puts the film there at once. */
internal fun nextFilmGlide(previous: FilmGlide?, goal: SideStageRect, full: SideStageRect, canGlide: Boolean): FilmGlide {
    val glides = previous != null && previous.full == full && canGlide && full.width > 0.dp && full.height > 0.dp
    return FilmGlide(after = previous.takeIf { glides }, to = goal, full = full)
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
    LaunchedEffect(glide, glide.isHeld) { glide.move() }
    return glide
}

/** The way the film goes, for the panel beside it. Null where no film moves. */
internal val LocalFilmGlide = compositionLocalOf<FilmGlide?> { null }

/** For the player, while the film does not have the whole screen. */
@Composable
internal fun rememberSmallFilm(glide: FilmGlide, behind: Color): PlayerSmallFilm? {
    val direction = LocalLayoutDirection.current
    val isFull = glide.isFull
    val isMoving = glide.isMoving
    return remember(glide, isFull, isMoving, behind, direction) {
        if (isFull) return@remember null
        PlayerSmallFilm(
            size = DpSize(glide.to.width, glide.to.height),
            isMoving = isMoving,
            behind = behind,
            frame = { glide.frame(direction) },
            isReturning = glide.goesBack,
        )
    }
}

/**
 * Keeps the subtitles in the lower part of a film that moves. They are laid out once, for the size the film will
 * have, and only scaled on the way.
 */
internal fun Modifier.onSmallFilm(film: PlayerSmallFilm): Modifier = layout { measurable, constraints ->
    val width = film.size.width.roundToPx().coerceAtLeast(1)
    val height = film.size.height.roundToPx().coerceAtLeast(1)
    val content = measurable.measure(Constraints.fixed(width, height))
    val widest = constraints.maxWidth / width.toFloat()
    layout(constraints.maxWidth, constraints.maxHeight) {
        content.placeWithLayer(0, 0) {
            val frame = film.frame()
            // The text is always as large as in a film of this height, so it does not jump where the way begins and ends.
            val scale = (subtitleScale(frame.height) / subtitleScale(film.size.height)).coerceAtMost(widest)
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = scale
            scaleY = scale
            translationX = frame.left.toPx() + (frame.width.toPx() - width * scale) / 2f
            translationY = frame.bottom.toPx() - height * scale
        }
    }
}

/** True once the film has arrived on the stage, until it is to go back. */
@Composable
internal fun rememberFilmFitsStage(onStage: Boolean, glide: FilmGlide): Boolean {
    var fits by remember { mutableStateOf(false) }
    LaunchedEffect(onStage, glide.isMoving) {
        if (!onStage) {
            fits = false
        } else if (!glide.isMoving) {
            fits = true
        }
    }
    return onStage && fits
}

/** What stands around the small film. While it fades out it keeps its place, and [content] is told that it leaves. */
@Composable
internal fun BesideFilm(layout: SideStageLayout?, content: @Composable (SideStageLayout, leaves: Boolean) -> Unit) {
    val glide = LocalFilmGlide.current
    var shown by remember { mutableStateOf(layout) }
    SideEffect { if (layout != null) shown = layout }
    val leaves = layout == null
    if (leaves && glide?.showsStage != true) return
    val current = layout ?: shown ?: return
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = glide?.stageAlpha ?: 1f }) { content(current, leaves) }
}

/** True from the moment the panel closes together with the stage. Another panel that takes its place does not count. */
@Composable
internal fun rememberLeavesWithFilm(visible: Boolean, onStage: Boolean): Boolean {
    val wasVisible = remember { booleanArrayOf(false) }
    val leaves = remember(visible, onStage) { wasVisible[0] && !visible && !onStage }
    SideEffect { wasVisible[0] = visible }
    return leaves
}

private fun SideStageLayout.panelIsBelow(): Boolean = panel.y >= video.y + video.height

/** True when the panel opens with the film and comes in from outside the screen, so it needs no fade of its own. */
@Composable
internal fun rememberComesWithFilm(visible: Boolean, glide: FilmGlide?, stage: SideStageLayout?): Boolean =
    // Settled when it opens. Halfway a panel that already stands there must not start to fade.
    remember(visible) {
        Snapshot.withoutReadObservation {
            glide != null && stage != null && glide.isMoving && !glide.showsPanel(stage)
        }
    }

/** False once the film has pushed the panel out of the screen. Only then is it composed again. */
@Composable
internal fun rememberPanelInSight(glide: FilmGlide?, stage: SideStageLayout?): State<Boolean> =
    remember(glide, stage) { derivedStateOf { glide != null && stage != null && glide.showsPanel(stage) } }

/** The panel hangs on the edge of the film: it pushes the film aside, and the film pushes it out again. */
internal fun Modifier.panelWithFilm(glide: FilmGlide, stage: SideStageLayout, slideDirection: Int): Modifier =
    graphicsLayer {
        val shift = glide.edgeShift(stage).toPx()
        if (stage.panelIsBelow()) translationY = shift else translationX = shift * slideDirection
    }

/** What stands below the film goes with its lower edge. */
@Composable
internal fun Modifier.belowFilm(stage: SideStageLayout): Modifier {
    val glide = LocalFilmGlide.current ?: return this
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    return graphicsLayer {
        val film = glide.rect
        translationY = (film.y + film.height - stage.video.y - stage.video.height).toPx()
        if (!stage.panelIsBelow()) translationX = (film.x - stage.video.x).toPx() * direction
    }
}

/** A panel on its way out is no longer there for a finger, so a second tap does not choose anything again. */
internal fun Modifier.ignoresTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}

/**
 * Swiping the panel away brings the film back, and the panel stays under the finger. What scrolls the same way in the
 * panel comes first.
 */
@Composable
internal fun Modifier.pullsFilmBack(
    glide: FilmGlide,
    stage: SideStageLayout,
    slideDirection: Int,
    enabled: Boolean,
    onBack: () -> Unit,
): Modifier {
    val below = stage.panelIsBelow()
    val edge = if (below) stage.video.y + stage.video.height else stage.video.x + stage.video.width
    val length = ((if (below) glide.full.height else glide.full.width) - edge).coerceAtLeast(1.dp)
    val way = with(LocalDensity.current) { length.toPx() } * if (below) 1 else slideDirection
    val staysFrom = 1f - (1f - StaysAsideFrom) * (LongestPull / length).coerceAtMost(1f)
    val latestOnBack = rememberUpdatedState(onBack)
    DisposableEffect(glide, enabled) {
        // Closed by something else under the finger.
        onDispose { glide.letGo() }
    }
    return draggable(
        state = rememberDraggableState { delta -> glide.pull(delta / way) },
        orientation = if (below) Orientation.Vertical else Orientation.Horizontal,
        enabled = enabled && !glide.goesBack,
        onDragStopped = { velocity -> if (glide.letGo(velocity / way, staysFrom)) latestOnBack.value() },
    )
}

/** One panel takes the place of another. The film stays where it is. */
internal fun sideStagePanelFadeIn(): EnterTransition =
    fadeIn(tween(PanelSwapInMillis, delayMillis = PanelSwapDelayMillis))

internal fun sideStagePanelFadeOut(): ExitTransition = fadeOut(tween(PanelSwapOutMillis))

internal fun sideStagePanelEnter(slideDirection: Int, density: Density): EnterTransition {
    val distance = with(density) { 36.dp.roundToPx() } * slideDirection
    return slideInHorizontally(tween(PanelSwapSlideMillis, PanelSwapDelayMillis, PanelSwapEasing)) { distance }
}

internal fun sideStagePanelExit(slideDirection: Int, density: Density): ExitTransition {
    val distance = with(density) { 28.dp.roundToPx() } * slideDirection
    return slideOutHorizontally(tween(PanelSwapOutMillis)) { distance }
}
