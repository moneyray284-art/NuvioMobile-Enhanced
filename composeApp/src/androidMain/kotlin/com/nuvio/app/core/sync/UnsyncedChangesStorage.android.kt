package com.nuvio.app.core.sync

import android.content.Context
import android.content.SharedPreferences

internal actual object UnsyncedChangesStorage {
    private const val preferencesName = "nuvio_unsynced_changes"
    private const val payloadKey = "unsynced_changes_payload"

    private var preferences: SharedPreferences? = null

    fun initialize(context: Context) {
        preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
    }

    actual fun loadPayload(): String? = preferences?.getString(payloadKey, null)

    actual fun savePayload(payload: String) {
        preferences?.edit()?.putString(payloadKey, payload)?.apply()
    }
}
