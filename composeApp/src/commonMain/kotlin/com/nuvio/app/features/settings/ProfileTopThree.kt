package com.nuvio.app.features.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.DialogAction
import com.nuvio.app.core.ui.NuvioModalBottomSheet
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.PosterZoomOverlayAction
import com.nuvio.app.core.ui.dismissNuvioBottomSheet
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.library.toLibraryItem
import com.nuvio.app.features.profiles.ProfileRepository
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** What to pin for this poster, or null when it is not a movie or a series. */
internal fun MetaPreview.toPinnedFavorite(): ProfilePinnedFavorite? {
    if (id.isBlank() || name.isBlank() || !toLibraryItem(savedAtEpochMs = 0L).isProfileInsightContent()) return null
    return ProfilePinnedFavorite(
        id = id,
        type = type,
        name = name,
        poster = (rawPosterUrl ?: poster)?.takeIf { it.isNotBlank() },
        releaseInfo = releaseInfo?.takeIf { it.isNotBlank() },
    )
}

/** What the Top 3 row of a title says and does. [rank] is null while it is not one of the three. */
private class ProfileTopThreeChoice(
    val rank: Int?,
    val label: String,
    val onSelected: () -> Unit,
)

@Composable
private fun rememberTopThreeChoice(
    preview: MetaPreview,
    onFull: (ProfilePinnedFavorite) -> Unit,
): ProfileTopThreeChoice? {
    val title = remember(preview) { preview.toPinnedFavorite() } ?: return null
    val profileId = ProfileRepository.activeProfileId
    val pins by remember(profileId) {
        ProfilePinnedFavoritesRepository.ensureLoaded(profileId)
        ProfilePinnedFavoritesRepository.favoritesByProfile
    }.collectAsState()
    val pinned = pins[profileId].orEmpty().pinnedAs(title)
    val message = stringResource(
        if (pinned != null) Res.string.profile_insights_top_three_removed else Res.string.profile_insights_top_three_added,
    )
    return ProfileTopThreeChoice(
        rank = pinned?.let { pin -> pins[profileId].orEmpty().indexOf(pin) + 1 },
        label = stringResource(
            if (pinned != null) Res.string.profile_insights_top_three_remove else Res.string.profile_insights_top_three_add,
        ),
        onSelected = {
            val current = ProfilePinnedFavoritesRepository.favoritesFor(profileId)
            val updated = toggleProfilePinnedFavorite(current, pinned ?: title)
            if (updated == null) {
                onFull(title)
            } else {
                ProfilePinnedFavoritesRepository.saveFavorites(profileId, updated)
                NuvioToastController.show(message)
            }
        },
    )
}

/** The Top 3 row in the menu of a poster. [onFull] gets the title when another one has to make room for it. */
@Composable
internal fun profileTopThreeAction(
    preview: MetaPreview,
    onFull: (ProfilePinnedFavorite) -> Unit,
): PosterZoomOverlayAction? {
    val choice = rememberTopThreeChoice(preview, onFull) ?: return null
    return PosterZoomOverlayAction(
        icon = if (choice.rank != null) Icons.Filled.EmojiEvents else Icons.Outlined.EmojiEvents,
        label = choice.label,
        onSelected = choice.onSelected,
    )
}

/** The same row for the box that saves a title to a list. The box stays open, so its medal tells that it worked. */
@Composable
internal fun ProfileTopThreeDialogAction(
    preview: MetaPreview,
    onFull: (ProfilePinnedFavorite) -> Unit,
) {
    val choice = rememberTopThreeChoice(preview, onFull) ?: return
    DialogAction(
        text = choice.label,
        onClick = choice.onSelected,
        leading = {
            AnimatedContent(
                targetState = choice.rank,
                transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.4f)) togetherWith fadeOut() },
                contentAlignment = Alignment.Center,
            ) { rank ->
                if (rank != null) {
                    ProfileRankMedal(rank = rank)
                } else {
                    Icon(
                        imageVector = Icons.Outlined.EmojiEvents,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        },
    )
}

