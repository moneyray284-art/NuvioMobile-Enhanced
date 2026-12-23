package com.nuvio.app.features.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

internal data class CinemaWheelItemSpan(
    val index: Int,
    val offset: Int,
    val size: Int,
)

internal data class CinemaWheelItemVisuals(
    val scale: Float,
    val alpha: Float,
)

private const val CinemaWheelFocalAnchorFraction = 0.28f
private const val CinemaWheelMinVisibleFraction = 0.75f

private fun CinemaWheelItemSpan.isMostlyVisible(
    viewportStartOffset: Int,
    viewportEndOffset: Int,
): Boolean {
    if (size <= 0) return false
    val visibleTop = maxOf(offset, viewportStartOffset)
    val visibleBottom = minOf(offset + size, viewportEndOffset)
    val visibleHeight = (visibleBottom - visibleTop).coerceAtLeast(0)
    return visibleHeight >= size * CinemaWheelMinVisibleFraction
}

internal fun computeCinemaWheelFocalIndex(
    viewportStartOffset: Int,
    viewportEndOffset: Int,
    visibleItems: List<CinemaWheelItemSpan>,
    canScrollBackward: Boolean,
    canScrollForward: Boolean,
    itemCount: Int,
    currentFocalIndex: Int = -1,
    hysteresisPx: Float = 0f,
): Int {
    if (itemCount <= 0 || visibleItems.isEmpty()) return -1
    if (!canScrollBackward && visibleItems.first().index == 0) {
        return 0
    }
    if (!canScrollForward && visibleItems.last().index == itemCount - 1) {
        return itemCount - 1
    }
    val candidates = visibleItems.filter { it.isMostlyVisible(viewportStartOffset, viewportEndOffset) }
        .ifEmpty { visibleItems }
    val viewportHeight = (viewportEndOffset - viewportStartOffset).coerceAtLeast(1)
    val focalY = viewportStartOffset + viewportHeight * CinemaWheelFocalAnchorFraction
    var bestIndex = candidates.first().index
    var bestDistance = Float.MAX_VALUE
    var currentDistance = Float.MAX_VALUE
    for (item in candidates) {
        val center = item.offset + item.size * 0.5f
        val distance = abs(center - focalY)
        if (item.index == currentFocalIndex) {
            currentDistance = distance
        }
        if (distance < bestDistance) {
            bestDistance = distance
            bestIndex = item.index
        }
    }
    val clampedBest = bestIndex.coerceIn(0, itemCount - 1)
    if (
        currentFocalIndex in 0 until itemCount &&
        currentDistance < Float.MAX_VALUE &&
        bestDistance + hysteresisPx >= currentDistance
    ) {
        return currentFocalIndex
    }
    return clampedBest
}

internal fun computeCinemaWheelTapScrollDelta(
    item: CinemaWheelItemSpan?,
    viewportStartOffset: Int,
    viewportEndOffset: Int,
    bottomReservePx: Int,
): Float? {
    if (item == null) return null
    val effectiveBottom = (viewportEndOffset - bottomReservePx)
        .coerceAtLeast(viewportStartOffset + item.size)
    return when {
        item.offset < viewportStartOffset -> (item.offset - viewportStartOffset).toFloat()
        item.offset + item.size > effectiveBottom -> (item.offset + item.size - effectiveBottom).toFloat()
        else -> 0f
    }
}

internal fun computeCinemaWheelFocalIndex(
    layoutInfo: LazyListLayoutInfo,
    itemCount: Int,
    canScrollBackward: Boolean,
    canScrollForward: Boolean,
    currentFocalIndex: Int = -1,
    hysteresisPx: Float = 0f,
): Int {
    val visible = layoutInfo.visibleItemsInfo.map {
        CinemaWheelItemSpan(index = it.index, offset = it.offset, size = it.size)
    }
    return computeCinemaWheelFocalIndex(
        viewportStartOffset = layoutInfo.viewportStartOffset,
        viewportEndOffset = layoutInfo.viewportEndOffset,
        visibleItems = visible,
        canScrollBackward = canScrollBackward,
        canScrollForward = canScrollForward,
        itemCount = itemCount,
        currentFocalIndex = currentFocalIndex,
        hysteresisPx = hysteresisPx,
    )
}

