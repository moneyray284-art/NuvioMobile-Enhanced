package com.nuvio.app.features.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.LocalNuvioThemeTokens
import com.nuvio.app.core.ui.NuvioThemeTokens
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.player.seekpreview.SeekPreviewController
import kotlinx.coroutines.delay
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_close
import nuvio.composeapp.generated.resources.compose_player_chapter_number
import nuvio.composeapp.generated.resources.compose_player_panel_chapters
import org.jetbrains.compose.resources.stringResource

/** The colors before [SeeThroughPanelTheme], for a dialog opened from such a panel. */
internal val LocalSolidThemeTokens = staticCompositionLocalOf<NuvioThemeTokens?> { null }

private val SeeThroughCard = Color.White.copy(alpha = 0.12f)
private val SeeThroughSecondaryText = Color.White.copy(alpha = 0.86f)
private val SeeThroughMutedText = Color.White.copy(alpha = 0.74f)
private val SeeThroughRing = Color(0xFF2A2D37)

/** For content made of dark blocks and gray text: here the blocks only lighten the panel. */
@Composable
internal fun SeeThroughPanelTheme(enabled: Boolean = true, content: @Composable () -> Unit) {
    val solid = MaterialTheme.nuvio
    val scheme = MaterialTheme.colorScheme
    val tokens = if (enabled) {
        remember(solid) {
            solid.copy(
                colors = solid.colors.copy(
                    surfaceCard = SeeThroughCard,
                    surfaceElevated = SeeThroughRing,
                    textPrimary = Color.White,
                    textSecondary = SeeThroughSecondaryText,
                    textMuted = SeeThroughMutedText,
                    borderDefault = Color.White.copy(alpha = 0.26f),
                ),
            )
        }
    } else {
        solid
    }
    CompositionLocalProvider(
        LocalNuvioThemeTokens provides tokens,
        LocalSolidThemeTokens provides solid.takeIf { enabled },
    ) {
        MaterialTheme(
            colorScheme = if (enabled) {
                scheme.copy(
                    onSurface = Color.White,
                    onSurfaceVariant = SeeThroughMutedText,
                    surfaceVariant = SeeThroughCard,
                )
            } else {
                scheme
            },
            shapes = MaterialTheme.shapes,
            typography = MaterialTheme.typography,
            content = content,
        )
    }
}

/** One choice in a panel beside the film. */
@Composable
internal fun SideStageOptionRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    warning: Boolean = false,
    enabled: Boolean = true,
    trailing: String? = null,
    leading: (@Composable () -> Unit)? = null,
    minHeight: Dp = 48.dp,
) {
    CinemaFocalRowContainer(isFocused = selected, modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
                .heightIn(min = minHeight)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            leading?.invoke()
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!detail.isNullOrBlank()) {
                    Text(
                        text = detail,
                        color = if (warning) MaterialTheme.nuvio.colors.danger else Color.White.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailing != null) {
                Text(
                    text = trailing,
                    color = Color.White.copy(alpha = 0.76f),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** The chapters beside the film. The panel stays open, so the next one is a tap away. */
@Composable
internal fun SideStageChaptersContent(
    chapters: List<PlayerChapter>,
    currentIndex: Int,
    seekPreview: SeekPreviewController?,
    onChapterSelected: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val listState = rememberLazyListState((currentIndex - 1).coerceAtLeast(0))
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp)) {
        CinemaCompactPanelHeader(
            title = stringResource(Res.string.compose_player_panel_chapters, chapters.size),
            closeContentDescription = stringResource(Res.string.action_close),
            onDismiss = onDismiss,
        )
        Spacer(Modifier.height(10.dp))
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            contentPadding = PaddingValues(vertical = 4.dp),
        ) {
            itemsIndexed(chapters, key = { _, chapter -> chapter.startMs }) { index, chapter ->
                SideStageOptionRow(
                    title = chapter.title ?: stringResource(Res.string.compose_player_chapter_number, index + 1),
                    selected = index == currentIndex,
                    onClick = { onChapterSelected(index) },
                    trailing = formatPlaybackTime(chapter.startMs),
                    leading = {
                        SideStageChapterPicture(
                            number = index + 1,
                            startMs = chapter.startMs,
                            endMs = chapters.getOrNull(index + 1)?.startMs,
                            seekPreview = seekPreview,
                        )
                    },
                )
            }
        }
    }
}

/** A chapter tends to begin with a fade from black, so the picture is from a little after its start. */
private const val ChapterPictureAfterMs = 5_000L
private const val ChapterPictureWithinS = 10
private const val ChapterPictureExactMs = 5_000L
private const val ChapterPicturePollMs = 2_000L

internal fun chapterPictureMs(startMs: Long, endMs: Long?): Long =
    startMs + if (endMs == null) ChapterPictureAfterMs else ((endMs - startMs) / 2).coerceIn(0L, ChapterPictureAfterMs)

/** The picture the seek bar already made for this chapter, or its number until there is one. */
@Composable
private fun SideStageChapterPicture(number: Int, startMs: Long, endMs: Long?, seekPreview: SeekPreviewController?) {
    val picture by produceState<ImageBitmap?>(null, seekPreview, startMs, endMs) {
        value = null
        val controller = seekPreview?.takeIf { it.savesPictures } ?: return@produceState
        val wantedMs = chapterPictureMs(startMs, endMs)
        var shownSecond: Int? = null
        while (true) {
            val second = controller.nearestSavedSecond(wantedMs, ChapterPictureWithinS)
            if (second != null && second != shownSecond) {
                controller.savedPicture(second)?.let {
                    value = it
                    shownSecond = second
                }
            }
            val shownMs = shownSecond?.times(1000L)
            if (shownMs != null && kotlin.math.abs(shownMs - wantedMs) <= ChapterPictureExactMs) break
            delay(ChapterPicturePollMs)
        }
    }
    Box(
        modifier = Modifier
            .size(width = 64.dp, height = 36.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White.copy(alpha = 0.10f)),
        contentAlignment = Alignment.Center,
    ) {
        val shown = picture
        if (shown != null) {
            Image(
                bitmap = shown,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = number.toString(),
                color = Color.White.copy(alpha = 0.76f),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
