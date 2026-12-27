package com.nuvio.app.features.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.NuvioModalBottomSheet
import com.nuvio.app.core.ui.NuvioPrimaryButton
import com.nuvio.app.core.ui.accentBrush
import com.nuvio.app.core.ui.background.appGlassBackdrop
import com.nuvio.app.core.ui.dismissNuvioBottomSheet
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.themePalette
import com.nuvio.app.features.home.MetaPreview
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ProfilePinnedFavoritesCard(
    favorites: List<ProfilePinnedFavorite>,
    onFavoriteClick: ((MetaPreview) -> Unit)?,
    onEditClick: () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    Surface(
        modifier = Modifier.fillMaxWidth().appGlassBackdrop(tokens.shapes.card),
        color = tokens.colors.surface,
        shape = tokens.shapes.card,
        border = BorderStroke(1.dp, tokens.colors.borderSubtle),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                for (index in 0 until PROFILE_PINNED_FAVORITES_LIMIT) {
                    val item = favorites.getOrNull(index)
                    if (item != null) {
                        ProfileFavoritePosterSlot(
                            item = item,
                            modifier = Modifier.weight(1f),
                            onClick = if (onFavoriteClick != null) {
                                { posterUrl ->
                                    onFavoriteClick(
                                        MetaPreview(
                                            id = item.id,
                                            type = item.type,
                                            name = item.name,
                                            poster = posterUrl,
                                            releaseInfo = item.releaseInfo,
                                        ),
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    } else {
                        ProfileEmptyFavoriteSlot(
                            modifier = Modifier.weight(1f),
                            onClick = onEditClick,
                        )
                    }
                }
            }
            if (favorites.isEmpty()) {
                Text(
                    text = stringResource(Res.string.profile_insights_favorites_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun ProfileFavoritePosterSlot(
    item: ProfilePinnedFavorite,
    modifier: Modifier = Modifier,
    onClick: ((String?) -> Unit)?,
) {
    val tokens = MaterialTheme.nuvio
    val shape = RoundedCornerShape(14.dp)
    val initialUrl = remember(item.type, item.id, item.poster) {
        item.poster?.trim()?.takeIf { it.isNotBlank() }
            ?: profileCachedMeta(item.type, item.id).profileMetaArtworkUrl()
    }
    var resolvedUrl by remember(item.type, item.id, initialUrl) { mutableStateOf(initialUrl) }
    var failed by remember(item.type, item.id) { mutableStateOf(false) }

    LaunchedEffect(item.type, item.id, failed) {
        if (resolvedUrl != null && !failed) return@LaunchedEffect
        val fetched = profileFetchPosterMetadata(item.type, item.id).artwork
        if (fetched != null && fetched != resolvedUrl) {
            resolvedUrl = fetched
        }
    }

    Box(
        modifier = modifier
            .aspectRatio(2f / 3f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, tokens.colors.borderSubtle, shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(role = Role.Button) { onClick(resolvedUrl) }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (resolvedUrl == null || failed) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.colors.textMuted,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(8.dp),
            )
        }
        resolvedUrl?.let { model ->
            AsyncImage(
                model = model,
                contentDescription = item.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onSuccess = { failed = false },
                onError = { failed = true },
            )
        }
    }
}

@Composable
private fun ProfileEmptyFavoriteSlot(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    val shape = RoundedCornerShape(14.dp)
    val addDescription = stringResource(Res.string.profile_insights_favorites_edit)
    Box(
        modifier = modifier
            .aspectRatio(2f / 3f)
            .clip(shape)
            .background(tokens.colors.surfaceElevated.copy(alpha = 0.55f))
            .border(1.dp, tokens.colors.borderSubtle, shape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = addDescription,
            tint = tokens.colors.textMuted.copy(alpha = 0.72f),
            modifier = Modifier.size(22.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfilePinnedFavoritesPickerSheet(
    candidates: List<ProfilePinnedFavorite>,
    initialSelection: List<ProfilePinnedFavorite>,
    isTablet: Boolean,
    onSave: (List<ProfilePinnedFavorite>) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selected by remember(initialSelection) { mutableStateOf(initialSelection.sanitizePinnedFavorites()) }
    var query by remember { mutableStateOf("") }

    val filtered = remember(candidates, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) candidates else candidates.filter { it.name.contains(trimmed, ignoreCase = true) }
    }
    val selectedOrderByKey = remember(selected) {
        selected.mapIndexed { index, item -> item.selectionKey() to (index + 1) }.toMap()
    }

    NuvioModalBottomSheet(
        scrollContent = false,
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isTablet) 24.dp else 18.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ProfileSheetHeader(
                title = stringResource(Res.string.profile_insights_favorites_picker_title),
                subtitle = stringResource(
                    Res.string.profile_insights_favorites_selected_count,
                    selected.size,
                    PROFILE_PINNED_FAVORITES_LIMIT,
                ),
                sheetState = sheetState,
                onDismiss = onDismiss,
            ) {
                if (selected.isNotEmpty()) {
                    TextButton(onClick = { selected = emptyList() }) {
                        Text(
                            text = stringResource(Res.string.profile_insights_favorites_clear),
                            color = tokens.colors.textMuted,
                        )
                    }
                }
            }

            if (candidates.isNotEmpty()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    placeholder = {
                        Text(stringResource(Res.string.profile_insights_favorites_search_placeholder))
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                        )
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(Res.string.profile_insights_favorites_clear),
                                )
                            }
                        }
                    },
                )
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(Res.string.profile_insights_favorites_no_candidates),
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.colors.textMuted,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(if (isTablet) 116.dp else 96.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        items = filtered,
                        key = { item -> item.selectionKey() },
                    ) { candidate ->
                        val rank = selectedOrderByKey[candidate.selectionKey()]
                        val isAtLimit = rank == null && selected.size >= PROFILE_PINNED_FAVORITES_LIMIT
                        Column(
                            modifier = Modifier
                                .alpha(if (isAtLimit) 0.45f else 1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                ProfileFavoritePosterSlot(
                                    item = candidate,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (rank != null) {
                                                Modifier.border(
                                                    width = 2.dp,
                                                    brush = MaterialTheme.themePalette.accentBrush(),
                                                    shape = RoundedCornerShape(14.dp),
                                                )
                                            } else {
                                                Modifier
                                            },
                                        ),
                                    onClick = { _ ->
                                        toggleProfilePinnedFavorite(selected, candidate)?.let { updated ->
                                            selected = updated
                                        }
                                    },
                                )
                                if (rank != null) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.themePalette.accentBrush()),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = rank.toString(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.colors.onAccent,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                            Text(
                                text = candidate.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.colors.textPrimary,
                                fontWeight = if (rank != null) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            NuvioPrimaryButton(
                text = stringResource(Res.string.profile_insights_favorites_save),
                onClick = {
                    onSave(selected)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** The title of a sheet with a button to close it, for when the list in it is a long way from its top. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileSheetHeader(
    title: String,
    subtitle: String,
    sheetState: SheetState,
    onDismiss: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val tokens = MaterialTheme.nuvio
    val scope = rememberCoroutineScope()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = tokens.colors.textPrimary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        actions()
        IconButton(onClick = { scope.launch { dismissNuvioBottomSheet(sheetState, onDismiss) } }) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(Res.string.action_close),
                tint = tokens.colors.textMuted,
            )
        }
    }
}
