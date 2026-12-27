package com.nuvio.app.features.settings

import platform.Foundation.NSUserDefaults

internal actual object ProfileWatchRecordStorage {
    private fun payloadKey(profileId: Int) = "profile_watch_record_$profileId"

    actual fun loadPayload(profileId: Int): String? =
        NSUserDefaults.standardUserDefaults.stringForKey(payloadKey(profileId))

    actual fun savePayload(profileId: Int, payload: String) {
        NSUserDefaults.standardUserDefaults.setObject(payload, forKey = payloadKey(profileId))
    }

    actual fun removePayload(profileId: Int) {
        NSUserDefaults.standardUserDefaults.removeObjectForKey(payloadKey(profileId))
    }
}
