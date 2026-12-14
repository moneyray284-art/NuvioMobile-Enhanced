package com.nuvio.app.features.membership

import android.content.Context
import android.content.SharedPreferences
import com.nuvio.app.core.network.NetworkErrorInterceptor
import com.nuvio.app.core.network.SharedOkHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import java.io.File

private const val MaxCustomBackgroundFiles = 12

internal actual fun createCustomBackgroundHttpClient(): HttpClient = HttpClient(OkHttp) {
    followRedirects = true
    expectSuccess = false
    install(HttpTimeout) {
        requestTimeoutMillis = 30_000
        connectTimeoutMillis = 15_000
        socketTimeoutMillis = 30_000
    }
    engine {
        preconfigured = SharedOkHttpClient.base
        config {
            followRedirects(true)
            followSslRedirects(true)
        }
        addInterceptor(NetworkErrorInterceptor())
    }
}

internal actual object MemberAssetStorage {
    private const val preferencesName = "nuvio_member_access"
    private const val accessPayloadKey = "access_payload"
    private const val backgroundCatalogPayloadKey = "background_catalog_payload"
    private var preferences: SharedPreferences? = null
    private var legacyBrandingFile: File? = null
    private var backgroundDirectory: File? = null
    private var customBackgroundDirectory: File? = null
    private var avatarDirectory: File? = null

    fun initialize(context: Context) {
        preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
        legacyBrandingFile = context.filesDir.resolve("membership/branding.png")
        backgroundDirectory = context.cacheDir.resolve("member_profile_backgrounds")
        customBackgroundDirectory = context.cacheDir.resolve("custom_profile_backgrounds")
        avatarDirectory = context.cacheDir.resolve("member_profile_avatars")
    }

    actual fun loadAccessPayload(): String? = preferences?.getString(accessPayloadKey, null)

    actual fun saveAccessPayload(payload: String) {
        preferences?.edit()?.putString(accessPayloadKey, payload)?.apply()
        legacyBrandingFile?.delete()
    }

    actual fun loadProfileBackgroundCatalogPayload(): String? =
        preferences?.getString(backgroundCatalogPayloadKey, null)

    actual fun saveProfileBackgroundCatalogPayload(payload: String) {
        preferences?.edit()?.putString(backgroundCatalogPayloadKey, payload)?.apply()
    }

    actual fun loadProfileBackground(cacheKey: String): ByteArray? =
        backgroundFile(cacheKey)?.takeIf { it.isFile && it.length() > 0L }?.readBytes()

    actual fun saveProfileBackground(cacheKey: String, bytes: ByteArray) {
        val file = backgroundFile(cacheKey) ?: return
        saveFile(file, bytes)
    }

    actual fun loadCustomProfileBackground(cacheKey: String): String? {
        val file = customBackgroundFile(cacheKey)?.takeIf { it.isFile && it.length() > 0L } ?: return null
        file.setLastModified(System.currentTimeMillis())
        return file.toURI().toString()
    }

    actual fun saveCustomProfileBackground(cacheKey: String, bytes: ByteArray): String? {
        if (bytes.isEmpty()) return null
        val file = customBackgroundFile(cacheKey) ?: return null
        saveFile(file, bytes)
        trimCustomBackgrounds()
        return file.takeIf { it.isFile && it.length() > 0L }?.toURI()?.toString()
    }

    actual fun loadProfileAvatar(cacheKey: String): String? =
        avatarFile(cacheKey)?.takeIf { it.isFile && it.length() > 0L }?.toURI()?.toString()

    actual fun saveProfileAvatar(cacheKey: String, bytes: ByteArray): String? {
        val file = avatarFile(cacheKey) ?: return null
        saveFile(file, bytes)
        return file.takeIf { it.isFile && it.length() > 0L }?.toURI()?.toString()
    }

    actual fun clearAccess() {
        preferences?.edit()?.remove(accessPayloadKey)?.apply()
        legacyBrandingFile?.delete()
    }

    private fun backgroundFile(cacheKey: String): File? {
        return backgroundDirectory?.resolve("${safeKey(cacheKey)}.png")
    }

    private fun customBackgroundFile(cacheKey: String): File? =
        customBackgroundDirectory?.resolve(safeKey(cacheKey))

    private fun avatarFile(cacheKey: String): File? = avatarDirectory?.resolve(safeKey(cacheKey))

    private fun trimCustomBackgrounds() {
        val directory = customBackgroundDirectory ?: return
        val files = directory.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".tmp") }
            ?: return
        if (files.size <= MaxCustomBackgroundFiles) return
        files
            .sortedBy { it.lastModified() }
            .take(files.size - MaxCustomBackgroundFiles)
            .forEach { it.delete() }
    }

    private fun saveFile(file: File, bytes: ByteArray) {
        val directory = file.parentFile ?: return
        directory.mkdirs()
        val temporary = directory.resolve(".${file.name}.tmp")
        temporary.writeBytes(bytes)
        if (!temporary.renameTo(file)) {
            temporary.copyTo(file, overwrite = true)
            temporary.delete()
        }
    }

    private fun safeKey(value: String): String = value.replace(Regex("[^A-Za-z0-9._-]"), "_")
}
