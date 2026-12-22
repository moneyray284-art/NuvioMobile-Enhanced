package com.nuvio.app.core.sync

import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal enum class SyncedData(val storageKey: String) {
    ProfileSettings("profile_settings"),
    HomeCatalogs("home_catalogs"),
    Collections("collections"),
    Addons("addons"),
}

internal val UnsyncedChanges = UnsyncedChangesTracker(
    loadPayload = UnsyncedChangesStorage::loadPayload,
    savePayload = UnsyncedChangesStorage::savePayload,
    authState = { AuthRepository.state.value },
)

/**
 * Remembers which local changes the account has not received yet, also across app restarts, so the
 * next pull uploads them instead of replacing them with the older server copy.
 *
 * Data is only tracked once it has matched the account on this device. Until then the local copy can
 * still be plain defaults, and those must never replace what the account has.
 */
internal class UnsyncedChangesTracker(
    private val loadPayload: () -> String?,
    private val savePayload: (String) -> Unit,
    private val authState: () -> AuthState,
) {
    private val lock = SynchronizedObject()
    private val json = Json { ignoreUnknownKeys = true }
    private val revisions = mutableMapOf<String, Long>()
    private var stored: StoredUnsyncedChanges? = null

    fun markChanged(data: SyncedData, profileId: Int) = synchronized(lock) {
        val key = key(data, profileId)
        revisions[key] = revisionOf(key) + 1L
        val current = current()
        if (current.isForSignedInAccount() && current.pending[key] == false) {
            save(current.copy(pending = current.pending + (key to true)))
        }
    }

    fun hasPending(data: SyncedData, profileId: Int): Boolean = synchronized(lock) {
        val current = current()
        current.isForSignedInAccount() && current.pending[key(data, profileId)] == true
    }

    /** Read this before copying the local data, and hand it to [markSynced] once the copy matches the account. */
    fun revision(data: SyncedData, profileId: Int): Long = synchronized(lock) {
        revisionOf(key(data, profileId))
    }

    /** A change made after [revision] was read is not part of what was synced, so it stays pending. */
    fun markSynced(data: SyncedData, profileId: Int, revision: Long) {
        val account = authState() as? AuthState.Authenticated ?: return
        if (account.isAnonymous || account.userId.isBlank()) return
        synchronized(lock) {
            val key = key(data, profileId)
            val current = current().takeIf { it.accountUserId == account.userId }
                ?: StoredUnsyncedChanges(accountUserId = account.userId)
            val updated = current.copy(pending = current.pending + (key to (revisionOf(key) != revision)))
            if (updated != stored) save(updated)
        }
    }

    fun forgetProfile(profileId: Int) = synchronized(lock) {
        val current = current()
        val updated = current.copy(pending = current.pending - SyncedData.entries.map { key(it, profileId) }.toSet())
        if (updated != current) save(updated)
    }

    fun clear() = synchronized(lock) {
        save(StoredUnsyncedChanges())
    }

    /** An offline start can open a cached profile before the session is restored; that is still the same account. */
    private fun StoredUnsyncedChanges.isForSignedInAccount(): Boolean {
        val trackedUserId = accountUserId ?: return false
        val account = authState() as? AuthState.Authenticated ?: return true
        return !account.isAnonymous && account.userId == trackedUserId
    }

    private fun current(): StoredUnsyncedChanges = stored ?: load().also { stored = it }

    private fun load(): StoredUnsyncedChanges = loadPayload()
        ?.takeIf { it.isNotBlank() }
        ?.let { payload -> runCatching { json.decodeFromString<StoredUnsyncedChanges>(payload) }.getOrNull() }
        ?: StoredUnsyncedChanges()

    private fun save(updated: StoredUnsyncedChanges) {
        stored = updated
        savePayload(json.encodeToString(StoredUnsyncedChanges.serializer(), updated))
    }

    private fun revisionOf(key: String): Long = revisions[key] ?: 0L

    private fun key(data: SyncedData, profileId: Int): String = "${data.storageKey}_$profileId"
}

@Serializable
private data class StoredUnsyncedChanges(
    val accountUserId: String? = null,
    val pending: Map<String, Boolean> = emptyMap(),
)

internal expect object UnsyncedChangesStorage {
    fun loadPayload(): String?
    fun savePayload(payload: String)
}
