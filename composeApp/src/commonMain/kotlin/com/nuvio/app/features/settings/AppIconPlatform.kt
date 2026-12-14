package com.nuvio.app.features.settings

internal expect object AppIconPlatform {
    val requiresCloseConfirmation: Boolean
    val preferPlatformIconOnLoad: Boolean
    fun loadSelectedIconKey(): String?
    fun saveSelectedIconKey(key: String)
    fun currentIconName(): String?
    suspend fun activateIcon(name: String?): Boolean
}
