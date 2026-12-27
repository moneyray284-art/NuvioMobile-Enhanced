package com.nuvio.app.core.sync

import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.network.ServerCapabilities
import com.nuvio.app.core.network.ServerConfiguration
import com.nuvio.app.core.network.ServerConfigurationRepository
import com.nuvio.app.core.network.SupabaseProvider
import com.nuvio.app.core.poster.CustomPosterUrlRepository
import com.nuvio.app.core.poster.CustomPosterUrlStorage
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.AddonStorage
import com.nuvio.app.features.collection.Collection
import com.nuvio.app.features.collection.CollectionRepository
import com.nuvio.app.features.collection.CollectionStorage
import com.nuvio.app.features.collection.CollectionSyncService
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.HomeCatalogSettingsStorage
import com.nuvio.app.features.home.HomeCatalogSettingsSyncService
import com.nuvio.app.features.home.SyncCatalogItem
import com.nuvio.app.features.home.SyncHomeCatalogPayload
import com.nuvio.app.features.player.PlayerSettingsStorage
import com.russhwolf.settings.SettingsInitializer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Plays an account server that can be offline, and keeps whatever the app uploads. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UnsyncedChangesSyncTest {
    private val server = MockWebServer()

    @Volatile
    private var offline = false

    @Volatile
    private var remoteSettings: String? = null

    @Volatile
    private var remoteCollections: String? = null

    @Volatile
    private var remoteHome: String? = null

    @Volatile
    private var remoteAddons = "[]"

    private val previousAuth = authState().value
    private val previousServer = serverConfiguration().value

    @Before
    fun setUp(): Unit = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        SettingsInitializer().create(context)
        AddonStorage.initialize(context)
        CustomPosterUrlStorage.initialize(context)
        PlayerSettingsStorage.initialize(context)
        CollectionStorage.initialize(context)
        HomeCatalogSettingsStorage.initialize(context)
        UnsyncedChangesStorage.initialize(context)
        clearLocalData()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = respond(request)
        }
        server.start()
        serverConfiguration().value = ServerConfiguration(
            backendUrl = server.url("/").toString(),
            publishableKey = "test-key",
            capabilities = ServerCapabilities(emailPasswordAuth = true, tvLogin = false),
            isCustom = true,
        )
        SupabaseProvider.reset()
        authState().value = AuthState.Authenticated(userId = "account", email = null, isAnonymous = false)
    }

    @After
    fun tearDown(): Unit = runBlocking {
        clearLocalData()
        authState().value = previousAuth
        SupabaseProvider.reset()
        serverConfiguration().value = previousServer
        server.shutdown()
    }

    @Test
    fun settingChangedOfflineIsUploadedByTheNextPullInsteadOfReverted(): Unit = runBlocking {
        CustomPosterUrlRepository.setPattern("https://old.example/{id}")
        ProfileSettingsSync.startObserving()
        ProfileSettingsSync.pushCurrentProfileToRemote()
        assertTrue(remoteSettings.orEmpty().contains("https://old.example/{id}"))

        offline = true
        CustomPosterUrlRepository.setPattern("https://new.example/{id}")
        awaitPending(SyncedData.ProfileSettings)
        ProfileSettingsSync.clearAccountState()
        offline = false

        assertFalse(ProfileSettingsSync.pull(1))

        assertEquals("https://new.example/{id}", CustomPosterUrlRepository.pattern.value)
        assertTrue(remoteSettings.orEmpty().contains("https://new.example/{id}"))
        assertFalse(UnsyncedChanges.hasPending(SyncedData.ProfileSettings, 1))
    }

    @Test
    fun turningASettingBackAfterSelectingAProfileIsUploadedToo(): Unit = runBlocking {
        CustomPosterUrlRepository.setPattern("https://first.example/{id}")
        ProfileSettingsSync.startObserving()
        delay(400)
        ProfileSettingsSync.pushCurrentProfileToRemote()
        ProfileSettingsSync.onProfileChanged()

        CustomPosterUrlRepository.setPattern("https://second.example/{id}")
        awaitRemoteSettings("https://second.example/{id}")
        CustomPosterUrlRepository.setPattern("https://first.example/{id}")
        awaitRemoteSettings("https://first.example/{id}")
    }

    @Test
    fun accountSettingsStillWinOnADeviceThatNeverSynced(): Unit = runBlocking {
        CustomPosterUrlRepository.setPattern("https://account.example/{id}")
        ProfileSettingsSync.pushCurrentProfileToRemote()
        clearLocalData()

        CustomPosterUrlRepository.setPattern("https://leftover.example/{id}")
        UnsyncedChanges.markChanged(SyncedData.ProfileSettings, 1)

        assertTrue(ProfileSettingsSync.pull(1))
        assertEquals("https://account.example/{id}", CustomPosterUrlRepository.pattern.value)
    }

    @Test
    fun addonTurnedOffOfflineStaysOffAndKeepsItsCustomName(): Unit = runBlocking {
        val url = "https://addon.example/manifest.json"
        remoteAddons = """[{"url":"$url","name":"My name","enabled":false,"sort_order":0},
            {"url":"https://other.example/manifest.json","name":"Other","enabled":false,"sort_order":1}]"""
        AddonRepository.pullFromServer(1)
        assertEquals(2, AddonRepository.uiState.value.addons.size)

        offline = true
        AddonRepository.removeAddon("https://other.example/manifest.json")
        AddonRepository.clearLocalState()
        offline = false
        AddonRepository.pullFromServer(1)

        assertEquals(listOf(url), AddonRepository.uiState.value.addons.map { it.manifestUrl })
        val uploaded = Json.parseToJsonElement(remoteAddons).jsonArray.map { it.jsonObject }
        assertEquals(listOf("My name"), uploaded.map { it.text("name") })
        assertNull(AddonStorage.loadPendingEdits(1))
    }

    @Test
    fun collectionAddedOfflineIsUploadedInsteadOfRemoved(): Unit = runBlocking {
        remoteCollections = "[]"
        CollectionSyncService.startObserving()
        CollectionSyncService.pullFromServer(1)
        delay(100)

        offline = true
        CollectionRepository.addCollection(Collection(id = "mine", title = "Mine"))
        awaitPending(SyncedData.Collections)
        CollectionRepository.clearLocalState()
        offline = false
        CollectionSyncService.pullFromServer(1)

        assertEquals(listOf("mine"), CollectionRepository.collections.value.map { it.id })
        assertTrue(remoteCollections.orEmpty().contains("\"mine\""))
    }

    @Test
    fun homeRowTurnedOffOfflineStaysOff(): Unit = runBlocking {
        HomeCatalogSettingsRepository.applyFromRemote(
            SyncHomeCatalogPayload(
                items = listOf(SyncCatalogItem(addonId = "addon", type = "movie", catalogId = "top", key = "addon:movie:top")),
            ),
        )
        HomeCatalogSettingsSyncService.pullFromServer(1)

        offline = true
        HomeCatalogSettingsRepository.setShowCatalogType(false)
        assertTrue(UnsyncedChanges.hasPending(SyncedData.HomeCatalogs, 1))
        delay(700)
        remoteHome = """{"show_catalog_type":true,"items":[{"addon_id":"addon","type":"movie","catalog_id":"top"}]}"""
        offline = false
        HomeCatalogSettingsSyncService.pullFromServer(1)

        assertFalse(HomeCatalogSettingsRepository.exportToSyncPayload().showCatalogType)
        assertTrue(remoteHome.orEmpty().contains("\"show_catalog_type\":false"))
        assertFalse(UnsyncedChanges.hasPending(SyncedData.HomeCatalogs, 1))
    }

    private suspend fun awaitPending(data: SyncedData) = withTimeout(5_000) {
        while (!UnsyncedChanges.hasPending(data, 1)) delay(20)
    }

    private suspend fun awaitRemoteSettings(text: String) = withTimeout(5_000) {
        while (!remoteSettings.orEmpty().contains(text)) delay(20)
    }

    private fun respond(request: RecordedRequest): MockResponse {
        if (offline) return MockResponse().setResponseCode(400).setBody("""{"message":"offline"}""")
        val body = request.body.readUtf8()
        fun uploaded(name: String): String = json(body).jsonObject.getValue(name).toString()
        val answer = when (request.requestUrl?.encodedPath?.substringAfterLast('/')) {
            "sync_push_profile_settings_blob" -> "{}".also { remoteSettings = uploaded("p_settings_json") }
            "sync_pull_profile_settings_blob" ->
                remoteSettings?.let { """[{"profile_id":1,"settings_json":$it}]""" } ?: "[]"
            "sync_push_collections" -> "{}".also { remoteCollections = uploaded("p_collections_json") }
            "sync_pull_collections" ->
                remoteCollections?.let { """[{"profile_id":1,"collections_json":$it}]""" } ?: "[]"
            "sync_push_home_catalog_settings" -> "{}".also { remoteHome = uploaded("p_settings_json") }
            "sync_pull_home_catalog_settings" ->
                remoteHome?.let { """[{"profile_id":1,"settings_json":$it}]""" } ?: "[]"
            "sync_push_addons" -> "{}".also { remoteAddons = uploaded("p_addons") }
            "addons" -> remoteAddons
            else -> "[]"
        }
        return MockResponse().setHeader("Content-Type", "application/json").setBody(answer)
    }

    private fun clearLocalData() {
        ProfileSettingsSync.clearAccountState()
        UnsyncedChanges.clear()
        AddonStorage.saveInstalledAddonUrls(1, emptyList())
        AddonStorage.savePendingEdits(1, null)
        AddonRepository.clearLocalState()
        CollectionStorage.savePayload("")
        CollectionRepository.clearLocalState()
        HomeCatalogSettingsStorage.savePayload("")
        HomeCatalogSettingsRepository.clearLocalState()
        CustomPosterUrlStorage.savePattern(null)
        CustomPosterUrlRepository.clearLocalState()
    }

    private fun json(text: String): JsonElement = Json.parseToJsonElement(text)

    private fun Map<String, JsonElement>.text(name: String): String = getValue(name).jsonPrimitive.content

    private fun authState(): MutableStateFlow<AuthState> = privateState(AuthRepository, "_state")

    private fun serverConfiguration(): MutableStateFlow<ServerConfiguration> =
        privateState(ServerConfigurationRepository, "_active")

    @Suppress("UNCHECKED_CAST")
    private fun <T> privateState(owner: Any, name: String): MutableStateFlow<T> =
        owner::class.java.getDeclaredField(name).apply { isAccessible = true }.get(owner) as MutableStateFlow<T>
}
