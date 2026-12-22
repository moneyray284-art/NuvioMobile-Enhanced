package com.nuvio.app.features.downloads

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import platform.Foundation.NSUserDefaults

/** A transfer iOS runs in the background session, as needed to pick it up in a later process. */
@Serializable
internal data class BackgroundTransfer(
    val fileName: String,
    val allowsCellular: Boolean,
    /** The bytes arrived while nothing was there to receive them; the file waits to be claimed. */
    val isFinished: Boolean = false,
    /** Bytes already in the partial file that the finished file has to be appended to. */
    val resumeOffset: Long = 0L,
)

/**
 * Transfers handed to the background session outlive the app's process. This remembers them by
 * download id, so a relaunched app reconnects to them instead of discarding what they fetched.
 */
internal object BackgroundTransferRegistry {
    private const val KEY = "downloads_background_transfers"
    private val lock = SynchronizedObject()
    private val json = Json { ignoreUnknownKeys = true }

    operator fun get(downloadId: String): BackgroundTransfer? = synchronized(lock) { read()[downloadId] }

    operator fun contains(downloadId: String): Boolean = get(downloadId) != null

    fun put(downloadId: String, transfer: BackgroundTransfer) = synchronized(lock) {
        write(read() + (downloadId to transfer))
    }

    fun remove(downloadId: String) = synchronized(lock) {
        val transfers = read()
        if (downloadId in transfers) write(transfers - downloadId)
    }

    fun idsForFile(fileName: String): List<String> = synchronized(lock) {
        read().filterValues { it.fileName == fileName }.keys.toList()
    }

    private fun read(): Map<String, BackgroundTransfer> =
        NSUserDefaults.standardUserDefaults.stringForKey(KEY)
            ?.let { stored -> runCatching { json.decodeFromString<Map<String, BackgroundTransfer>>(stored) }.getOrNull() }
            .orEmpty()

    private fun write(transfers: Map<String, BackgroundTransfer>) {
        if (transfers.isEmpty()) {
            NSUserDefaults.standardUserDefaults.removeObjectForKey(KEY)
        } else {
            NSUserDefaults.standardUserDefaults.setObject(json.encodeToString(transfers), forKey = KEY)
        }
    }
}
