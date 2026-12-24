package com.nuvio.app.features.settings

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.accentBrush
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.themePalette
import kotlinx.coroutines.launch

internal class ProfileTasteSwipeCard(
    val genre: String,
    val percent: String,
    val summary: String,
    val reason: String?,
    val titles: List<ProfileInsightPosterItem>,
)

private val TasteCardHeight = 392.dp
private val TasteCardPeek = 36.dp
private val TasteCardWideWidth = 300.dp
private val TasteCardShape = RoundedCornerShape(22.dp)
private const val TASTE_POSTER_COLUMNS = 3
private const val TASTE_POSTER_ROWS = 2

/**
 * One big card per genre. The row runs to the edges of the surface it sits in, whose padding is
 * [edgePadding], so the next card shows that there is more to swipe to.
 */
@Composable
internal fun ProfileTasteSwipeRow(
    cards: List<ProfileTasteSwipeCard>,
    edgePadding: Dp,
    onCardClick: (ProfileTasteSwipeCard) -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    val pagerState = rememberPagerState { cards.size }
    val scope = rememberCoroutineScope()
    Column(modifier = Modifier.fillMaxWidth()) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val wide = maxWidth >= 560.dp
            HorizontalPager(
                state = pagerState,
                pageSize = if (wide) PageSize.Fixed(TasteCardWideWidth) else PageSize.Fill,
                contentPadding = PaddingValues(
                    start = edgePadding,
                    end = if (cards.size > 1 && !wide) edgePadding + TasteCardPeek else edgePadding,
                ),
                pageSpacing = 12.dp,
                key = { page -> cards.getOrNull(page)?.genre ?: page },
                modifier = Modifier.bleedInto(edgePadding).height(TasteCardHeight),
            ) { page ->
                cards.getOrNull(page)?.let { card ->
                    ProfileTasteGenreCard(card = card, onClick = { onCardClick(card) })
                }
            }
        }
        if (cards.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                cards.forEachIndexed { index, card ->
                    val current = pagerState.currentPage == index
                    val width by animateDpAsState(if (current) 22.dp else 8.dp)
                    Box(
                        modifier = Modifier
                            .size(width = 32.dp, height = 40.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Tab) {
                                scope.launch { pagerState.animateScrollToPage(index) }
                            }
                            .semantics {
                                contentDescription = card.genre
                                selected = current
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        val dot = Modifier.width(width).height(8.dp).clip(CircleShape)
                        Box(
                            modifier = if (current) {
                                dot.background(MaterialTheme.themePalette.accentBrush())
                            } else {
                                dot.background(tokens.colors.textMuted.copy(alpha = 0.42f))
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileTasteGenreCard(
    card: ProfileTasteSwipeCard,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(TasteCardShape)
            .background(TasteCardBase)
            .border(1.dp, Color.White.copy(alpha = 0.12f), TasteCardShape)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        ProfileTastePosterWall(titles = card.titles)
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.42f to TasteCardBase.copy(alpha = 0.94f),
                        1f to TasteCardBase,
                    ),
                )
                .padding(start = 18.dp, end = 18.dp, top = 96.dp, bottom = 18.dp),
        ) {
            Text(
                text = card.percent,
                style = MaterialTheme.typography.displayLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = card.genre,
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = card.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
            card.reason?.let { reason ->
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private val TasteCardBase = Color(0xFF080706)

/** The posters to draw, row by row. Few titles get bigger posters instead of the same ones over and over. */
internal fun <T> profileTastePosterRows(titles: List<T>): List<List<T>> = when {
    titles.isEmpty() -> emptyList()
    titles.size < TASTE_POSTER_COLUMNS -> listOf(titles)
    else -> List(TASTE_POSTER_ROWS) { row ->
        List(TASTE_POSTER_COLUMNS) { column ->
            // With three titles the second row starts one further, so no poster sits under itself.
            val shift = if (titles.size == TASTE_POSTER_COLUMNS) row else 0
            titles[(row * TASTE_POSTER_COLUMNS + column + shift) % titles.size]
        }
    }
}

@Composable
private fun ProfileTastePosterWall(titles: List<ProfileInsightPosterItem>) {
    val rows = remember(titles) { profileTastePosterRows(titles) }
    if (rows.isEmpty()) return
    if (titles.size == 1) {
        ProfileTastePoster(item = titles.first(), modifier = Modifier.fillMaxSize())
        return
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .requiredWidth(maxWidth + 56.dp)
                .wrapContentHeight(align = Alignment.Top, unbounded = true)
                .graphicsLayer {
                    rotationZ = -7f
                    translationY = -30.dp.toPx()
                },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { item ->
                        ProfileTastePoster(
                            item = item,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(10.dp)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileTastePoster(
    item: ProfileInsightPosterItem,
    modifier: Modifier = Modifier,
) {
    val known = remember(item) {
        item.imageUrl?.trim()?.takeIf { it.isNotBlank() }
            ?: profileCachedMeta(item.lookupType, item.lookupId).profileMetaArtworkUrl()
    }
    var url by remember(item) { mutableStateOf(known) }
    var failed by remember(item) { mutableStateOf(false) }
    LaunchedEffect(item, failed) {
        if (url != null && !failed) return@LaunchedEffect
        val fetched = profileFetchPosterMetadata(item.lookupType, item.lookupId).artwork
        if (fetched != null && fetched != url) url = fetched
    }
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.TopStart,
    ) {
        if (url == null || failed) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.nuvio.colors.textMuted,
                fontWeight = FontWeight.SemiBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 44.dp),
            )
        }
        url?.let { model ->
            AsyncImage(
                model = model,
                // The card already says the genre and the title behind it.
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onSuccess = { failed = false },
                onError = { failed = true },
            )
        }
    }
}

/** Lets a child draw into its parent's horizontal [padding]. */
private fun Modifier.bleedInto(padding: Dp): Modifier = layout { measurable, constraints ->
    val extra = padding.roundToPx()
    val placeable = measurable.measure(
        constraints.copy(
            minWidth = constraints.maxWidth + extra * 2,
            maxWidth = constraints.maxWidth + extra * 2,
        ),
    )
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}
