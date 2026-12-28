package com.nuvio.app.features.settings

import platform.Foundation.NSUserDefaults

internal actual object ProfilePinnedFavoritesStorage {
    private fun payloadKey(profileId: Int) = "pinned_favorites_$profileId"

    actual fun loadPayload(profileId: Int): String? =
        NSUserDefaults.standardUserDefaults.stringForKey(payloadKey(profileId))

    actual fun savePayload(profileId: Int, payload: String) {
        NSUserDefaults.standardUserDefaults.setObject(payload, forKey = payloadKey(profileId))
    }

    actual fun removePayload(profileId: Int) {
        NSUserDefaults.standardUserDefaults.removeObjectForKey(payloadKey(profileId))
    }
}
