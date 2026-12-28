package com.nuvio.app.features.player

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.nuvio.app.core.logging.InAppLogger
import com.nuvio.app.core.ui.nuvio
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.player_sleep_timer
import nuvio.composeapp.generated.resources.player_sleep_timer_end_of_episode
import nuvio.composeapp.generated.resources.player_sleep_timer_minutes
import nuvio.composeapp.generated.resources.player_sleep_timer_minutes_left
import nuvio.composeapp.generated.resources.player_sleep_timer_off
import org.jetbrains.compose.resources.stringResource

internal val PlayerSleepTimerMinuteOptions: List<Int> = listOf(15, 30, 45, 60, 90)

internal sealed interface PlayerSleepTimer {
    data class After(val minutes: Int) : PlayerSleepTimer
    data object EndOfEpisode : PlayerSleepTimer
}

internal data class PlayerSleepTimerControl(
    val timer: PlayerSleepTimer?,
    val minutesLeft: Int?,
    val pickerVisible: Boolean,
    val endOfEpisodeAvailable: Boolean,
    val onClick: () -> Unit,
    val onSelected: (PlayerSleepTimer?) -> Unit,
    val onDismiss: () -> Unit,
)

internal fun remainingSleepTimerMinutes(remaining: Duration): Int =
    ((remaining.inWholeMilliseconds.coerceAtLeast(0L) + 59_999L) / 60_000L).toInt()

internal fun sleepTimerAfterEpisodeSwitch(
    timer: PlayerSleepTimer?,
    previousEpisodeFinished: Boolean,
): PlayerSleepTimer? = timer.takeUnless { it == PlayerSleepTimer.EndOfEpisode && previousEpisodeFinished }

internal fun PlayerScreenRuntime.setSleepTimer(timer: PlayerSleepTimer?) {
    sleepTimerJob?.cancel()
    sleepTimerJob = null
    sleepTimer = timer
    sleepTimerMinutesLeft = null
    InAppLogger.info("Player/SleepTimer", "set timer=${timer ?: "off"}")
    when (timer) {
        null -> Unit
        PlayerSleepTimer.EndOfEpisode -> if (nextEpisodeAutoPlayAutomatic) cancelNextEpisodeAutoPlay()
        is PlayerSleepTimer.After -> {
            val deadline = TimeSource.Monotonic.markNow() + timer.minutes.minutes
            sleepTimerMinutesLeft = timer.minutes
            sleepTimerJob = scope.launch {
                while (true) {
                    val remaining = -deadline.elapsedNow()
                    if (remaining <= Duration.ZERO) break
                    sleepTimerMinutesLeft = remainingSleepTimerMinutes(remaining)
                    delay(minOf(remaining, 1.seconds))
                }
                sleepTimerJob = null
                onSleepTimerElapsed()
            }
        }
    }
}

private fun PlayerScreenRuntime.onSleepTimerElapsed() {
    InAppLogger.info("Player/SleepTimer", "elapsed, pausing playback")
    sleepTimer = null
    sleepTimerMinutesLeft = null
    cancelNextEpisodeAutoPlay()
    setPlaybackPlaying(false)
    flushWatchProgress()
}

internal fun PlayerScreenRuntime.onSleepTimerEpisodeSwitch() {
    showSleepTimerPanel = false
    val next = sleepTimerAfterEpisodeSwitch(
        timer = sleepTimer,
        previousEpisodeFinished = showNextEpisodeCard || playbackSnapshot.isEnded,
    )
    if (next != sleepTimer) setSleepTimer(next)
}

internal fun PlayerScreenRuntime.sleepTimerControl(): PlayerSleepTimerControl = PlayerSleepTimerControl(
    timer = sleepTimer,
    minutesLeft = sleepTimerMinutesLeft,
    pickerVisible = showSleepTimerPanel,
    endOfEpisodeAvailable = isSeries,
    onClick = {
        showSleepTimerPanel = !showSleepTimerPanel
        controlsActivityTick += 1
    },
    onSelected = { timer ->
        setSleepTimer(timer)
        showSleepTimerPanel = false
        controlsActivityTick += 1
    },
    onDismiss = {
        showSleepTimerPanel = false
        controlsActivityTick += 1
    },
)

@Composable
internal fun sleepTimerLabel(control: PlayerSleepTimerControl): String = when (control.timer) {
    null -> stringResource(Res.string.player_sleep_timer)
    PlayerSleepTimer.EndOfEpisode -> stringResource(Res.string.player_sleep_timer_end_of_episode)
    is PlayerSleepTimer.After ->
        stringResource(Res.string.player_sleep_timer_minutes_left, control.minutesLeft ?: control.timer.minutes)
}

@Composable
internal fun sleepTimerTint(control: PlayerSleepTimerControl): Color =
    if (control.timer != null) MaterialTheme.nuvio.colors.accent else Color.White

@Composable
internal fun sleepTimerHeading(control: PlayerSleepTimerControl): String =
    if (control.timer is PlayerSleepTimer.After) sleepTimerLabel(control) else stringResource(Res.string.player_sleep_timer)

