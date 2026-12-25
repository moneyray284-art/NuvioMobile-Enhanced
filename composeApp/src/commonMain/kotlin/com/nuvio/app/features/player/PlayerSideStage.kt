package com.nuvio.app.features.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioLoadingIndicator
import com.nuvio.app.core.ui.glass.PanelArtwork
import com.nuvio.app.core.ui.glass.panelArtwork
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_play
import nuvio.composeapp.generated.resources.compose_action_pause
import org.jetbrains.compose.resources.stringResource

internal val SideStageVideoCorner = 14.dp
internal val SideStagePanelCorner = 24.dp

private val StageMargin = 12.dp
private val StageGap = 16.dp
private val StageInfoGap = 10.dp
private val StageInfoHeight = 96.dp
/** Room for the buttons and the badges on lines of their own. */
private val StageInfoMaxHeight = 168.dp
private val StageMinVideoWidth = 180.dp
private val StageMinPanelWidth = 300.dp
private val StageMaxPanelWidth = 520.dp
private val StageMinPanelHeight = 240.dp
private val StageKeyboardGap = 8.dp
internal const val StagePanelShare = 0.56f
/** The party stays open while people watch, so more of the screen is left to the film. */
internal const val StagePartyPanelShare = 0.44f

@Immutable
internal data class SideStageRect(val x: Dp, val y: Dp, val width: Dp, val height: Dp)

/** Where the film, the title below it and the panel go while a panel is open beside the film. */
@Immutable
internal data class SideStageLayout(
    val video: SideStageRect,
    val info: SideStageRect,
    val panel: SideStageRect,
)

/** The stage the open panel belongs to, or null when the panel lies over the film. */
internal val LocalPlayerSideStage = compositionLocalOf<SideStageLayout?> { null }

/**
 * A film that is zoomed in or stretched to the whole screen keeps the shape of the screen when it gets
 * small. With the shape of the video it would first arrive as a cut-out and then jump to the whole
 * picture. An upright screen is too tall for that.
 */
internal fun smallFilmKeepsScreenShape(width: Dp, height: Dp, resizeMode: PlayerResizeMode, zoom: Float): Boolean =
    width > height && (resizeMode != PlayerResizeMode.Fit || zoom != 1f)

/**
 * Sideways the panel takes the end of the screen and the film the rest; upright the film is on top and
 * the panel below it. Null when the screen is too small for both, so the panel lies over the film.
 */
internal fun sideStageLayout(
    width: Dp,
    height: Dp,
    safeStart: Dp,
    safeEnd: Dp,
    safeTop: Dp,
    safeBottom: Dp,
    videoAspectRatio: Float,
    panelShare: Float = StagePanelShare,
): SideStageLayout? {
    val aspect = if (videoAspectRatio > 0f) videoAspectRatio.coerceIn(1.2f, 2.6f) else 16f / 9f
    val start = safeStart.coerceAtLeast(StageMargin)
    val end = safeEnd.coerceAtLeast(StageMargin)
    val top = safeTop.coerceAtLeast(StageMargin)
    val bottom = safeBottom.coerceAtLeast(StageMargin)
    val usableWidth = width - start - end
    val usableHeight = height - top - bottom
    val infoTotal = StageInfoGap + StageInfoHeight

    if (width > height) {
        val panelWidth = ((usableWidth - StageGap) * panelShare).coerceIn(StageMinPanelWidth, StageMaxPanelWidth)
        val columnWidth = usableWidth - StageGap - panelWidth
        val maxVideoHeight = usableHeight - infoTotal
        if (columnWidth < StageMinVideoWidth || maxVideoHeight < StageMinVideoWidth / aspect ||
            usableHeight < StageMinPanelHeight
        ) {
            return null
        }
        val videoHeight = (columnWidth / aspect).coerceAtMost(maxVideoHeight)
        val videoWidth = videoHeight * aspect
        val x = start + (columnWidth - videoWidth) / 2f
        val infoHeight = (usableHeight - videoHeight - StageInfoGap).coerceIn(StageInfoHeight, StageInfoMaxHeight)
        val y = top + (usableHeight - videoHeight - StageInfoGap - infoHeight) / 2f
        return SideStageLayout(
            video = SideStageRect(x, y, videoWidth, videoHeight),
            info = SideStageRect(x, y + videoHeight + StageInfoGap, videoWidth, infoHeight),
            panel = SideStageRect(start + columnWidth + StageGap, top, panelWidth, usableHeight),
        )
    }

    val videoHeight = (usableWidth / aspect).coerceAtMost(usableHeight * 0.4f)
    val videoWidth = videoHeight * aspect
    val panelY = top + videoHeight + infoTotal + StageGap
    val panelHeight = height - bottom - panelY
    if (videoWidth < StageMinVideoWidth || panelHeight < StageMinPanelHeight) return null
    return SideStageLayout(
        video = SideStageRect(start + (usableWidth - videoWidth) / 2f, top, videoWidth, videoHeight),
        info = SideStageRect(start, top + videoHeight + StageInfoGap, usableWidth, StageInfoHeight),
        panel = SideStageRect(start, panelY, usableWidth, panelHeight),
    )
}

