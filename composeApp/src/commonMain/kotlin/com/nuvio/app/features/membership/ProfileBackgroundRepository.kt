package com.nuvio.app.features.membership

import co.touchlab.kermit.Logger
import com.nuvio.app.core.network.SupabaseProvider
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.storage.storage
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.contentLength
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val ProfileBackgroundBucket = "membership-profile-backgrounds"
private const val MaxCustomBackgroundBytes = 24 * 1024 * 1024

internal fun customProfileBackgroundCacheKey(url: String): String {
    val trimmed = url.trim()
    var hashA = -0x340d631b7bdddcdbL
    var hashB = 0x27D4EB2F165667C5L
    for (char in trimmed) {
        val value = char.code.toLong()
        hashA = (hashA xor value) * 0x100000001B3L
        hashB = (hashB xor (value + 0x9E3779B9L)) * -0x3D4D51C2D82B14B1L
    }
    fun hex(value: Long): String {
        val digits = "0123456789abcdef"
        val builder = StringBuilder(16)
        for (shift in 60 downTo 0 step 4) {
            builder.append(digits[((value ushr shift) and 0xF).toInt()])
        }
        return builder.toString()
    }
    val cleanPath = trimmed.substringBefore('?').substringBefore('#')
    val lastSegment = cleanPath.substringAfterLast('/', "")
    val extension = lastSegment.substringAfterLast('.', "")
        .lowercase()
        .takeIf { it.length in 2..5 && it.all(Char::isLetterOrDigit) }
        ?: "img"
    return "${hex(hashA)}${hex(hashB)}.$extension"
}

internal fun looksLikeHtmlPayload(bytes: ByteArray): Boolean {
    var index = 0
    val limit = minOf(bytes.size, 64)
    while (index < limit) {
        val b = bytes[index].toInt() and 0xFF
        if (b == ' '.code || b == '\t'.code || b == '\r'.code || b == '\n'.code) {
            index++
        } else {
            break
        }
    }
    val remaining = bytes.size - index
    if (remaining < 5) return false
    val prefix = bytes.copyOfRange(index, minOf(bytes.size, index + 15))
        .decodeToString()
        .lowercase()
    return prefix.startsWith("<!doctype html") ||
        prefix.startsWith("<html") ||
        prefix.startsWith("<head")
}

data class ProfileBackgroundCatalogItem(
    val id: String,
    val displayName: String,
    val landscapeImageBytes: ByteArray? = null,
    val portraitImageBytes: ByteArray? = null,
    val assetVersion: Int,
)

object ProfileBackgroundRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val log = Logger.withTag("ProfileBackgroundRepository")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val customHttpClient by lazy { createCustomBackgroundHttpClient() }
    private val customDownloadMutex = Mutex()
    private val inFlightCustomDownloads = mutableMapOf<String, Deferred<String?>>()
    private val _catalog = MutableStateFlow<List<ProfileBackgroundCatalogItem>>(emptyList())
    val catalog: StateFlow<List<ProfileBackgroundCatalogItem>> = _catalog.asStateFlow()
    private val _customBackgroundFiles = MutableStateFlow<Map<String, String>>(emptyMap())
    val customBackgroundFiles: StateFlow<Map<String, String>> = _customBackgroundFiles.asStateFlow()
    private var loadJob: Job? = null
    private var assetLoadJob: Job? = null
    private var remoteCatalog = emptyList<SupabaseProfileBackgroundCatalogItem>()
    private var cacheHydrated = false
    private var remoteLoaded = false

    fun peekCachedCustomBackgroundUrl(url: String): String? {
        val normalized = url.trim().takeIf { it.isNotBlank() } ?: return null
        _customBackgroundFiles.value[normalized]?.let { return it }
        return MemberAssetStorage.loadCustomProfileBackground(
            customProfileBackgroundCacheKey(normalized),
        )
    }

    fun evictCustomBackgroundCache(url: String) {
        val normalized = url.trim().takeIf { it.isNotBlank() } ?: return
        _customBackgroundFiles.update { current ->
            if (normalized in current) current - normalized else current
        }
    }

    suspend fun ensureCustomBackgroundCached(url: String): String? {
        val normalized = url.trim().takeIf { it.isNotBlank() } ?: return null
        _customBackgroundFiles.value[normalized]?.let { return it }
        val fromDisk = withContext(Dispatchers.IO) {
            MemberAssetStorage.loadCustomProfileBackground(
                customProfileBackgroundCacheKey(normalized),
            )
        }
        if (fromDisk != null) {
            _customBackgroundFiles.update { current ->
                if (current[normalized] == fromDisk) current else current + (normalized to fromDisk)
            }
            return fromDisk
        }
        val deferred = customDownloadMutex.withLock {
            _customBackgroundFiles.value[normalized]?.let { return it }
            inFlightCustomDownloads[normalized] ?: scope.async(Dispatchers.IO) {
                try {
                    downloadAndCacheCustomBackground(normalized)
                } finally {
                    withContext(NonCancellable) {
                        customDownloadMutex.withLock {
                            inFlightCustomDownloads.remove(normalized)
                        }
                    }
                }
            }.also { inFlightCustomDownloads[normalized] = it }
        }
        return deferred.await()
    }

    fun ensureLoaded() {
        hydrateFromCacheIfNeeded()
        if (remoteLoaded || loadJob?.isActive == true) return
        loadJob = scope.launch {
            try {
                val items = SupabaseProvider.client.postgrest
                    .rpc("get_member_profile_background_catalog")
                    .decodeList<SupabaseProfileBackgroundCatalogItem>()
                remoteCatalog = items
                publishMetadata(items)
                saveCachedCatalog(items)
                remoteLoaded = true
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                log.w(error) { "Unable to load supporter profile backgrounds" }
            }
        }
    }

    suspend fun preloadCatalogBackground(id: String, portrait: Boolean): ProfileBackgroundCatalogItem? {
        ensureLoaded()
        val cachedItem = remoteCatalog.firstOrNull { it.id == id }
        if (cachedItem != null) {
            withContext(Dispatchers.IO) {
                loadCachedAndPublish(cachedItem, portrait)
            }
            _catalog.value.firstOrNull { it.id == id }?.let { item ->
                val hasBytes = if (portrait) {
                    item.portraitImageBytes != null || item.landscapeImageBytes != null
                } else {
                    item.landscapeImageBytes != null
                }
                if (hasBytes) return item
            }
        }
        return withContext(Dispatchers.IO) {
            val initialSelected = remoteCatalog.firstOrNull { it.id == id }
            if (initialSelected != null) {
                loadAndPublish(initialSelected, portrait)
            } else {
                loadJob?.join()
                remoteCatalog.firstOrNull { it.id == id }?.let { loadAndPublish(it, portrait) }
            }
            _catalog.value.firstOrNull { it.id == id }
        }
    }

    fun loadSelectedAndPreload(id: String, portrait: Boolean) {
        ensureLoaded()
        remoteCatalog.firstOrNull { it.id == id }?.let { item ->
            loadCachedAndPublish(item, portrait)
        }
        assetLoadJob?.cancel()
        assetLoadJob = scope.launch {
            val initialSelected = remoteCatalog.firstOrNull { it.id == id }
            initialSelected?.let { loadAndPublish(it, portrait) }
            loadJob?.join()
            val selected = remoteCatalog.firstOrNull { it.id == id } ?: return@launch
            if (selected.assetVersion != initialSelected?.assetVersion) {
                loadAndPublish(selected, portrait)
            }
            coroutineScope {
                remoteCatalog
                    .filterNot { it.id == id }
                    .map { item -> launch { loadAndPublish(item, portrait) } }
                    .joinAll()
            }
        }
    }

    fun preloadLandscapeImages() {
        ensureLoaded()
        assetLoadJob?.cancel()
        assetLoadJob = scope.launch {
            val initialVersions = remoteCatalog.associate { it.id to it.assetVersion }
            preload(remoteCatalog, portrait = false)
            loadJob?.join()
            preload(
                items = remoteCatalog.filter { initialVersions[it.id] != it.assetVersion },
                portrait = false,
            )
        }
    }

    fun invalidate() {
        cacheHydrated = false
        remoteLoaded = false
        loadJob?.cancel()
        loadJob = null
        assetLoadJob?.cancel()
        assetLoadJob = null
        remoteCatalog = emptyList()
        _catalog.value = emptyList()
    }

    private suspend fun downloadAndCacheCustomBackground(url: String): String? {
        return try {
            val bytes = customHttpClient.prepareGet(url).execute { response ->
                if (!response.status.isSuccess()) return@execute null
                val contentType = response.contentType()
                if (contentType != null && !isAcceptableBackgroundContentType(contentType)) {
                    return@execute null
                }
                readBoundedBytes(
                    channel = response.bodyAsChannel(),
                    contentLength = response.contentLength(),
                    maxBytes = MaxCustomBackgroundBytes,
                )
            } ?: return null
            if (bytes.isEmpty() || looksLikeHtmlPayload(bytes)) return null
            val localUrl = MemberAssetStorage.saveCustomProfileBackground(
                cacheKey = customProfileBackgroundCacheKey(url),
                bytes = bytes,
            ) ?: return null
            _customBackgroundFiles.update { current ->
                if (current[url] == localUrl) current else current + (url to localUrl)
            }
            localUrl
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            log.w(error) { "Unable to cache custom profile background" }
            null
        }
    }

    private fun isAcceptableBackgroundContentType(contentType: ContentType): Boolean =
        contentType.contentType.equals("image", ignoreCase = true) ||
            contentType.match(ContentType.Application.OctetStream)

    private suspend fun readBoundedBytes(
        channel: ByteReadChannel,
        contentLength: Long?,
        maxBytes: Int,
    ): ByteArray? {
        if (contentLength != null && contentLength > maxBytes) return null
        val chunks = mutableListOf<ByteArray>()
        var total = 0
        while (true) {
            val buffer = ByteArray(minOf(16_384, maxBytes - total + 1))
            val count = channel.readAvailable(buffer, 0, buffer.size)
            if (count == -1) break
            if (count == 0) continue
            total += count
            if (total > maxBytes) return null
            chunks += buffer.copyOf(count)
        }
        val bytes = ByteArray(total)
        var offset = 0
        chunks.forEach { chunk ->
            chunk.copyInto(bytes, offset)
            offset += chunk.size
        }
        return bytes
    }

    private fun hydrateFromCacheIfNeeded() {
        if (cacheHydrated) return
        cacheHydrated = true
        val payload = MemberAssetStorage.loadProfileBackgroundCatalogPayload().orEmpty().trim()
        if (payload.isEmpty()) return
        val stored = runCatching {
            json.decodeFromString<StoredProfileBackgroundCatalogPayload>(payload)
        }.getOrNull() ?: return
        remoteCatalog = stored.items
        publishMetadata(stored.items)
    }

    private fun publishMetadata(items: List<SupabaseProfileBackgroundCatalogItem>) {
        val current = _catalog.value.associateBy(ProfileBackgroundCatalogItem::id)
        _catalog.value = items.map { item ->
            val cached = current[item.id]?.takeIf { it.assetVersion == item.assetVersion }
            ProfileBackgroundCatalogItem(
                id = item.id,
                displayName = item.displayName,
                landscapeImageBytes = cached?.landscapeImageBytes,
                portraitImageBytes = cached?.portraitImageBytes,
                assetVersion = item.assetVersion,
            )
        }
    }

    private fun saveCachedCatalog(items: List<SupabaseProfileBackgroundCatalogItem>) {
        MemberAssetStorage.saveProfileBackgroundCatalogPayload(
            json.encodeToString(StoredProfileBackgroundCatalogPayload(items)),
        )
    }

    private fun loadCachedAndPublish(item: SupabaseProfileBackgroundCatalogItem, portrait: Boolean) {
        val bytes = if (portrait) {
            item.portraitStoragePath?.let {
                MemberAssetStorage.loadProfileBackground("${item.id}-portrait-v${item.assetVersion}")
            } ?: MemberAssetStorage.loadProfileBackground("${item.id}-v${item.assetVersion}")
        } else {
            MemberAssetStorage.loadProfileBackground("${item.id}-v${item.assetVersion}")
        } ?: return
        publishImage(item, portrait, bytes)
    }

    private suspend fun preload(items: List<SupabaseProfileBackgroundCatalogItem>, portrait: Boolean) {
        coroutineScope {
            items.map { item -> launch { loadAndPublish(item, portrait) } }.joinAll()
        }
    }

    private suspend fun loadAndPublish(item: SupabaseProfileBackgroundCatalogItem, portrait: Boolean) {
        try {
            val bytes = if (portrait) loadPortraitImage(item) else loadLandscapeImage(item)
            publishImage(item, portrait, bytes)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            log.w(error) { "Unable to load supporter profile background ${item.id}" }
        }
    }

    private fun publishImage(
        item: SupabaseProfileBackgroundCatalogItem,
        portrait: Boolean,
        bytes: ByteArray,
    ) {
        _catalog.update { catalog ->
            catalog.map { background ->
                val current = if (portrait) background.portraitImageBytes else background.landscapeImageBytes
                when {
                    background.id != item.id || background.assetVersion != item.assetVersion -> background
                    current?.contentEquals(bytes) == true -> background
                    portrait -> background.copy(portraitImageBytes = bytes)
                    else -> background.copy(landscapeImageBytes = bytes)
                }
            }
        }
    }

    private suspend fun loadPortraitImage(item: SupabaseProfileBackgroundCatalogItem): ByteArray {
        val portraitPath = item.portraitStoragePath ?: return loadLandscapeImage(item)
        return try {
            loadImage(
                cacheKey = "${item.id}-portrait-v${item.assetVersion}",
                storagePath = portraitPath,
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            log.w(error) { "Unable to load portrait background ${item.id}" }
            loadLandscapeImage(item)
        }
    }

    private suspend fun loadLandscapeImage(item: SupabaseProfileBackgroundCatalogItem): ByteArray =
        loadImage(
            cacheKey = "${item.id}-v${item.assetVersion}",
            storagePath = item.storagePath,
        )

    private suspend fun loadImage(cacheKey: String, storagePath: String): ByteArray =
        MemberAssetStorage.loadProfileBackground(cacheKey)
            ?: SupabaseProvider.client.storage[ProfileBackgroundBucket]
                .downloadAuthenticated(storagePath)
                .also { MemberAssetStorage.saveProfileBackground(cacheKey, it) }
}

@Serializable
private data class StoredProfileBackgroundCatalogPayload(
    val items: List<SupabaseProfileBackgroundCatalogItem> = emptyList(),
)

@Serializable
private data class SupabaseProfileBackgroundCatalogItem(
    val id: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("storage_path") val storagePath: String,
    @SerialName("portrait_storage_path") val portraitStoragePath: String? = null,
    @SerialName("asset_version") val assetVersion: Int,
)