/** Low enough to stay clear of the buttons at the top, and it cuts a row in half to show that there is more. */
private val SleepTimerCinemaMaxHeight = 206.dp
private val CinemaTopButtonsHeight = 44.dp

/**
 * [cinemaMaxHeight] is the room between the top of the screen and the seek bar in the Cinema controls. The list then
 * stands where the menu of the three dots does and scrolls, and never lies over the seek bar.
 */
@Composable
internal fun PlayerSleepTimerPopup(control: PlayerSleepTimerControl, cinemaMaxHeight: Dp = Dp.Unspecified) {
    if (!control.pickerVisible) return
    val density = LocalDensity.current
    val aboveSeekBar = cinemaMaxHeight != Dp.Unspecified
    val positionProvider = remember(density, aboveSeekBar) {
        with(density) {
            if (aboveSeekBar) {
                AboveSeekBarPositionProvider(CinemaMoreMenuLift.roundToPx())
            } else {
                AboveAnchorPositionProvider(gapPx = 8.dp.roundToPx(), edgePx = 12.dp.roundToPx())
            }
        }
    }
    val maxHeight = if (aboveSeekBar) {
        minOf(SleepTimerCinemaMaxHeight, cinemaMaxHeight - CinemaTopButtonsHeight).coerceAtLeast(96.dp)
    } else {
        Dp.Unspecified
    }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = control.onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Column(
            modifier = Modifier
                .width(172.dp)
                .heightIn(max = maxHeight)
                .playerFrostedPanelSurface(
                    shape = RoundedCornerShape(14.dp),
                    blurRadius = 16.dp,
                    tint = Color.Black.copy(alpha = 0.45f),
                    rim = true,
                )
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = sleepTimerHeading(control),
                color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            )
            SleepTimerOptions(control, besideFilm = false, modifier = Modifier.weight(1f, fill = false))
        }
    }
}

/** The times to choose from. They scroll where there is no room for all, and open at the chosen one. */
@Composable
internal fun SleepTimerOptions(control: PlayerSleepTimerControl, besideFilm: Boolean, modifier: Modifier = Modifier) {
    val choices = remember(control.endOfEpisodeAvailable) {
        listOf(null) + PlayerSleepTimerMinuteOptions.map(PlayerSleepTimer::After) +
            listOfNotNull(PlayerSleepTimer.EndOfEpisode.takeIf { control.endOfEpisodeAvailable })
    }
    val scroll = rememberScrollState()
    LaunchedEffect(Unit) {
        val visible = snapshotFlow { scroll.viewportSize }.first { it > 0 }
        val row = (visible + scroll.maxValue) / choices.size
        val chosenEnd = (choices.indexOf(control.timer) + 1) * row
        if (chosenEnd > visible) scroll.scrollTo(chosenEnd - visible + row / 2)
    }
    Column(modifier.fadeWhereItScrolls(scroll).verticalScroll(scroll)) {
        choices.forEach { choice ->
            val label = when (choice) {
                null -> stringResource(Res.string.player_sleep_timer_off)
                is PlayerSleepTimer.After -> stringResource(Res.string.player_sleep_timer_minutes, choice.minutes)
                PlayerSleepTimer.EndOfEpisode -> stringResource(Res.string.player_sleep_timer_end_of_episode)
            }
            val selected = control.timer == choice
            if (besideFilm) {
                SideStageOptionRow(
                    title = label,
                    selected = selected,
                    onClick = { control.onSelected(choice) },
                    minHeight = 40.dp, // All of them fit beside the film on a phone.
                )
            } else {
                SleepTimerOption(label = label, selected = selected, onClick = { control.onSelected(choice) })
            }
        }
    }
}

private fun Modifier.fadeWhereItScrolls(scroll: ScrollState): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val edge = 14.dp.toPx().coerceAtMost(size.height / 2)
            fun shade(left: Int) = Color.Black.copy(alpha = 1f - (left / edge).coerceIn(0f, 1f))
            drawRect(
                brush = Brush.verticalGradient(listOf(shade(scroll.value), Color.Black), startY = 0f, endY = edge),
                size = Size(size.width, edge),
                blendMode = BlendMode.DstIn,
            )
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color.Black, shade(scroll.maxValue - scroll.value)),
                    startY = size.height - edge,
                    endY = size.height,
                ),
                topLeft = Offset(0f, size.height - edge),
                size = Size(size.width, edge),
                blendMode = BlendMode.DstIn,
            )
        }

/** In place of the menu of the three dots: its bottom edge above the seek bar, its side in line with the button. */
private class AboveSeekBarPositionProvider(private val liftPx: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = if (layoutDirection == LayoutDirection.Ltr) anchorBounds.right - popupContentSize.width else anchorBounds.left
        return IntOffset(
            x = x.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
            y = (anchorBounds.bottom - liftPx - popupContentSize.height).coerceAtLeast(0),
        )
    }
}

@Composable
private fun SleepTimerOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (selected) MaterialTheme.nuvio.colors.accent else Color.White,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
    )
}
