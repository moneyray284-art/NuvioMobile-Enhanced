package com.nuvio.app.features.settings

import android.content.Context
import android.content.SharedPreferences

internal actual object ProfilePinnedFavoritesStorage {
    private const val preferencesName = "nuvio_profile_pinned_favorites"
    private fun payloadKey(profileId: Int) = "pinned_favorites_$profileId"

    @Volatile
    private var preferences: SharedPreferences? = null

    fun initialize(context: Context) {
        preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
    }

    actual fun loadPayload(profileId: Int): String? =
        preferences?.getString(payloadKey(profileId), null)

    actual fun savePayload(profileId: Int, payload: String) {
        preferences
            ?.edit()
            ?.putString(payloadKey(profileId), payload)
            ?.apply()
    }

    actual fun removePayload(profileId: Int) {
        preferences
            ?.edit()
            ?.remove(payloadKey(profileId))
            ?.apply()
    }
}