@Composable
internal fun rememberSideStageLayout(
    width: Dp,
    height: Dp,
    videoAspectRatio: Float,
    panelShare: Float = StagePanelShare,
    keepsScreenShape: Boolean = false,
): SideStageLayout? {
    val aspect = if (keepsScreenShape && height > 0.dp) width / height else videoAspectRatio
    val safe = WindowInsets.safeDrawing.asPaddingValues()
    val direction = LocalLayoutDirection.current
    val start = safe.calculateStartPadding(direction)
    val end = safe.calculateEndPadding(direction)
    val top = safe.calculateTopPadding()
    val bottom = safe.calculateBottomPadding()
    return remember(width, height, start, end, top, bottom, aspect, panelShare) {
        sideStageLayout(width, height, start, end, top, bottom, aspect, panelShare)
    }
}

/** Keeps the panel above a [keyboard] of that height. Upright it slides up over the title, never over the film. */
internal fun SideStageLayout.aboveKeyboard(screenHeight: Dp, keyboard: Dp): SideStageLayout {
    val bottom = screenHeight - keyboard - StageKeyboardGap
    if (keyboard <= 0.dp || panel.y + panel.height <= bottom) return this
    val belowFilm = video.y + video.height + StageMargin
    val top = if (panel.y >= belowFilm) (bottom - StageMinPanelHeight).coerceIn(belowFilm, panel.y) else panel.y
    return copy(panel = panel.copy(y = top, height = (bottom - top).coerceAtLeast(0.dp)))
}

/** False while the panel had to slide over the title and the buttons. */
internal val SideStageLayout.showsInfo: Boolean
    get() = panel.x >= info.x + info.width || panel.y >= info.y + info.height

/** Reads the keyboard, so call it where only the panel or the line below the film is composed again. */
@Composable
internal fun SideStageLayout.aboveKeyboard(screenHeight: Dp): SideStageLayout {
    val density = LocalDensity.current
    val keyboard = with(density) { WindowInsets.ime.getBottom(density).toDp() }
    return aboveKeyboard(screenHeight, keyboard)
}

internal val StageBackground = Color(0xFF090B10)

/**
 * Fills the space around the film with the title's colors. It lies on top of the film and is open where the film is, so
 * the two meet in one clean edge. The picture is already blurred, so this only draws it.
 */
@Composable
internal fun SideStageBackdrop(glide: FilmGlide, artwork: PanelArtwork?, modifier: Modifier = Modifier) {
    if (glide.isFull) return
    val screenCorner = rememberScreenCorner()
    val film = remember { Path() }
    Box(
        modifier
            .drawWithContent {
                val frame = glide.frame(layoutDirection)
                val open = Rect(frame.left.toPx(), frame.top.toPx(), frame.right.toPx(), frame.bottom.toPx())
                film.reset()
                film.addSmoothCorners(open, glide.corner(screenCorner).toPx())
                clipPath(film, ClipOp.Difference) { this@drawWithContent.drawContent() }
            }
            .background(StageBackground)
            .then(if (artwork != null) Modifier.panelArtwork(artwork) else Modifier),
    )
}

