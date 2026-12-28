package com.nuvio.app.features.settings

internal expect object ProfileWatchRecordStorage {
    fun loadPayload(profileId: Int): String?
    fun savePayload(profileId: Int, payload: String)
    fun removePayload(profileId: Int)

    /** Apart from the record, which is written again for every minute that is played. */
    fun loadPlayedTimes(profileId: Int): String?

    fun savePlayedTimes(profileId: Int, payload: String)

    fun removePlayedTimes(profileId: Int)
}
