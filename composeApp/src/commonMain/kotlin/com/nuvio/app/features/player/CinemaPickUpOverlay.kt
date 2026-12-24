package com.nuvio.app.features.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContent
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.glass.shadeBehindGlass
import kotlinx.coroutines.delay
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.player_next_episode
import nuvio.composeapp.generated.resources.player_paused_carry_on
import nuvio.composeapp.generated.resources.player_paused_keep_place
import nuvio.composeapp.generated.resources.player_paused_next_question
import nuvio.composeapp.generated.resources.player_paused_restart
import nuvio.composeapp.generated.resources.player_paused_restart_detail
import nuvio.composeapp.generated.resources.player_paused_restart_question
import org.jetbrains.compose.resources.stringResource

/** A second tap of a quick double tap must not answer the question the first one opened. */
internal const val PausedQuestionGuardMs = 600L

private const val PausedRestartFreeMs = 30_000L

/** This close to the end there is nothing left to lose. */
internal const val PausedFinishedMs = 60_000L

private enum class PausedQuestion { RESTART, NEXT_EPISODE }

/** Starting over costs nothing in the first seconds or once the film is finished. */
internal fun pausedRestartNeedsQuestion(positionMs: Long, finished: Boolean): Boolean =
    !finished && positionMs > PausedRestartFreeMs

/** What Cinema shows when it is left paused. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CinemaPickUpOverlay(
    title: String,
    titleLogo: String?,
    showTitleLogo: Boolean,
    detailsLine: String,
    timeLeft: String,
    positionMs: Long,
    finished: Boolean,
    onCarryOn: () -> Unit,
    onRestart: (() -> Unit)?,
    onNextEpisode: (() -> Unit)?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var question by remember { mutableStateOf<PausedQuestion?>(null) }
    var canConfirm by remember { mutableStateOf(false) }
    LaunchedEffect(question) {
        canConfirm = false
        if (question != null) {
            delay(PausedQuestionGuardMs)
            canConfirm = true
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .shadeBehindGlass(topAlpha = 0.64f, bottomAlpha = 0.86f)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                if (question != null) question = null else onDismiss()
            },
    ) {
        val compactHeight = maxHeight < 420.dp
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .windowInsetsPadding(WindowInsets.safeContent.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .padding(start = 24.dp, end = 24.dp, bottom = if (compactHeight) 14.dp else 28.dp)
                .widthIn(max = 640.dp),
        ) {
            PlayerTitleArtwork(
                title = title,
                logoUrl = titleLogo,
                showLogo = showTitleLogo,
                textStyle = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                textColor = Color.White,
                maxLines = 2,
                maxLogoHeight = if (compactHeight) 64.dp else 84.dp,
                maxLogoWidth = 340.dp,
            )
            Text(
                text = listOf(detailsLine, timeLeft).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.82f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp, bottom = 16.dp),
            )
            val asked = question
            if (asked != null) {
                Text(
                    text = stringResource(
                        if (asked == PausedQuestion.RESTART) {
                            Res.string.player_paused_restart_question
                        } else {
                            Res.string.player_paused_next_question
                        },
                    ),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                )
                Text(
                    text = if (asked == PausedQuestion.RESTART) {
                        stringResource(Res.string.player_paused_restart_detail, formatPlaybackTime(positionMs))
                    } else {
                        timeLeft
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.82f),
                    modifier = Modifier.padding(top = 2.dp, bottom = 14.dp),
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (asked) {
                    null -> {
                        PausedButton(
                            stringResource(Res.string.player_paused_carry_on),
                            onCarryOn,
                            primary = true,
                            icon = Icons.Rounded.PlayArrow,
                        )
                        onRestart?.let { restart ->
                            PausedButton(stringResource(Res.string.player_paused_restart), {
                                if (pausedRestartNeedsQuestion(positionMs, finished)) {
                                    question = PausedQuestion.RESTART
                                } else {
                                    restart()
                                }
                            })
                        }
                        onNextEpisode?.let { next ->
                            PausedButton(
                                stringResource(Res.string.player_next_episode),
                                { if (finished) next() else question = PausedQuestion.NEXT_EPISODE },
                                icon = Icons.Rounded.SkipNext,
                            )
                        }
                    }
                    else -> {
                        PausedButton(stringResource(Res.string.player_paused_keep_place), { question = null }, primary = true)
                        val confirm = if (asked == PausedQuestion.RESTART) onRestart else onNextEpisode
                        PausedButton(
                            stringResource(
                                if (asked == PausedQuestion.RESTART) {
                                    Res.string.player_paused_restart
                                } else {
                                    Res.string.player_next_episode
                                },
                            ),
                            {
                                if (canConfirm) {
                                    question = null
                                    confirm?.invoke()
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PausedButton(
    label: String,
    onClick: () -> Unit,
    primary: Boolean = false,
    icon: ImageVector? = null,
) {
    // Only for where there is no real glass.
    val backing = Color.White.copy(alpha = if (primary) 0.30f else 0.08f)
    val surface = if (LocalPlayerControlGlassEnabled.current) {
        Modifier.playerLiquidGlass(shape = CircleShape, fallback = backing)
    } else {
        Modifier.clip(CircleShape).background(backing)
    }
    Row(
        modifier = Modifier
            .height(46.dp)
            .then(surface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp)) }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
            maxLines = 1,
        )
    }
}