/**
 * How round the corners of the screen are. A phone keeps its safe area just as far away from the edge as its corners
 * are round, so a film that leaves the edge starts with the shape of the screen.
 */
@Composable
private fun rememberScreenCorner(): Dp {
    val safe = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top).asPaddingValues()
    return maxOf(
        safe.calculateTopPadding(),
        safe.calculateLeftPadding(LayoutDirection.Ltr),
        safe.calculateRightPadding(LayoutDirection.Ltr),
    )
}

/** The rounder corners of iOS: the curve begins earlier and there is no point where it meets the straight edge. */
internal fun Path.addSmoothCorners(rect: Rect, radius: Float) {
    val longest = rect.minDimension / 2f
    val r = radius.coerceIn(0f, longest / SmoothCornerReach)
    if (r <= 0f) {
        addRect(rect)
        return
    }
    val reach = r * SmoothCornerReach
    // Along one edge into the corner, and out of it along the next. (ax, ay) goes back along the first edge, (bx, by)
    // along the second.
    fun corner(x: Float, y: Float, ax: Float, ay: Float, bx: Float, by: Float) {
        fun px(a: Float, b: Float) = x + (ax * a + bx * b) * r
        fun py(a: Float, b: Float) = y + (ay * a + by * b) * r
        lineTo(x + ax * reach, y + ay * reach)
        cubicTo(px(1.0885f, 0f), py(1.0885f, 0f), px(0.8684f, 0f), py(0.8684f, 0f), px(0.6315f, 0.0749f), py(0.6315f, 0.0749f))
        cubicTo(
            px(0.3728f, 0.1691f), py(0.3728f, 0.1691f),
            px(0.1691f, 0.3728f), py(0.1691f, 0.3728f),
            px(0.0749f, 0.6315f), py(0.0749f, 0.6315f),
        )
        cubicTo(px(0f, 0.8684f), py(0f, 0.8684f), px(0f, 1.0885f), py(0f, 1.0885f), x + bx * reach, y + by * reach)
    }
    moveTo(rect.left + reach, rect.top)
    corner(rect.right, rect.top, ax = -1f, ay = 0f, bx = 0f, by = 1f)
    corner(rect.right, rect.bottom, ax = 0f, ay = -1f, bx = -1f, by = 0f)
    corner(rect.left, rect.bottom, ax = 1f, ay = 0f, bx = 0f, by = -1f)
    corner(rect.left, rect.top, ax = 0f, ay = 1f, bx = 1f, by = 0f)
    close()
}

private const val SmoothCornerReach = 1.5287f

/** The shape of the small film, for what lies on it. */
internal object SideStageVideoShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val radius = with(density) { SideStageVideoCorner.toPx() }
        return Outline.Generic(Path().apply { addSmoothCorners(size.toRect(), radius) })
    }
}

private val StagePanelTint = Brush.verticalGradient(
    0f to Color(0xFF222531).copy(alpha = 0.42f),
    1f to Color(0xFF0E0F13).copy(alpha = 0.56f),
)

private val StagePanelRim = Brush.verticalGradient(
    0f to Color.White.copy(alpha = 0.26f),
    0.4f to Color.White.copy(alpha = 0.14f),
    1f to Color.White.copy(alpha = 0.08f),
)

/** A see-through panel: what lies behind it is already blurred, so a light tint is enough. */
internal fun Modifier.sideStagePanelSurface(shape: Shape): Modifier =
    clip(shape).background(StagePanelTint).border(0.85.dp, StagePanelRim, shape)

internal fun Modifier.sideStageRect(rect: SideStageRect): Modifier =
    offset(x = rect.x, y = rect.y).size(width = rect.width, height = rect.height)

