package com.nuvio.app.features.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.app.core.i18n.localizedSeasonEpisodeCode
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.player.skip.MovieCreditsPoster
import com.nuvio.app.features.player.skip.NextEpisodeInfo
import com.nuvio.app.features.player.skip.PlayerNextEpisodeRules
import com.nuvio.app.features.player.skip.SeriesCreditsActions
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_close
import nuvio.composeapp.generated.resources.details_more_like_this
import nuvio.composeapp.generated.resources.player_next_episode
import nuvio.composeapp.generated.resources.player_next_episode_finding_source
import nuvio.composeapp.generated.resources.player_next_episode_thumbnail
import nuvio.composeapp.generated.resources.player_still_watching_countdown
import nuvio.composeapp.generated.resources.player_still_watching_title
import org.jetbrains.compose.resources.stringResource

/** Whether the film was beside the credits panel the last time it was drawn. */
internal class CreditsBesideFilm {
    var shown = false
}

/**
 * Something else is open or in progress, so the credits do not move the film. Once it is beside them, its own time
 * line, speeds and three dots can be used without the film going back.
 */
internal fun PlayerScreenRuntime.creditsWait(besideFilm: Boolean): Boolean = if (besideFilm) {
    showPartyPanel || isPanelOpenBesidesPartyAndStrip || showParentalGuide || episodeStreamsPanelState.showStreams
} else {
    isScrubbingTimeline || isAnyOverlayVisible || isPanelOpen
}

internal fun PlayerScreenRuntime.playNextFromCredits() {
    if (partyBlocksControl()) return
    if (stillWatchingCountdown != null) onStillWatchingContinue() else playNextEpisode()
}

internal fun PlayerScreenRuntime.leaveSeriesCredits() {
    if (stillWatchingCountdown != null) exitFromStillWatching() else dismissNextEpisode()
}

internal fun PlayerScreenRuntime.leaveMovieCredits() {
    movieRecommendationDismissedStage = if (playbackSnapshot.isEnded) {
        PlayerNextEpisodeRules.MOVIE_RECOMMENDATION_STAGE_ENDED
    } else {
        2
    }
    showMovieRecommendationCard = false
}

/** The film gets the whole screen back. Unlike the button, this never closes the player. */
internal fun PlayerScreenRuntime.watchCreditsAtFullSize(isSeriesCredits: Boolean) {
    if (!isSeriesCredits) {
        leaveMovieCredits()
    } else if (stillWatchingCountdown != null) {
        cancelStillWatchingPrompt()
        consecutiveAutoPlayCount = 0
        shouldPlay = true
        playerController?.play()
        nextEpisodeCardDismissed = true
        showNextEpisodeCard = false
    } else {
        dismissNextEpisode()
    }
}

@Composable
internal fun PlayerScreenRuntime.RenderCreditsBesideFilm(seriesVisible: Boolean, movieVisible: Boolean) {
    SeriesCreditsSidePanel(
        visible = seriesVisible,
        nextEpisode = nextEpisodeInfo,
        isAutoPlaySearching = nextEpisodeAutoPlaySearching,
        autoPlaySourceName = nextEpisodeAutoPlaySourceName,
        autoPlayCountdownSec = nextEpisodeAutoPlayCountdown,
        stillWatchingCountdownSec = stillWatchingCountdown,
        hideUnwatched = metaScreenSettingsUiState.blurUnwatchedEpisodes,
        onPlayNext = { playNextFromCredits() },
        onWatchCredits = { leaveSeriesCredits() },
        onDismiss = { watchCreditsAtFullSize(isSeriesCredits = true) },
    )
    MovieCreditsSidePanel(
        visible = movieVisible,
        recommendations = movieRecommendationCandidates,
        onOpenRecommendation = { preview ->
            flushWatchProgress()
            args.onOpenMetaDetails?.invoke(preview)
        },
        onDismiss = { leaveMovieCredits() },
    )
}