/** Asks which of the three makes room for [title]. The new one takes over its place. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileTopThreeSwapSheet(
    title: ProfilePinnedFavorite,
    onDismiss: () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val profileId = remember { ProfileRepository.activeProfileId }
    val pins = remember { ProfilePinnedFavoritesRepository.favoritesFor(profileId) }
    val message = stringResource(Res.string.profile_insights_top_three_added)
    NuvioModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, showCloseButton = false) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ProfileSheetHeader(
                title = stringResource(Res.string.profile_insights_top_three_full_title),
                subtitle = stringResource(Res.string.profile_insights_top_three_full_subtitle),
                sheetState = sheetState,
                onDismiss = onDismiss,
            )
            ProfileFavoritePosterSlot(
                item = title,
                modifier = Modifier.padding(top = 18.dp).width(118.dp),
                onClick = null,
            )
            Text(
                text = title.name,
                style = MaterialTheme.typography.titleMedium,
                color = tokens.colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 10.dp, bottom = 22.dp),
            )
            Row(
                modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                pins.forEachIndexed { index, pin ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ProfileRankedPosterSlot(
                            item = pin,
                            rank = index + 1,
                            onClick = {
                                ProfilePinnedFavoritesRepository.saveFavorites(
                                    profileId = profileId,
                                    items = pins.map { other -> if (other == pin) title else other },
                                )
                                NuvioToastController.show(message)
                                scope.launch { dismissNuvioBottomSheet(sheetState, onDismiss) }
                            },
                        )
                        ProfilePinName(name = pin.name)
                    }
                }
            }
        }
    }
}

/** Just the pinned ones, to take one out. Adding is done from the poster of a title. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileTopThreeEditSheet(
    favorites: List<ProfilePinnedFavorite>,
    onRemove: (ProfilePinnedFavorite) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    LaunchedEffect(favorites.isEmpty()) {
        if (favorites.isEmpty()) dismissNuvioBottomSheet(sheetState, onDismiss)
    }
    NuvioModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, showCloseButton = false) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            ProfileSheetHeader(
                title = stringResource(Res.string.profile_insights_section_favorites),
                subtitle = stringResource(Res.string.profile_insights_top_three_edit_subtitle),
                sheetState = sheetState,
                onDismiss = onDismiss,
            )
            Row(
                modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                favorites.forEachIndexed { index, pin ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ProfileRankedPosterSlot(item = pin, rank = index + 1, onClick = null)
                        ProfilePinName(name = pin.name)
                        TextButton(onClick = { onRemove(pin) }) {
                            Text(
                                text = stringResource(Res.string.action_remove),
                                color = MaterialTheme.nuvio.colors.danger,
                                maxLines = 1,
                            )
                        }
                    }
                }
                // The free places, so that the rest keeps its size.
                repeat(PROFILE_PINNED_FAVORITES_LIMIT - favorites.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ProfilePinName(name: String) {
    Text(
        text = name,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.nuvio.colors.textMuted,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
internal fun ProfileRankedPosterSlot(
    item: ProfilePinnedFavorite,
    rank: Int,
    modifier: Modifier = Modifier,
    onClick: ((String?) -> Unit)?,
) {
    Box(modifier = modifier) {
        ProfileFavoritePosterSlot(item = item, modifier = Modifier.fillMaxWidth(), onClick = onClick)
        ProfileRankMedal(rank = rank, modifier = Modifier.align(Alignment.TopStart).padding(7.dp))
    }
}

/** Gold, silver and bronze. */
private val rankColors = listOf(
    listOf(Color(0xFFFFF0B3), Color(0xFFF5B921)),
    listOf(Color(0xFFFFFFFF), Color(0xFFAEB8C4)),
    listOf(Color(0xFFFFD9B8), Color(0xFFD08A4E)),
)

@Composable
internal fun ProfileRankMedal(rank: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(rankColors[(rank - 1).coerceIn(rankColors.indices)])),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = rank.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = Color(0xFF1C1408),
            fontWeight = FontWeight.Bold,
        )
    }
}