/** The buttons of the strip below the small film, and the one whose panel is open. */
@Immutable
internal data class CinemaDockFit(val maxWidth: Dp, val openButton: PlayerToolbarButton?)

private val DockButtonStep = 38.dp
/** The three dots, the line before them and the padding. */
private val DockEnds = 53.dp

/**
 * Bar buttons that do not fit [maxWidth] go under the three dots. Hidden ones stay hidden. The [open] panel's
 * button is in the strip while it is open, so that there is always one that shows what is open and closes it.
 */
internal fun PlayerToolbarLayout.fittedToDock(
    maxWidth: Dp,
    open: PlayerToolbarButton? = null,
    isAvailable: (PlayerToolbarButton) -> Boolean,
): PlayerToolbarLayout {
    val capacity = ((maxWidth - DockEnds) / DockButtonStep).toInt().coerceAtLeast(0)
    val shown = if (open != null && open in overflowButtons) withPlacement(open, PlayerToolbarPlacement.BAR) else this
    val buttons = shown.visibleButtons.filter(isAvailable)
    val others = buttons.filter { it != open }
    return others.drop((capacity - (buttons.size - others.size)).coerceAtLeast(0))
        .fold(shown) { layout, button -> layout.withPlacement(button, PlayerToolbarPlacement.OVERFLOW) }
}

private val InfoGap = 4.dp
private val InfoTitleMinWidth = 104.dp
private val InfoTitleWidthBesideDock = 160.dp
private val InfoDockGap = 12.dp
private val InfoStackedHeight = 140.dp

/**
 * The title, the badges, the buttons, play/pause and the time below the small film. The buttons sit next to
 * a title that leaves room for them, else at the bottom. Badges have their own line, or none without the height.
 */
@Composable
internal fun SideStageInfo(
    layout: SideStageLayout,
    title: String,
    subtitle: String?,
    isPlaying: Boolean,
    isLoading: Boolean,
    snapshot: () -> PlayerPlaybackSnapshot,
    positionMs: () -> Long,
    onTogglePlayback: () -> Unit,
    onScrubChange: (Long) -> Unit,
    onScrubFinished: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onTimelineTouchChange: (Boolean) -> Unit = {},
    chapters: List<PlayerChapter> = emptyList(),
    badges: (@Composable () -> Unit)? = null,
    dock: (@Composable (maxWidth: Dp) -> Unit)? = null,
) {
    val canStack = layout.info.height >= InfoStackedHeight
    val dockMaxWidth = if (canStack) layout.info.width else layout.info.width - InfoTitleMinWidth - InfoDockGap
    Layout(
        contents = listOf(
            { SideStageTitle(title, subtitle) },
            { dock?.invoke(dockMaxWidth) },
            { badges?.invoke() },
            {
                SideStagePlayRow(isPlaying, isLoading, onTogglePlayback) {
                    SideStageProgress(
                        snapshot = snapshot,
                        positionMs = positionMs,
                        onScrubChange = onScrubChange,
                        onScrubFinished = onScrubFinished,
                        onTouchChange = onTimelineTouchChange,
                        chapters = chapters,
                        modifier = Modifier.weight(1f),
                    )
                }
            },
        ),
        modifier = modifier.sideStageRect(layout.info),
    ) { (titles, docks, badgeLines, playRows), constraints ->
        val width = constraints.maxWidth
        val gap = InfoGap.roundToPx()
        val dockGap = InfoDockGap.roundToPx()
        val loose = Constraints(maxWidth = width)
        val dockItem = docks.firstOrNull()?.measure(loose.copy(maxWidth = dockMaxWidth.roundToPx().coerceIn(0, width)))
        val playRow = playRows.first().measure(loose)
        val titleWidth = titles.first().maxIntrinsicWidth(constraints.maxHeight)
            .coerceAtMost(InfoTitleWidthBesideDock.roundToPx())
        val beside = dockItem != null && (!canStack || titleWidth + dockGap + dockItem.width <= width)
        val titleItem = titles.first().measure(
            if (beside) loose.copy(maxWidth = (width - dockGap - dockItem!!.width).coerceAtLeast(0)) else loose,
        )
        val firstRow = if (beside) maxOf(titleItem.height, dockItem!!.height) else titleItem.height
        val dockLine = if (dockItem != null && !beside) dockItem.height + gap else 0
        val badgeLine = badgeLines.firstOrNull()?.measure(loose)
            ?.takeIf { firstRow + dockLine + playRow.height + gap + it.height + gap <= constraints.maxHeight }

        layout(width, constraints.maxHeight) {
            titleItem.placeRelative(0, (firstRow - titleItem.height) / 2)
            if (beside) dockItem!!.placeRelative(width - dockItem.width, (firstRow - dockItem.height) / 2)
            var y = firstRow + gap
            if (badgeLine != null) {
                badgeLine.placeRelative(0, y)
                y += badgeLine.height + gap
            }
            playRow.placeRelative(0, y)
            if (dockItem != null && !beside) dockItem.placeRelative(0, y + playRow.height + gap)
        }
    }
}

