package com.nuvio.app.features.player

/**
 * The film's own subtitles that are loaded together with it. Loading another one later makes the player on iOS load the
 * part it plays once more, and the picture stands still meanwhile.
 *
 * @property tracks the most important one first.
 * @property showsFirst whether the first one is shown. All others are hidden until they are chosen.
 */
data class StartSubtitles(val tracks: List<SubtitleTrack>, val showsFirst: Boolean)

private const val MaxStartSubtitles = 2

internal val PlayerScreenRuntime.preferredSubtitleLanguageTargets: List<String>
    get() {
        val preferredSubtitleLanguage = normalizeLanguageCode(playerSettingsUiState.preferredSubtitleLanguage)
        if (
            preferredSubtitleLanguage == SubtitleLanguageOption.NONE ||
            preferredSubtitleLanguage == SubtitleLanguageOption.FORCED
        ) {
            return emptyList()
        }
        return resolvePreferredSubtitleLanguageTargets(
            preferredSubtitleLanguage = playerSettingsUiState.preferredSubtitleLanguage,
            secondaryPreferredSubtitleLanguage = playerSettingsUiState.secondaryPreferredSubtitleLanguage,
            deviceLanguages = DeviceLanguagePreferences.preferredLanguageCodes(),
        )
    }

/**
 * What [refreshTracks] will choose for a file whose tracks are known but not loaded yet, and what the viewer is most
 * likely to choose next. Null leaves the choice to the player.
 */
internal fun PlayerScreenRuntime.startSubtitles(
    audioTracks: List<AudioTrack>,
    subtitleTracks: List<SubtitleTrack>,
): StartSubtitles? {
    // After a change of the engine or the quality, the one that was shown before counts instead of the stored one.
    val carriedOver = pendingEngineSwitchTrackPreference?.takeIf { it.sourceIdentity == activePlaybackIdentity }?.preference
    val preference = carriedOver ?: PlayerTrackPreferenceStorage.load(parentMetaId)
    val shown = subtitleShownAtStart(audioTracks, subtitleTracks, preference) { saved ->
        if (carriedOver != null) {
            findCarriedOverSubtitleTrack(subtitleTracks, saved)
        } else {
            val index = findPersistedSubtitleTrackIndex(subtitleTracks, saved)
            subtitleTracks.firstOrNull { it.index == index }
        }
    }
    val languages = listOfNotNull(preference?.subtitleLanguage?.takeIf { it.isNotBlank() }) + preferredSubtitleLanguageTargets
    val loaded = listOfNotNull(shown).toMutableList()
    while (loaded.size < MaxStartSubtitles) {
        loaded += likelyNextSubtitle(subtitleTracks - loaded.toSet(), languages) ?: break
    }
    return StartSubtitles(loaded, showsFirst = shown != null).takeIf { loaded.isNotEmpty() }
}

/** Null when subtitles start switched off, with one of an add-on, or when the choice still depends on the add-ons. */
private fun PlayerScreenRuntime.subtitleShownAtStart(
    audioTracks: List<AudioTrack>,
    subtitleTracks: List<SubtitleTrack>,
    preference: PersistedPlayerTrackPreference?,
    findSaved: (PersistedPlayerTrackPreference) -> SubtitleTrack?,
): SubtitleTrack? {
    // The server draws its own into the picture.
    if (serverSubtitleTracks.any { it.isSelected }) return null
    when (preference?.subtitleType) {
        PersistedSubtitleSelectionType.DISABLED, PersistedSubtitleSelectionType.ADDON -> return null
        PersistedSubtitleSelectionType.INTERNAL -> findSaved(preference)?.let { return it }
    }
    val audioTargets = preferredAudioLanguageTargets
    val audioIndex = preferredServerAudioIndex(audioTracks, preference, audioTargets)
    val audioTrack = audioTracks.firstOrNull { it.index == audioIndex } ?: audioTracks.singleOrNull()
    val plan = resolveSubtitleAutoSelectionPlan(
        selectedAudioTrack = audioTrack,
        preferredAudioTargets = audioTargets,
        preferredSubtitleTargets = preferredSubtitleLanguageTargets,
        useForcedSubtitles = subtitleStyle.useForcedSubtitles,
    ) ?: return null
    // For a language further down the list, an add-on may still have a better one.
    return subtitleTracks.getOrNull(
        findPreferredSubtitleTrackIndex(subtitleTracks, plan.targets.take(1), plan.mode, audioTrack),
    )
}

private fun likelyNextSubtitle(tracks: List<SubtitleTrack>, languages: List<String>): SubtitleTrack? =
    tracks.getOrNull(findBestInternalSubtitleTrackIndex(tracks, languages))
        ?: tracks.firstOrNull { !it.isForced }
        ?: tracks.firstOrNull()