internal fun computeCinemaWheelItemVisuals(
    itemCenterY: Float,
    viewportStartOffset: Int,
    viewportEndOffset: Int,
    isFocused: Boolean,
    isScrollInProgress: Boolean,
): CinemaWheelItemVisuals {
    val viewportHeight = (viewportEndOffset - viewportStartOffset).coerceAtLeast(1).toFloat()
    val focalY = viewportStartOffset + viewportHeight * CinemaWheelFocalAnchorFraction
    val normalizedDist = (abs(itemCenterY - focalY) / (viewportHeight * 0.55f)).coerceIn(0f, 1.5f)
    if (!isScrollInProgress) {
        return if (isFocused) {
            CinemaWheelItemVisuals(scale = 1f, alpha = 1f)
        } else {
            CinemaWheelItemVisuals(
                scale = (0.97f - normalizedDist * 0.025f).coerceIn(0.92f, 0.97f),
                alpha = (0.78f - normalizedDist * 0.14f).coerceIn(0.56f, 0.78f),
            )
        }
    }
    return CinemaWheelItemVisuals(
        scale = (1f - normalizedDist * 0.06f).coerceIn(0.90f, 1f),
        alpha = (1f - normalizedDist * 0.34f).coerceIn(0.45f, 1f),
    )
}

internal class CinemaFocalWheelController(
    val listState: LazyListState,
    private val scope: CoroutineScope,
    initialFocusIndex: Int,
    private val bottomReservePx: Int = 0,
) {
    var focusedIndex by mutableIntStateOf(initialFocusIndex.coerceAtLeast(0))
    internal var userInteracted by mutableStateOf(false)
    private var programmaticScrollDepth by mutableIntStateOf(0)
    internal val programmaticScrollActive: Boolean
        get() = programmaticScrollDepth > 0
    private var tapScrollJob: Job? = null

    fun syncInitialFocus(index: Int) {
        if (!userInteracted && index >= 0) {
            focusedIndex = index
        }
    }

    suspend fun programmaticScrollTo(index: Int, itemCount: Int, resetFocus: Boolean = false) {
        if (itemCount <= 0) return
        val target = index.coerceIn(0, itemCount - 1)
        tapScrollJob?.cancel()
        tapScrollJob = null
        if (resetFocus) {
            userInteracted = false
            focusedIndex = target
        }
        programmaticScrollDepth += 1
        try {
            listState.scrollToItem(target)
        } finally {
            programmaticScrollDepth = (programmaticScrollDepth - 1).coerceAtLeast(0)
        }
    }

    fun focusAndScrollTo(index: Int, itemCount: Int) {
        if (itemCount <= 0) return
        val target = index.coerceIn(0, itemCount - 1)
        userInteracted = true
        focusedIndex = target
        tapScrollJob?.cancel()
        tapScrollJob = null
        val layoutInfo = listState.layoutInfo
        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == target }
            ?.let { CinemaWheelItemSpan(index = it.index, offset = it.offset, size = it.size) }
        val delta = computeCinemaWheelTapScrollDelta(
            item = itemInfo,
            viewportStartOffset = layoutInfo.viewportStartOffset,
            viewportEndOffset = layoutInfo.viewportEndOffset,
            bottomReservePx = bottomReservePx,
        )
        if (delta == 0f) return
        tapScrollJob = scope.launch {
            programmaticScrollDepth += 1
            try {
                if (delta == null) {
                    listState.animateScrollToItem(index = target)
                } else {
                    listState.animateScrollBy(delta)
                }
            } finally {
                programmaticScrollDepth = (programmaticScrollDepth - 1).coerceAtLeast(0)
            }
        }
    }
}