@Composable
private fun SideStageTitle(title: String, subtitle: String?) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.76f),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SideStagePlayRow(
    isPlaying: Boolean,
    isLoading: Boolean,
    onTogglePlayback: () -> Unit,
    progress: @Composable RowScope.() -> Unit,
) {
    Row(
        // A finger that just misses the thin line must not close the panel, as a tap beside it does.
        modifier = Modifier.fillMaxWidth().pointerInput(Unit) { detectTapGestures {} },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                // Lines the icon up with the title; the touch area reaches past it.
                .offset(x = (-12).dp)
                .size(44.dp)
                .clip(CircleShape)
                .clickable(onClick = onTogglePlayback),
            contentAlignment = Alignment.Center,
        ) {
            if (isLoading) {
                NuvioLoadingIndicator(modifier = Modifier.size(22.dp))
            } else {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(
                        if (isPlaying) Res.string.compose_action_pause else Res.string.action_play,
                    ),
                    tint = Color.White,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        progress()
    }
}

/** Reads the position itself, so that only this row is drawn again while the film plays. */
@Composable
private fun SideStageProgress(
    snapshot: () -> PlayerPlaybackSnapshot,
    positionMs: () -> Long,
    onScrubChange: (Long) -> Unit,
    onScrubFinished: (Long) -> Unit,
    onTouchChange: (Boolean) -> Unit,
    chapters: List<PlayerChapter>,
    modifier: Modifier = Modifier,
) {
    val current = snapshot()
    val duration = current.durationMs
    if (duration <= 0L) return
    val position = positionMs().coerceIn(0L, duration)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SideStageTime(formatPlaybackTime(position), longest = formatPlaybackTime(duration))
        Box(Modifier.weight(1f)) {
            PlayerTimeline(
                snapshot = current,
                displayedPositionMs = position,
                onScrubChange = onScrubChange,
                onScrubFinished = onScrubFinished,
                onTouchChange = onTouchChange,
                chapters = chapters,
                cinemaStyle = true,
            )
        }
        SideStageTime(
            text = "-" + formatPlaybackTime(duration - position),
            longest = "-" + formatPlaybackTime(duration),
            alignment = Alignment.CenterEnd,
        )
    }
}

private val TimeDigit = Regex("\\d")

/** Every digit is as wide as the next, and there is room for the [longest] time, so the line beside it stands still. */
@Composable
private fun SideStageTime(text: String, longest: String, alignment: Alignment = Alignment.CenterStart) {
    val style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
    Box(contentAlignment = alignment) {
        Text(
            text = longest.replace(TimeDigit, "0"),
            style = style,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.alpha(0f).clearAndSetSemantics {},
        )
        Text(text = text, color = Color.White, style = style, maxLines = 1, softWrap = false)
    }
}
