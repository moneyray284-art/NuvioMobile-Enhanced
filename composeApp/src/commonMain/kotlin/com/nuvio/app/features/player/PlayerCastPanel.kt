package com.nuvio.app.features.player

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.app.features.details.MetaPerson
import com.nuvio.app.features.tmdb.TmdbMetadataService
import com.nuvio.app.features.tmdb.TmdbService
import kotlinx.coroutines.withTimeoutOrNull
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_close
import nuvio.composeapp.generated.resources.player_cast_list_empty
import nuvio.composeapp.generated.resources.player_cast_list_episode
import nuvio.composeapp.generated.resources.player_cast_list_movie
import nuvio.composeapp.generated.resources.settings_meta_cast
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What is playing, to look up who is in it. */
internal data class PlayerCastRequest(
    val id: String,
    val type: String,
    val imdbId: String?,
    val season: Int? = null,
    val episode: Int? = null,
) {
    val isMovie: Boolean
        get() = TmdbService.normalizeMediaType(type) == "movie"
}

/** After this long the list that came with the title is shown instead. */
private const val CastLoadTimeoutMs = 8_000L

/** The main actors come first, so in a long list it is the smallest parts that are left out. */
internal const val CastListLimit = 15

private data class LoadedCast(val people: List<MetaPerson>, val title: StringResource)

/** Who plays in this film or episode. Only to read: nothing in it leads away from the film. */
@Composable
internal fun PlayerCastPanel(
    visible: Boolean,
    request: PlayerCastRequest,
    titleCast: List<MetaPerson>,
    onDismiss: () -> Unit,
    cinemaDenseSurface: Boolean = false,
    loadCast: suspend (PlayerCastRequest) -> List<MetaPerson> = {
        TmdbMetadataService.fetchPlayingCast(it.id, it.type, it.imdbId, it.season, it.episode)
    },
) {
    var found by remember(request) { mutableStateOf<List<MetaPerson>?>(null) }
    LaunchedEffect(visible, request) {
        // Nothing found can also mean no connection, so it is tried again. What was shown stays until then.
        if (visible && found.isNullOrEmpty()) {
            found = withTimeoutOrNull(CastLoadTimeoutMs) { loadCast(request) }.orEmpty()
        }
    }
    val cast = found?.let { people ->
        LoadedCast(
            people = people.ifEmpty { titleCast }.take(CastListLimit),
            title = when {
                // A film has one cast, but that of a show says nothing about this episode.
                request.isMovie -> Res.string.player_cast_list_movie
                people.isNotEmpty() -> Res.string.player_cast_list_episode
                else -> Res.string.settings_meta_cast
            },
        )
    }

    PlayerSidePanel(
        visible = visible,
        onDismiss = onDismiss,
        width = 420.dp,
        cinemaDenseSurface = cinemaDenseSurface,
        titleArtwork = true,
    ) {
        Column(Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, top = 14.dp)) {
            CinemaCompactPanelHeader(
                title = stringResource(cast?.title ?: Res.string.settings_meta_cast),
                closeContentDescription = stringResource(Res.string.action_close),
                onDismiss = onDismiss,
            )
            Spacer(Modifier.height(10.dp))
            when {
                cast == null -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    PlayerModalLoading()
                }
                cast.people.isEmpty() -> CastNote(stringResource(Res.string.player_cast_list_empty))
                else -> LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 14.dp),
                ) {
                    items(cast.people) { CastRow(it) }
                }
            }
        }
    }
}

@Composable
private fun CastRow(member: MetaPerson) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .padding(vertical = 6.dp)
            // Read out one person at a time, and not the whole panel at once.
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CastFace(member.photo, member.name)
        Column(Modifier.weight(1f)) {
            Text(
                text = member.name,
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            member.role?.takeIf { it.isNotBlank() }?.let { role ->
                Text(
                    text = role,
                    color = Color.White.copy(alpha = 0.76f),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The photo, or the first letters of the name when there is none or it does not load. */
@Composable
private fun CastFace(photo: String?, name: String) {
    var failed by remember(photo) { mutableStateOf(false) }
    Box(
        modifier = Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        if (photo.isNullOrBlank() || failed) {
            Text(
                text = name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() },
                color = Color.White.copy(alpha = 0.76f),
                style = MaterialTheme.typography.titleSmall,
            )
        } else {
            AsyncImage(
                model = photo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { failed = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun CastNote(text: String) {
    Text(
        text = text,
        color = Color.White.copy(alpha = 0.76f),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(vertical = 6.dp),
    )
}
