package com.nuvio.app.features.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.glass.shadeBehindGlass
import com.nuvio.app.core.ui.nuvioTypeScale
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_player_tap_to_unlock
import org.jetbrains.compose.resources.stringResource

/** What the button has where there is no real glass. */
private val UnlockBacking = Color.White.copy(alpha = 0.20f)
private val LockedRowHeight = 50.dp

/** The locked Cinema player: a button and the time line, each on glass of its own at the bottom. */
@Composable
internal fun CinemaLockedOverlay(
    playbackSnapshot: PlayerPlaybackSnapshot,
    displayedPositionMs: Long,
    metrics: PlayerLayoutMetrics,
    horizontalSafePadding: Dp,
    showRemainingTime: Boolean,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glassEnabled = LocalPlayerControlGlassEnabled.current
    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(200.dp)
                // Real glass keeps itself readable, and over black there is nothing for it to bend.
                .shadeBehindGlass(topAlpha = 0f, bottomAlpha = if (isNativeGlassRimProvided()) 0.42f else 0.84f),
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(playerTimelineBottomInsets(metrics))
                .padding(horizontal = horizontalSafePadding + metrics.horizontalPadding)
                .padding(bottom = 8.dp)
                .fillMaxWidth()
                .height(LockedRowHeight),
            horizontalArrangement = Arrangement.spacedBy(CinemaGlassGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .height(LockedRowHeight)
                    .then(
                        if (glassEnabled) {
                            Modifier.playerLiquidGlass(
                                shape = CircleShape,
                                refractionHeight = 6.dp,
                                refractionAmount = 8.dp,
                                fallback = UnlockBacking,
                            )
                        } else {
                            Modifier
                                .clip(CircleShape)
                                .background(UnlockBacking)
                                .border(0.75.dp, PlayerGlassRim, CircleShape)
                        },
                    )
                    .clickable(role = Role.Button, onClick = onUnlock)
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                PlayerGlassText(
                    text = stringResource(Res.string.compose_player_tap_to_unlock),
                    style = MaterialTheme.nuvioTypeScale.bodyMd.copy(fontWeight = FontWeight.SemiBold),
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .playerLiquidGlass(shape = CircleShape, refractionHeight = 6.dp, refractionAmount = 8.dp)
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    PlayerTimeline(
                        snapshot = playbackSnapshot,
                        displayedPositionMs = displayedPositionMs,
                        onScrubChange = {},
                        onScrubFinished = {},
                        enabled = false,
                        cinemaStyle = true,
                    )
                }
                PlayerGlassText(
                    text = if (showRemainingTime) {
                        "-" + formatPlaybackTime((playbackSnapshot.durationMs - displayedPositionMs).coerceAtLeast(0L))
                    } else {
                        formatPlaybackTime(displayedPositionMs)
                    },
                    style = MaterialTheme.nuvioTypeScale.labelSm.copy(fontFeatureSettings = "tnum"),
                )
            }
        }
    }
}
