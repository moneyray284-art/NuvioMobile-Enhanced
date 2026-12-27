package com.nuvio.app.features.settings

internal expect object ProfilePinnedFavoritesStorage {
    fun loadPayload(profileId: Int): String?
    fun savePayload(profileId: Int, payload: String)
    fun removePayload(profileId: Int)
}
