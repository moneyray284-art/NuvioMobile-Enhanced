package com.nuvio.app.features.player

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.streams.CompiledStreamBadgeFilter
import com.nuvio.app.features.streams.StreamBadge
import com.nuvio.app.features.streams.StreamBadgeChipSize
import com.nuvio.app.features.streams.StreamBadgeImage
import com.nuvio.app.features.streams.StreamBadgeMatcher
import com.nuvio.app.features.streams.StreamBadgeSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PlayerScreenRuntime.rememberPlayerBadges(): List<StreamBadge> {
    val settings by remember {
        StreamBadgeSettingsRepository.ensureLoaded()
        StreamBadgeSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    if (!settings.showInPlayer) return emptyList()
    val controller = playerController
    LaunchedEffect(controller, activeSourceUrl, selectedAudioIndex, controlsVisible, playbackSnapshot.isLoading) {
        if (controller != null && controlsVisible && !playbackSnapshot.isLoading) {
            streamMediaInfo = controller.getMediaInfo()
        }
    }
    val track = audioTracks.firstOrNull { it.index == selectedAudioIndex }
    val languageName = track?.language?.let(::languageLabelResForCode)?.let { stringResource(it) }
    val text = playbackMatchText(streamMediaInfo, listOfNotNull(track?.language, languageName))
    // Keep candidates separate so regex lookaheads in one don't bleed into another.
    // Collapse whitespace so \n in stream names doesn't break single-line regex patterns.
    val metaCandidates = listOfNotNull(
        activeSourceFilename?.trim()?.takeIf { it.isNotBlank() },
        activeStreamTitle.trim().takeIf { it.isNotBlank() }
    )
    // Refine decoder text with details the decoder can't report (Atmos in MKV, DTS-HD MA vs HRA,
    // HDR10+) before group exclusion runs, so those badges aren't lost.
    val playbackCandidate = refinePlaybackText(text, metaCandidates).takeIf { it.isNotBlank() }
    val rules = remember(settings.rules, settings.playerBadgeSource) {
        settings.rules.forPlayer(settings.playerBadgeSource)
    }
    // A large badge pack takes long to compile and match, so neither runs on the main thread.
    val filters by produceState<List<CompiledStreamBadgeFilter>?>(initialValue = null, rules) {
        value = withContext(Dispatchers.Default) { StreamBadgeMatcher.compile(rules) }
    }
    // Another stream starts without the last one's badges; new decoder details keep them until matched.
    return key(metaCandidates) {
        produceState(initialValue = emptyList<StreamBadge>(), filters, playbackCandidate) {
            val compiled = filters ?: return@produceState
            value = withContext(Dispatchers.Default) {
                StreamBadgeMatcher.matchedPlayerBadges(playbackCandidate, metaCandidates, compiled)
                    .filter { it.imageURL.isNotBlank() }
            }
        }.value
    }
}

private enum class CinemaFusionBadgeCategory {
    RESOLUTION,
    DYNAMIC_RANGE,
    AUDIO_CODEC,
    SOURCE,
    VIDEO_CODEC,
}

private data class RankedCinemaFusionBadge(
    val category: CinemaFusionBadgeCategory,
    val priority: Int,
    val badge: StreamBadge,
)

internal data class CinemaResolvedBadges(
    val qualityPills: List<String>,
    val badges: List<StreamBadge>,
)

internal fun resolveCinemaBadges(
    mode: CinemaBadgeMode,
    limit: CinemaBadgeLimit,
    playerBadges: List<StreamBadge>,
    qualityPills: List<String>,
): CinemaResolvedBadges {
    val liveDolbyVision = qualityPills.any { it.equals("Dolby Vision", ignoreCase = true) }
    val maxCount = limit.maxCount
    val limitedTextPills = if (maxCount != null) qualityPills.take(maxCount) else qualityPills
    val resolvedFusionBadges = if (maxCount == null) {
        playerBadges
    } else {
        filterCinemaFusionBadges(playerBadges, liveDolbyVision, maxBadges = maxCount)
    }
    return when (mode) {
        CinemaBadgeMode.AUTO -> {
            if (resolvedFusionBadges.isNotEmpty()) {
                CinemaResolvedBadges(qualityPills = emptyList(), badges = resolvedFusionBadges)
            } else {
                CinemaResolvedBadges(qualityPills = limitedTextPills, badges = emptyList())
            }
        }
        CinemaBadgeMode.TEXT_PILLS -> CinemaResolvedBadges(
            qualityPills = limitedTextPills,
            badges = emptyList(),
        )
        CinemaBadgeMode.FUSION -> CinemaResolvedBadges(
            qualityPills = emptyList(),
            badges = resolvedFusionBadges,
        )
        CinemaBadgeMode.OFF -> CinemaResolvedBadges(
            qualityPills = emptyList(),
            badges = emptyList(),
        )
    }
}

/** Cinema-only badge selection; Modern continues to render the full configured Fusion match list. */
internal fun filterCinemaFusionBadges(
    badges: List<StreamBadge>,
    liveDolbyVision: Boolean,
    maxBadges: Int = 5,
): List<StreamBadge> {
    if (maxBadges <= 0) return emptyList()
    val selected = linkedMapOf<CinemaFusionBadgeCategory, RankedCinemaFusionBadge>()
    badges.forEach { badge ->
        val ranked = badge.rankForCinemaFusion()
        if (ranked != null) {
            val previous = selected[ranked.category]
            if (previous == null || ranked.priority > previous.priority) {
                selected[ranked.category] = ranked
            }
        }
    }

    if (liveDolbyVision) {
        val dolbyVisionBadge = badges.firstOrNull { it.name.isDolbyVisionBadgeName() }
        if (dolbyVisionBadge == null) {
            selected.remove(CinemaFusionBadgeCategory.DYNAMIC_RANGE)
        } else {
            selected[CinemaFusionBadgeCategory.DYNAMIC_RANGE] = RankedCinemaFusionBadge(
                category = CinemaFusionBadgeCategory.DYNAMIC_RANGE,
                priority = 5,
                badge = dolbyVisionBadge,
            )
        }
    }

    return CinemaFusionBadgeCategory.entries.mapNotNull { selected[it]?.badge }.take(maxBadges)
}

private fun StreamBadge.rankForCinemaFusion(): RankedCinemaFusionBadge? {
    val label = name.uppercase()
    fun matches(pattern: String) = Regex(pattern).containsMatchIn(label)

    val (category, priority) = when {
        matches("\\b(4K|2160P|UHD)\\b") -> CinemaFusionBadgeCategory.RESOLUTION to 5
        matches("\\b(1080P|FHD)\\b") -> CinemaFusionBadgeCategory.RESOLUTION to 4
        matches("\\b(720P|HD)\\b") -> CinemaFusionBadgeCategory.RESOLUTION to 3
        matches("\\b(SD|480[PI]|576[PI])\\b") -> CinemaFusionBadgeCategory.RESOLUTION to 1

        label.isDolbyVisionBadgeName() -> CinemaFusionBadgeCategory.DYNAMIC_RANGE to 5
        matches("\\bHDR10\\s*\\+|\\bHDR10PLUS\\b") -> CinemaFusionBadgeCategory.DYNAMIC_RANGE to 4
        matches("\\bHDR10\\b") -> CinemaFusionBadgeCategory.DYNAMIC_RANGE to 3
        matches("\\bHDR\\b") -> CinemaFusionBadgeCategory.DYNAMIC_RANGE to 2
        matches("\\bHLG\\b") -> CinemaFusionBadgeCategory.DYNAMIC_RANGE to 1

        matches("\\b(ATMOS|JOC)\\b") -> CinemaFusionBadgeCategory.AUDIO_CODEC to 7
        matches("\\bTRUEHD\\b|\\bDTS\\s*[:._-]?\\s*X\\b") -> CinemaFusionBadgeCategory.AUDIO_CODEC to 6
        matches("DTS[ ._-]*HD[ ._-]*MA|DTS[ ._-]*HD[ ._-]*MASTER[ ._-]*AUDIO") ->
            CinemaFusionBadgeCategory.AUDIO_CODEC to 5
        matches("\\bDD\\s*\\+|\\bDDP\\b|\\bE-?AC-?3\\b|DOLBY DIGITAL( PLUS|\\+)") ->
            CinemaFusionBadgeCategory.AUDIO_CODEC to 4
        matches("\\bDTS\\b") -> CinemaFusionBadgeCategory.AUDIO_CODEC to 3
        matches("\\bDD\\b|\\bAC-?3\\b|DOLBY DIGITAL") -> CinemaFusionBadgeCategory.AUDIO_CODEC to 2
        matches("\\bAAC\\b") -> CinemaFusionBadgeCategory.AUDIO_CODEC to 1

        matches("\\bREMUX\\b") -> CinemaFusionBadgeCategory.SOURCE to 5
        matches("\\bBLU[ ._-]*RAY\\b|\\bBLURAY\\b") -> CinemaFusionBadgeCategory.SOURCE to 4
        matches("\\bWEB[ ._-]*DL\\b") -> CinemaFusionBadgeCategory.SOURCE to 3
        matches("\\bWEB[ ._-]*RIP\\b") -> CinemaFusionBadgeCategory.SOURCE to 2
        matches("\\bHDTV\\b") -> CinemaFusionBadgeCategory.SOURCE to 1

        matches("\\bAV1\\b") -> CinemaFusionBadgeCategory.VIDEO_CODEC to 4
        matches("\\b(HEVC|H\\.?265|X265)\\b") -> CinemaFusionBadgeCategory.VIDEO_CODEC to 3
        matches("\\bVP9\\b") -> CinemaFusionBadgeCategory.VIDEO_CODEC to 2
        matches("\\b(AVC|H\\.?264|X264)\\b") -> CinemaFusionBadgeCategory.VIDEO_CODEC to 1
        else -> return null
    }
    return RankedCinemaFusionBadge(category, priority, this)
}

private fun String.isDolbyVisionBadgeName(): Boolean =
    Regex("DOLBY[ ._-]*VISION|\\bDOVI\\b|\\bDV\\b").containsMatchIn(uppercase())

private val PlayerBadgesGlassShape = RoundedCornerShape(10.dp)

@Composable
internal fun PlayerBadges(
    badges: List<StreamBadge>,
    modifier: Modifier = Modifier,
) {
    if (badges.isEmpty()) return
    val glassEnabled = LocalPlayerControlGlassEnabled.current
    val containerModifier = if (glassEnabled) {
        modifier.playerLiquidGlass(
            shape = PlayerBadgesGlassShape,
            refractionHeight = 6.dp,
            refractionAmount = 8.dp,
        )
    } else {
        modifier
    }
    Layout(
        content = { badges.forEach { StreamBadgeImage(badge = it, size = StreamBadgeChipSize.PLAYER) } },
        modifier = containerModifier,
    ) { measurables, constraints ->
        val horizontalPad = if (glassEnabled) 8.dp.roundToPx() else 0
        val verticalPad = if (glassEnabled) 4.dp.roundToPx() else 0
        val innerMaxWidth = (constraints.maxWidth - horizontalPad * 2).coerceAtLeast(0)
        val gap = 4.dp.roundToPx()
        val placeables = measurables.map { it.measure(Constraints(maxWidth = innerMaxWidth)) }
        var width = 0
        var visibleCount = 0
        for (placeable in placeables) {
            val next = if (visibleCount == 0) placeable.width else width + gap + placeable.width
            if (next > innerMaxWidth) break
            width = next
            visibleCount++
        }
        if (visibleCount == 0) {
            return@Layout layout(0, 0) {}
        }
        val visible = placeables.take(visibleCount)
        val height = visible.maxOfOrNull { it.height } ?: 0
        layout(width + horizontalPad * 2, height + verticalPad * 2) {
            var x = horizontalPad
            visible.forEach { placeable ->
                placeable.placeRelative(x, verticalPad + (height - placeable.height) / 2)
                x += placeable.width + gap
            }
        }
    }
}