/** The next episode beside the film while the credits play. */
@Composable
internal fun SeriesCreditsSidePanel(
    visible: Boolean,
    nextEpisode: NextEpisodeInfo?,
    isAutoPlaySearching: Boolean,
    autoPlaySourceName: String?,
    autoPlayCountdownSec: Int?,
    stillWatchingCountdownSec: Int?,
    hideUnwatched: Boolean,
    onPlayNext: () -> Unit,
    onWatchCredits: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (nextEpisode == null) return
    PlayerSidePanel(visible = visible, onDismiss = onDismiss) {
        val hidden = hideUnwatched && !nextEpisode.isWatched
        val sourceName = sanitizeAutoPlaySourceName(autoPlaySourceName)
        Box(Modifier.fillMaxSize()) {
            CreditsEdgePicture(
                thumbnail = nextEpisode.thumbnail,
                blurred = hidden,
                onClick = onPlayNext,
                modifier = Modifier.align(Alignment.TopEnd),
            )
            Column(
                Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CinemaCompactPanelHeader(
                    title = stringResource(
                        if (stillWatchingCountdownSec != null) Res.string.player_still_watching_title else Res.string.player_next_episode,
                    ),
                    subtitle = when {
                        stillWatchingCountdownSec != null ->
                            stringResource(Res.string.player_still_watching_countdown, stillWatchingCountdownSec)
                        autoPlayCountdownSec != null ->
                            listOfNotNull("${autoPlayCountdownSec}s", sourceName?.takeIf { it.isNotBlank() }).joinToString(" · ")
                        isAutoPlaySearching -> stringResource(Res.string.player_next_episode_finding_source)
                        else -> null
                    },
                    closeContentDescription = stringResource(Res.string.action_close),
                    onDismiss = onDismiss,
                    closeBackground = Color(0xFF141416).copy(alpha = 0.50f),
                )
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.Bottom),
                ) {
                    Text(
                        text = listOfNotNull(
                            localizedSeasonEpisodeCode(nextEpisode.season, nextEpisode.episode),
                            nextEpisode.title.takeIf { it.isNotBlank() },
                        ).joinToString(" · "),
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    nextEpisode.overview?.trim()?.takeIf { it.isNotEmpty() && !hidden }?.let { overview ->
                        Text(
                            text = overview.replace(Whitespace, " "),
                            color = Color.White.copy(alpha = 0.80f),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                SeriesCreditsActions(
                    episodeKey = nextEpisode.videoId,
                    visible = visible,
                    autoPlayCountdownSec = autoPlayCountdownSec,
                    stillWatchingCountdownSec = stillWatchingCountdownSec,
                    // Real glass on top of the panel would show the player behind it.
                    glassEnabled = false,
                    onPlayNext = onPlayNext,
                    onWatchCredits = onWatchCredits,
                    modifier = Modifier.fillMaxWidth(),
                    sameWidth = true,
                )
            }
        }
    }
}

/** The episode's picture in the panel's top corner, without a frame: it fades out toward the words. */
@Composable
private fun CreditsEdgePicture(thumbnail: String?, blurred: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    AsyncImage(
        model = thumbnail,
        contentDescription = stringResource(Res.string.player_next_episode_thumbnail),
        contentScale = ContentScale.Crop,
        modifier = modifier
            .fillMaxWidth(0.74f)
            .aspectRatio(16f / 10.5f)
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val side = Brush.horizontalGradient(
                    0f to Color.Transparent,
                    0.48f to Color.Black,
                    startX = if (isLtr) 0f else size.width,
                    endX = if (isLtr) size.width else 0f,
                )
                val bottom = Brush.verticalGradient(0.55f to Color.Black, 1f to Color.Transparent)
                // A long source name can reach over a bright picture.
                val shade = Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.55f), 0.24f to Color.Black.copy(alpha = 0.42f), 0.46f to Color.Transparent)
                onDrawWithContent {
                    drawContent()
                    drawRect(shade, blendMode = BlendMode.SrcAtop)
                    drawRect(side, blendMode = BlendMode.DstIn)
                    drawRect(bottom, blendMode = BlendMode.DstIn)
                }
            }
            .then(if (blurred) Modifier.blur(18.dp) else Modifier),
    )
}

private val Whitespace = Regex("\\s+")

/** What to watch after a film, beside its credits. */
@Composable
internal fun MovieCreditsSidePanel(
    visible: Boolean,
    recommendations: List<MetaPreview>,
    onOpenRecommendation: (MetaPreview) -> Unit,
    onDismiss: () -> Unit,
) {
    PlayerSidePanel(visible = visible && recommendations.isNotEmpty(), onDismiss = onDismiss) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CinemaCompactPanelHeader(
                title = stringResource(Res.string.details_more_like_this),
                closeContentDescription = stringResource(Res.string.action_close),
                onDismiss = onDismiss,
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 96.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                items(recommendations, key = { "${it.type}:${it.id}" }) { preview ->
                    MovieCreditsPoster(preview, onClick = { onOpenRecommendation(preview) })
                }
            }
        }
    }
}
