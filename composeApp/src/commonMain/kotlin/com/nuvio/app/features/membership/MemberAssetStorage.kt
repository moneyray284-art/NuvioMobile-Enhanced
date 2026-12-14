package com.nuvio.app.features.membership

import io.ktor.client.HttpClient

internal expect fun createCustomBackgroundHttpClient(): HttpClient

internal expect object MemberAssetStorage {
    fun loadAccessPayload(): String?
    fun saveAccessPayload(payload: String)
    fun loadProfileBackgroundCatalogPayload(): String?
    fun saveProfileBackgroundCatalogPayload(payload: String)
    fun loadProfileBackground(cacheKey: String): ByteArray?
    fun saveProfileBackground(cacheKey: String, bytes: ByteArray)
    fun loadCustomProfileBackground(cacheKey: String): String?
    fun saveCustomProfileBackground(cacheKey: String, bytes: ByteArray): String?
    fun loadProfileAvatar(cacheKey: String): String?
    fun saveProfileAvatar(cacheKey: String, bytes: ByteArray): String?
    fun clearAccess()
}
