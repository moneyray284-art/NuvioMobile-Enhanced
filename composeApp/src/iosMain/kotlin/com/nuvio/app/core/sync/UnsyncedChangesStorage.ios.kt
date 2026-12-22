package com.nuvio.app.core.sync

import platform.Foundation.NSUserDefaults

internal actual object UnsyncedChangesStorage {
    private const val payloadKey = "unsynced_changes_payload"

    actual fun loadPayload(): String? =
        NSUserDefaults.standardUserDefaults.stringForKey(payloadKey)

    actual fun savePayload(payload: String) {
        NSUserDefaults.standardUserDefaults.setObject(payload, forKey = payloadKey)
    }
}
