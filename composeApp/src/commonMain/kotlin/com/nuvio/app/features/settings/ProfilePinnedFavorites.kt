package com.nuvio.app.features.settings

import com.nuvio.app.features.profiles.MAX_PROFILES
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal const val PROFILE_PINNED_FAVORITES_LIMIT = 3

@Serializable
internal data class ProfilePinnedFavorite(
    val id: String,
    val type: String,
    val name: String,
    val poster: String? = null,
    val releaseInfo: String? = null,
)

/** The library and the history call a series "tv", "show" or "series", which must not make it two titles. */
internal fun profilePinnedFavoriteKey(type: String, id: String): String =
    "${type.profileCompletedContentKind() ?: type.trim().lowercase()}:${id.trim()}"

internal fun ProfilePinnedFavorite.selectionKey(): String =
    profilePinnedFavoriteKey(type = type, id = id)

/** The pin for [title], also when it was pinned with another id: the same name and year is the same movie. */
internal fun List<ProfilePinnedFavorite>.pinnedAs(title: ProfilePinnedFavorite): ProfilePinnedFavorite? {
    val movie = title.movieNameAlias()
    return firstOrNull { pin -> pin.selectionKey() == title.selectionKey() }
        ?: firstOrNull { pin -> movie != null && pin.movieNameAlias() == movie }
}

private fun ProfilePinnedFavorite.movieNameAlias(): String? =
    if (type.profileCompletedContentKind() == "movie") profileTasteMovieNameAlias(name, releaseInfo) else null

private val pinnedFavoritesJson = Json { ignoreUnknownKeys = true }

internal fun decodeProfilePinnedFavorites(payload: String?): List<ProfilePinnedFavorite> {
    if (payload.isNullOrBlank()) return emptyList()
    return runCatching {
        pinnedFavoritesJson
            .decodeFromString<List<ProfilePinnedFavorite>>(payload)
            .sanitizePinnedFavorites()
    }.getOrDefault(emptyList())
}

internal fun encodeProfilePinnedFavorites(items: List<ProfilePinnedFavorite>): String =
    pinnedFavoritesJson.encodeToString(items.sanitizePinnedFavorites())

internal fun List<ProfilePinnedFavorite>.sanitizePinnedFavorites(): List<ProfilePinnedFavorite> =
    filter { it.id.isNotBlank() && it.type.isNotBlank() && it.name.isNotBlank() }
        .distinctBy(ProfilePinnedFavorite::selectionKey)
        .take(PROFILE_PINNED_FAVORITES_LIMIT)

internal fun toggleProfilePinnedFavorite(
    current: List<ProfilePinnedFavorite>,
    candidate: ProfilePinnedFavorite,
    limit: Int = PROFILE_PINNED_FAVORITES_LIMIT,
): List<ProfilePinnedFavorite>? {
    val key = candidate.selectionKey()
    if (current.any { it.selectionKey() == key }) {
        return current.filterNot { it.selectionKey() == key }
    }
    if (current.size >= limit) return null
    return (current + candidate).distinctBy(ProfilePinnedFavorite::selectionKey).take(limit)
}

/** The titles to choose from, each once. A pinned one keeps the id it was pinned with. */
internal fun profileFavoriteCandidates(
    pinned: List<ProfilePinnedFavorite>,
    titles: List<ProfilePinnedFavorite>,
    canonicalTitleKeys: Map<String, String>,
): List<ProfilePinnedFavorite> =
    (pinned + titles.sortedByDescending { title -> title.poster != null })
        .distinctBy { title -> title.selectionKey().let { key -> canonicalTitleKeys[key] ?: key } }

internal object ProfilePinnedFavoritesRepository {
    private val _favoritesByProfile = MutableStateFlow<Map<Int, List<ProfilePinnedFavorite>>>(emptyMap())
    val favoritesByProfile: StateFlow<Map<Int, List<ProfilePinnedFavorite>>> = _favoritesByProfile.asStateFlow()

    fun ensureLoaded(profileId: Int) {
        if (_favoritesByProfile.value.containsKey(profileId)) return
        val loaded = decodeProfilePinnedFavorites(ProfilePinnedFavoritesStorage.loadPayload(profileId))
        _favoritesByProfile.update { current ->
            if (current.containsKey(profileId)) current else current + (profileId to loaded)
        }
    }

    fun favoritesFor(profileId: Int): List<ProfilePinnedFavorite> =
        _favoritesByProfile.value[profileId].orEmpty()

    fun saveFavorites(profileId: Int, items: List<ProfilePinnedFavorite>) {
        val sanitized = items.sanitizePinnedFavorites()
        _favoritesByProfile.update { it + (profileId to sanitized) }
        ProfilePinnedFavoritesStorage.savePayload(profileId, encodeProfilePinnedFavorites(sanitized))
    }

    fun removeProfile(profileId: Int) {
        _favoritesByProfile.update { it - profileId }
        ProfilePinnedFavoritesStorage.removePayload(profileId)
    }

    fun clearLocalState() {
        _favoritesByProfile.value = emptyMap()
        (1..MAX_PROFILES).forEach(ProfilePinnedFavoritesStorage::removePayload)
    }
}