@Composable
internal fun rememberCinemaFocalWheelController(
    listState: LazyListState,
    itemCount: Int,
    initialFocusIndex: Int = 0,
    scope: CoroutineScope,
): CinemaFocalWheelController {
    val density = LocalDensity.current
    val hysteresisPx = with(density) { 20.dp.toPx() }
    val bottomReservePx = with(density) { 96.dp.roundToPx() }
    val controller = remember(listState, scope, bottomReservePx) {
        CinemaFocalWheelController(
            listState = listState,
            scope = scope,
            initialFocusIndex = initialFocusIndex,
            bottomReservePx = bottomReservePx,
        )
    }

    LaunchedEffect(itemCount) {
        if (itemCount > 0 && controller.focusedIndex >= itemCount) {
            controller.focusedIndex = itemCount - 1
        }
    }

    LaunchedEffect(initialFocusIndex, itemCount) {
        if (itemCount > 0 && initialFocusIndex in 0 until itemCount) {
            controller.syncInitialFocus(initialFocusIndex)
        }
    }

    LaunchedEffect(listState, itemCount) {
        var lastPos = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        var userScrolledSinceTarget = false
        snapshotFlow {
            Triple(
                listState.isScrollInProgress,
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
            )
        }.collect { (inProgress, idx, off) ->
            val pos = idx to off
            if (pos != lastPos) {
                if (!controller.programmaticScrollActive) {
                    userScrolledSinceTarget = true
                    controller.userInteracted = true
                }
                lastPos = pos
            }
            if (!inProgress && userScrolledSinceTarget) {
                userScrolledSinceTarget = false
                val resolved = computeCinemaWheelFocalIndex(
                    layoutInfo = listState.layoutInfo,
                    itemCount = itemCount,
                    canScrollBackward = listState.canScrollBackward,
                    canScrollForward = listState.canScrollForward,
                    currentFocalIndex = controller.focusedIndex,
                    hysteresisPx = hysteresisPx,
                )
                if (resolved >= 0) {
                    controller.focusedIndex = resolved
                }
            }
        }
    }

    return controller
}

internal fun Modifier.cinemaWheelItemMotion(
    listState: LazyListState,
    index: Int,
    isFocused: Boolean,
): Modifier = graphicsLayer {
    val layoutInfo = listState.layoutInfo
    val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
    val visuals = if (itemInfo != null) {
        computeCinemaWheelItemVisuals(
            itemCenterY = itemInfo.offset + itemInfo.size * 0.5f,
            viewportStartOffset = layoutInfo.viewportStartOffset,
            viewportEndOffset = layoutInfo.viewportEndOffset,
            isFocused = isFocused,
            isScrollInProgress = listState.isScrollInProgress,
        )
    } else if (isFocused) {
        CinemaWheelItemVisuals(scale = 1f, alpha = 1f)
    } else {
        CinemaWheelItemVisuals(scale = 0.95f, alpha = 0.72f)
    }
    scaleX = visuals.scale
    scaleY = visuals.scale
    alpha = visuals.alpha
    transformOrigin = TransformOrigin(0f, 0.5f)
}

@Composable
internal fun CinemaCompactPanelHeader(
    title: String,
    closeContentDescription: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingContent: (@Composable RowScope.() -> Unit)? = null,
    trailingActions: (@Composable RowScope.() -> Unit)? = null,
    closeBackground: Color = CinemaCloseBackground,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            leadingContent?.invoke(this)
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 17.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                    Text(
                        text = sub,
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 11.5.sp,
                        lineHeight = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            trailingActions?.invoke(this)
            CinemaCircleCloseButton(
                contentDescription = closeContentDescription,
                onClick = onDismiss,
                background = closeBackground,
            )
        }
    }
}

private val CinemaCloseBackground = Color.White.copy(alpha = 0.11f)

@Composable
internal fun CinemaCircleCloseButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    background: Color = CinemaCloseBackground,
) {
    Box(
        modifier = modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(background)
            .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
            .semantics { this.contentDescription = contentDescription }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.90f),
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
internal fun CinemaFocalRowContainer(
    isFocused: Boolean,
    isCurrent: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    val backgroundModifier = when {
        isFocused -> Modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.12f),
                        Color.White.copy(alpha = 0.06f),
                    ),
                ),
            )
        isCurrent -> Modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.05f))
        else -> Modifier.clip(shape)
    }
    Box(modifier = modifier.fillMaxWidth().then(backgroundModifier)) {
        content()
    }
}
