package com.nuvio.app.features.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.appTheme
import com.nuvio.app.core.ui.isKineticTheme
import com.nuvio.app.core.ui.themePalette

/** What the small film offers while a panel is open. */
internal enum class SideStageNotice { STILL_WATCHING, NEXT_EPISODE, SKIP }

/** Something about to happen by itself comes first, then skipping, then the offer of the next episode. */
internal fun sideStageNotice(
    stillWatching: Boolean,
    nextEpisodeCountingDown: Boolean,
    nextEpisodeOffered: Boolean,
    canSkip: Boolean,
): SideStageNotice? = when {
    stillWatching -> SideStageNotice.STILL_WATCHING
    nextEpisodeCountingDown -> SideStageNotice.NEXT_EPISODE
    canSkip -> SideStageNotice.SKIP
    nextEpisodeOffered -> SideStageNotice.NEXT_EPISODE
    else -> null
}

internal data class SideStageNoticeContent(
    val title: String,
    val detail: String? = null,
    val dismissLabel: String,
    /** Spelled out when it does more than put the notice away. */
    val showDismissLabel: Boolean = false,
    val onClick: () -> Unit,
    val onDismiss: () -> Unit,
)

@Composable
internal fun SideStageNoticePill(content: SideStageNoticeContent?, modifier: Modifier = Modifier) {
    // Kept while it fades out.
    var shown by remember { mutableStateOf(content) }
    if (content != null) shown = content
    AnimatedVisibility(
        visible = content != null,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(140)),
        modifier = modifier,
    ) {
        val notice = shown ?: return@AnimatedVisibility
        val iconTint = if (MaterialTheme.appTheme.isKineticTheme) MaterialTheme.themePalette.focusRing else Color.White
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color(0xFF13151D).copy(alpha = 0.72f))
                .border(0.75.dp, PlayerGlassRim, CircleShape),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .heightIn(min = 44.dp)
                    .clickable(role = Role.Button, onClick = notice.onClick)
                    .padding(start = 14.dp, end = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.SkipNext, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
                Column {
                    Text(
                        text = notice.title,
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    notice.detail?.let { detail ->
                        Text(
                            text = detail,
                            color = Color.White.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .height(44.dp)
                    .widthIn(min = 40.dp)
                    .clickable(role = Role.Button, onClick = notice.onDismiss)
                    .padding(end = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (notice.showDismissLabel) {
                    Text(
                        text = notice.dismissLabel,
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp),
                    )
                } else {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = notice.dismissLabel,
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
