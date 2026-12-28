package com.nuvio.app.features.settings

import android.content.Context
import android.content.SharedPreferences

internal actual object ProfileWatchRecordStorage {
    private const val preferencesName = "nuvio_profile_watch_record"
    private fun payloadKey(profileId: Int) = "watch_record_$profileId"
    private fun playedTimesKey(profileId: Int) = "played_times_$profileId"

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

    actual fun loadPlayedTimes(profileId: Int): String? =
        preferences?.getString(playedTimesKey(profileId), null)

    actual fun savePlayedTimes(profileId: Int, payload: String) {
        preferences
            ?.edit()
            ?.putString(playedTimesKey(profileId), payload)
            ?.apply()
    }

    actual fun removePlayedTimes(profileId: Int) {
        preferences
            ?.edit()
            ?.remove(playedTimesKey(profileId))
            ?.apply()
    }
}
