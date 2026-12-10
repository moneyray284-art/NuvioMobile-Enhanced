package com.nuvio.app.features.debrid

import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val DECIMAL_TB_BYTES = 1_000_000_000_000L

internal enum class TorboxPlan(
    val displayName: String,
    val monthlyAllowanceBytes: Long,
) {
    FREE("Free", 5L * DECIMAL_TB_BYTES),
    ESSENTIAL("Essential", 10L * DECIMAL_TB_BYTES),
    STANDARD("Standard", 20L * DECIMAL_TB_BYTES),
    PRO("Pro", 30L * DECIMAL_TB_BYTES),
    ;

    companion object {
        fun fromCode(code: Int?): TorboxPlan = when (code) {
            1 -> ESSENTIAL
            2 -> PRO
            3 -> STANDARD
            else -> FREE
        }

        fun fromName(name: String?): TorboxPlan? {
            val normalized = name?.trim()?.takeIf { it.isNotBlank() } ?: return null
            return TorboxPlan.entries.firstOrNull { it.displayName.equals(normalized, ignoreCase = true) }
        }
    }
}

internal data class TorboxUsageUiState(
    val isLoading: Boolean = false,
    val email: String? = null,
    val plan: TorboxPlan? = null,
    val isSubscribed: Boolean = false,
    val expiryEpochMs: Long? = null,
    val cooldownEpochMs: Long? = null,
    val daysLeft: Long? = null,
    val todayDownloadedBytes: Long = 0L,
    val monthlyDownloadedBytes: Long = 0L,
    val loadFailed: Boolean = false,
    val errorMessage: String? = null,
)

private data class TorboxRemoteUsageSnapshot(
    val apiKeyFingerprint: String,
    val statsBytes: Map<String, Long>,
    val localBaselineBytes: Map<String, Long>,
)

internal class TorboxUsageStore(
    private val loadDailyBytes: () -> String?,
    private val saveDailyBytes: (String) -> Unit,
    private val loadRemoteSnapshot: () -> String?,
    private val saveRemoteSnapshot: (String) -> Unit,
    private val fetchUser: suspend (String) -> DebridApiResponse<TorboxEnvelopeDto<JsonElement>>,
    private val fetchUserStats: suspend (String) -> DebridApiResponse<TorboxEnvelopeDto<JsonElement>>,
    private val nowMs: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    private val _uiState = MutableStateFlow(TorboxUsageUiState())
    val uiState: StateFlow<TorboxUsageUiState> = _uiState.asStateFlow()

    private val refreshMutex = Mutex()
    private val stateMutex = Mutex()
    @Volatile
    private var stateGeneration = 0L
    private var hasLoadedDailyBytes = false
    private var hasLoadedRemoteSnapshot = false
    private var dailyBytes: Map<String, Long> = emptyMap()
    private var statsFingerprint: String? = null
    private var statsBytes: Map<String, Long> = emptyMap()
    private var statsLocalBaselineBytes: Map<String, Long> = emptyMap()

    private var plan: TorboxPlan? = null
    private var email: String? = null
    private var isSubscribed = false
    private var expiryEpochMs: Long? = null
    private var cooldownEpochMs: Long? = null
    private var lastRefreshAtMs = 0L
    private var lastRefreshApiKey: String? = null
    private var remoteLoaded = false
    private var lastPublishedDateKey: String? = null

    fun ensureLoaded() {
        val generation = stateGeneration
        var loadedSomething = false
        if (!hasLoadedDailyBytes) {
            val stored = runCatching { decodeDailyBytes(loadDailyBytes()) }.getOrDefault(emptyMap())
            if (stateGeneration != generation) return
            dailyBytes = mergeMonotonicDailyBytes(stored, dailyBytes)
            hasLoadedDailyBytes = true
            loadedSomething = true
        }
        if (!hasLoadedRemoteSnapshot) {
            val persistedRemote = runCatching {
                decodeTorboxRemoteSnapshot(loadRemoteSnapshot())
            }.getOrNull()
            if (stateGeneration != generation) return
            val expectedFingerprint = lastRefreshApiKey?.let(::apiKeyFingerprint)
            if (persistedRemote != null && (expectedFingerprint == null || persistedRemote.apiKeyFingerprint == expectedFingerprint)) {
                statsFingerprint = persistedRemote.apiKeyFingerprint
                statsBytes = persistedRemote.statsBytes
                statsLocalBaselineBytes = persistedRemote.localBaselineBytes
            }
            hasLoadedRemoteSnapshot = true
            loadedSomething = true
        }
        if (stateGeneration != generation) return
        val todayKey = localDateForEpochMs(nowMs(), timeZone()).toString()
        if (loadedSomething || lastPublishedDateKey != todayKey) {
            publish()
        }
    }

    private fun resetInMemoryState() {
        stateGeneration += 1L
        hasLoadedDailyBytes = false
        hasLoadedRemoteSnapshot = false
        dailyBytes = emptyMap()
        statsFingerprint = null
        statsBytes = emptyMap()
        statsLocalBaselineBytes = emptyMap()
        plan = null
        email = null
        isSubscribed = false
        expiryEpochMs = null
        cooldownEpochMs = null
        lastRefreshAtMs = 0L
        lastRefreshApiKey = null
        remoteLoaded = false
        lastPublishedDateKey = null
        _uiState.value = TorboxUsageUiState()
    }

    fun onProfileChanged() {
        resetInMemoryState()
        ensureLoaded()
    }

    fun clearLocalState() {
        resetInMemoryState()
    }

    suspend fun refresh(apiKey: String, force: Boolean = false) {
        val normalizedApiKey = apiKey.trim()
        if (normalizedApiKey.isBlank()) return
        val requestGeneration = stateGeneration
        stateMutex.withLock {
            if (stateGeneration != requestGeneration) return
            ensureLoaded()
        }

        refreshMutex.withLock {
            if (stateGeneration != requestGeneration) return
            val fingerprint = apiKeyFingerprint(normalizedApiKey)
            val shouldProceed = stateMutex.withLock {
                if (stateGeneration != requestGeneration) return@withLock false
                if (lastRefreshApiKey != normalizedApiKey) {
                    lastRefreshApiKey = normalizedApiKey
                    plan = null
                    email = null
                    isSubscribed = false
                    expiryEpochMs = null
                    cooldownEpochMs = null
                    if (statsFingerprint != fingerprint) {
                        statsFingerprint = fingerprint
                        statsBytes = emptyMap()
                        statsLocalBaselineBytes = emptyMap()
                        runCatching { saveRemoteSnapshot("") }
                    }
                    lastRefreshAtMs = 0L
                    remoteLoaded = false
                    publish(loading = false, failed = false, error = null)
                }

                val startedAtMs = nowMs()
                if (!force && remoteLoaded && startedAtMs - lastRefreshAtMs in 0L until DEBRID_USAGE_MIN_REFRESH_INTERVAL_MS) {
                    if (lastPublishedDateKey != localDateForEpochMs(startedAtMs, timeZone()).toString()) {
                        publish()
                    }
                    return@withLock false
                }
                lastRefreshAtMs = startedAtMs
                _uiState.value = _uiState.value.copy(isLoading = true, loadFailed = false, errorMessage = null)
                true
            }
            if (!shouldProceed) return
            val localBytesAtRequestStart = stateMutex.withLock {
                if (stateGeneration != requestGeneration) return
                dailyBytes.toMap()
            }

            // Network calls happen outside the state lock so usage recording never waits on them.
            suspend fun <T> safeCall(block: suspend () -> T): Pair<T?, Throwable?> = try {
                block() to null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                null to error
            }

            var requestError: Throwable? = null
            val responses = try {
                coroutineScope {
                    val user = async { safeCall { fetchUser(normalizedApiKey) } }
                    val stats = async { safeCall { fetchUserStats(normalizedApiKey) } }
                    user.await() to stats.await()
                }
            } catch (error: CancellationException) {
                withContext(NonCancellable) {
                    stateMutex.withLock {
                        if (stateGeneration == requestGeneration) {
                            publish(loading = false)
                        }
                    }
                }
                throw error
            } catch (error: Exception) {
                requestError = error
                null
            }

            stateMutex.withLock {
                if (stateGeneration != requestGeneration) return@withLock
                var anySuccess = false
                var userError: String? = null
                var statsError: String? = null
                if (responses != null) {
                    val (userResult, statsResult) = responses
                    val (userResponse, userException) = userResult
                    val (statsResponse, statsException) = statsResult
                    val userEnvelope = userResponse?.body
                        ?.takeIf { userResponse.isSuccessful && it.success != false }
                    val statsEnvelope = statsResponse?.body
                        ?.takeIf { statsResponse.isSuccessful && it.success != false }

                    userEnvelope?.data?.let { data ->
                        if (parseUser(data)) {
                            anySuccess = true
                        } else {
                            userError = "Unable to parse TorBox account response."
                        }
                    }
                    statsEnvelope?.data?.let { data ->
                        applyRemoteStats(data, fingerprint, localBytesAtRequestStart)
                        anySuccess = true
                    }
                    userError = userError ?: torboxResponseError(userResponse, userException, normalizedApiKey)
                    statsError = torboxResponseError(statsResponse, statsException, normalizedApiKey)
                } else {
                    userError = requestError?.let { safeDebridFailureMessage("TorBox", it, normalizedApiKey) }
                    statsError = userError
                }

                val error = userError ?: statsError
                remoteLoaded = anySuccess && error == null
                publish(loading = false, failed = error != null, error = error)
            }
        }
    }

    suspend fun recordStreamedBytes(bytes: Long) {
        if (bytes <= 0L) return
        val generation = stateGeneration
        val timestampMs = nowMs()
        val zone = timeZone()
        stateMutex.withLock {
            if (stateGeneration != generation) return@withLock
            val stored = runCatching { decodeDailyBytes(loadDailyBytes()) }.getOrDefault(emptyMap())
            val next = if (hasLoadedDailyBytes) {
                mergeMonotonicDailyBytes(stored, dailyBytes)
            } else {
                stored.toMutableMap()
            }
            val dateKey = localDateForEpochMs(timestampMs, zone).toString()
            next[dateKey] = (next[dateKey] ?: 0L).safeAdd(bytes)
            dailyBytes = pruneDailyBytes(next, timestampMs, zone)
            hasLoadedDailyBytes = true
            runCatching { saveDailyBytes(encodeDailyBytes(dailyBytes)) }
            publish()
        }
    }

    suspend fun refreshUsageWindow() {
        stateMutex.withLock {
            ensureLoaded()
            publish()
        }
    }

    private fun applyRemoteStats(
        data: JsonElement,
        fingerprint: String,
        localBytesAtRequestStart: Map<String, Long>,
    ) {
        val timestampMs = nowMs()
        val zone = timeZone()
        val parsedStats = parseTorboxBandwidthBytes(data, zone)
        // Preserve remote history older than a 28-day fresh window so days 1-3 of a 31-day month
        // are not lost once they roll out of TorBox's 30-day API window (including UTC offset shifts).
        val defaultWindowStart = localDateForEpochMs(timestampMs, zone)
            .minus(DatePeriod(days = 27))
            .toString()
        val apiWindowCutoff = minOf(defaultWindowStart, parsedStats.keys.minOrNull() ?: defaultWindowStart)

        val preservedStats = if (statsFingerprint == fingerprint) {
            statsBytes.filterKeys { it < apiWindowCutoff }.toMutableMap()
        } else {
            mutableMapOf()
        }
        val preservedBaseline = if (statsFingerprint == fingerprint) {
            statsLocalBaselineBytes.filterKeys { it < apiWindowCutoff }.toMutableMap()
        } else {
            mutableMapOf()
        }

        parsedStats.forEach { (dateKey, bytes) -> preservedStats[dateKey] = bytes }
        localBytesAtRequestStart
            .filterKeys { it >= apiWindowCutoff }
            .forEach { (dateKey, bytes) -> preservedBaseline[dateKey] = bytes }

        statsFingerprint = fingerprint
        statsBytes = pruneDailyBytes(preservedStats, timestampMs, zone)
        statsLocalBaselineBytes = pruneDailyBytes(preservedBaseline, timestampMs, zone)
        hasLoadedRemoteSnapshot = true
        runCatching {
            saveRemoteSnapshot(
                encodeTorboxRemoteSnapshot(
                    TorboxRemoteUsageSnapshot(
                        apiKeyFingerprint = fingerprint,
                        statsBytes = statsBytes,
                        localBaselineBytes = statsLocalBaselineBytes,
                    ),
                ),
            )
        }
    }

    private fun parseUser(element: JsonElement): Boolean {
        val user = when (element) {
            is JsonObject -> element
            is JsonArray -> element.firstOrNull() as? JsonObject
            else -> null
        } ?: return false

        email = user["email"]?.stringValueOrNull()?.takeIf { it.isNotBlank() }

        val planElement = user["plan"]
        val planCode = planElement?.intValueOrNull()
        val planName = planElement?.stringValueOrNull()
        when {
            planCode != null -> plan = TorboxPlan.fromCode(planCode)
            !planName.isNullOrBlank() -> TorboxPlan.fromName(planName)?.let { plan = it }
        }

        isSubscribed = user["is_subscribed"]?.booleanValueOrNull()
            ?: user["isSubscribed"]?.booleanValueOrNull()
            ?: false

        expiryEpochMs = timestampMs(user["premium_expires_at"])
            ?: timestampMs(user["subscription_expires_at"])

        cooldownEpochMs = timestampMs(user["cooldown_until"])
            ?: timestampMs(user["cooldownUntil"])
        return true
    }

    private fun publish(
        loading: Boolean = _uiState.value.isLoading,
        failed: Boolean = _uiState.value.loadFailed,
        error: String? = _uiState.value.errorMessage,
    ) {
        val timestampMs = nowMs()
        val today = localDateForEpochMs(timestampMs, timeZone())
        val todayKey = today.toString()
        lastPublishedDateKey = todayKey

        val todayUsage = combinedUsageFor(todayKey)
        val monthlyUsage = torboxCalendarMonthUsageKeys(today).fold(0L) { total, dateKey ->
            total.safeAdd(combinedUsageFor(dateKey))
        }

        _uiState.value = TorboxUsageUiState(
            isLoading = loading,
            email = email,
            plan = plan,
            isSubscribed = isSubscribed,
            expiryEpochMs = expiryEpochMs,
            cooldownEpochMs = cooldownEpochMs,
            daysLeft = expiryEpochMs?.let { daysLeftFrom(it, timestampMs) },
            todayDownloadedBytes = todayUsage,
            monthlyDownloadedBytes = monthlyUsage,
            loadFailed = failed,
            errorMessage = error,
        )
    }

    private fun combinedUsageFor(dateKey: String): Long {
        val localBytes = dailyBytes[dateKey] ?: 0L
        val localBytesAtSnapshot = statsLocalBaselineBytes[dateKey] ?: 0L
        val baselineBytes = maxOf(statsBytes[dateKey] ?: 0L, localBytesAtSnapshot)
        val localBytesSinceSnapshot = (localBytes - localBytesAtSnapshot).coerceAtLeast(0L)
        return baselineBytes.safeAdd(localBytesSinceSnapshot)
    }
}

internal object TorboxUsageRepository {
    private val store = TorboxUsageStore(
        loadDailyBytes = DebridSettingsStorage::loadTorboxUsageDailyBytes,
        saveDailyBytes = DebridSettingsStorage::saveTorboxUsageDailyBytes,
        loadRemoteSnapshot = DebridSettingsStorage::loadTorboxUsageRemoteSnapshot,
        saveRemoteSnapshot = DebridSettingsStorage::saveTorboxUsageRemoteSnapshot,
        fetchUser = TorboxApiClient::fetchUser,
        fetchUserStats = TorboxApiClient::fetchUserStats,
    )

    val uiState: StateFlow<TorboxUsageUiState> = store.uiState

    fun ensureLoaded() = store.ensureLoaded()

    fun onProfileChanged() = store.onProfileChanged()

    fun clearLocalState() = store.clearLocalState()

    suspend fun refresh(apiKey: String, force: Boolean = false) = store.refresh(apiKey, force)

    suspend fun recordStreamedBytes(bytes: Long) = store.recordStreamedBytes(bytes)

    suspend fun refreshUsageWindow() = store.refreshUsageWindow()
}

internal fun torboxCalendarMonthUsageKeys(today: LocalDate): List<String> =
    calendarMonthUsageKeys(today)

internal fun parseTorboxBandwidthBytes(
    element: JsonElement,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): Map<String, Long> {
    val parsed = mutableMapOf<String, Long>()
    val buckets = when (element) {
        is JsonArray -> element
        is JsonObject -> element.firstValue(
            "bandwidth_usage",
            "bandwidthUsage",
            "bandwidth",
            "daily_usage",
            "usage_by_day",
        ) ?: return emptyMap()
        else -> return emptyMap()
    }

    fun collect(value: JsonElement, inheritedDate: String? = null) {
        when (value) {
            is JsonArray -> value.forEach { collect(it, inheritedDate) }
            is JsonObject -> {
                val dateKey = value.firstDate(
                    "time_group",
                    "timeGroup",
                    "date",
                    "day",
                    "time",
                    "timestamp",
                    "created_at",
                )?.toLocalDateKey(timeZone) ?: inheritedDate
                val bytes = value.bandwidthBytes()
                if (dateKey != null && bytes != null) {
                    parsed[dateKey] = (parsed[dateKey] ?: 0L).safeAdd(bytes)
                } else {
                    value.forEach { (key, child) ->
                        val keyDate = parseTorboxBucketDate(key, timeZone)?.toString()
                        val childDate = when (child) {
                            is JsonPrimitive -> keyDate
                            else -> keyDate ?: dateKey
                        }
                        collect(child, childDate)
                    }
                }
            }
            is JsonPrimitive -> {
                val bytes = value.nonNegativeLongOrNull()
                if (inheritedDate != null && bytes != null) {
                    parsed[inheritedDate] = (parsed[inheritedDate] ?: 0L).safeAdd(bytes)
                }
            }
            else -> Unit
        }
    }
    collect(buckets)
    return parsed
}

internal fun parseTorboxBucketDate(
    raw: String,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): LocalDate? {
    val value = raw.trim()
    // Daily groupings emitted at UTC midnight (or bare dates) represent that calendar day directly;
    // shifting 00:00:00Z into negative UTC offsets would misattribute buckets to the previous day.
    UtcMidnightBucketRegex.matchEntire(value)?.let { match ->
        return runCatching { LocalDate.parse(match.groupValues[1]) }.getOrNull()
    }
    val epochMs = parseTimestampMs(value) ?: return null
    return localDateForEpochMs(epochMs, timeZone)
}

private val UtcMidnightBucketRegex =
    Regex("""^(\d{4}-\d{2}-\d{2})(?:[T ]00:00:00(?:\.0+)?(?:[zZ]|[+-]00:?00)?)?$""")
private val ZoneSuffixRegex = Regex("""([zZ]|[+-]\d{2}:?\d{2})$""")

private fun encodeTorboxRemoteSnapshot(snapshot: TorboxRemoteUsageSnapshot): String =
    buildJsonObject {
        put("fingerprint", snapshot.apiKeyFingerprint)
        put("stats", snapshot.statsBytes.toDailyBytesJsonObject())
        put("baseline", snapshot.localBaselineBytes.toDailyBytesJsonObject())
    }.toString()

private fun decodeTorboxRemoteSnapshot(raw: String?): TorboxRemoteUsageSnapshot? {
    if (raw.isNullOrBlank()) return null
    val root = runCatching { DebridApiJson.json.parseToJsonElement(raw) }
        .getOrNull() as? JsonObject
        ?: return null
    val fingerprint = root["fingerprint"]?.stringValueOrNull()?.takeIf { it.isNotBlank() } ?: return null
    return TorboxRemoteUsageSnapshot(
        apiKeyFingerprint = fingerprint,
        statsBytes = (root["stats"] as? JsonObject).toDailyBytesMap(),
        localBaselineBytes = (root["baseline"] as? JsonObject).toDailyBytesMap(),
    )
}

private fun torboxResponseError(
    response: DebridApiResponse<TorboxEnvelopeDto<JsonElement>>?,
    exception: Throwable?,
    apiKey: String,
): String? {
    if (response == null) {
        return exception?.let { safeDebridFailureMessage("TorBox", it, apiKey) }
            ?: "TorBox network request failed."
    }
    if (!response.isSuccessful) return response.errorMessage ?: "HTTP ${response.status}"
    val envelope = response.body ?: return response.errorMessage ?: "Unable to parse TorBox response."
    if (envelope.success == false) {
        return safeDebridProviderMessage(envelope.error ?: envelope.detail, apiKey)
            ?: response.errorMessage
            ?: "TorBox rejected the request."
    }
    if (envelope.data == null) return response.errorMessage ?: "TorBox response did not include account data."
    return response.errorMessage
}

private fun JsonElement.toLocalDateKey(timeZone: TimeZone): String? =
    stringValueOrNull()?.let { parseTorboxBucketDate(it, timeZone) }?.toString()

private fun JsonObject.firstValue(vararg keys: String): JsonElement? =
    keys.firstNotNullOfOrNull { this[it] }

private fun JsonObject.firstDate(vararg keys: String): JsonElement? = firstValue(*keys)

private fun JsonObject.bandwidthBytes(): Long? {
    val components = listOf("cdn", "webdav", "zips")
        .mapNotNull { this[it].nonNegativeLongOrNull() } +
        listOfNotNull(firstValue("uncached_torrents", "uncachedTorrents", "uncached_torrent")?.nonNegativeLongOrNull())
    if (components.isNotEmpty()) return components.fold(0L) { total, bytes -> total.safeAdd(bytes) }
    return firstValue(
        "total_download",
        "total_downloaded_bandwidth",
        "downloaded_bytes",
        "bytes_downloaded",
        "total_downloaded_bytes",
        "total_bytes",
        "downloaded",
        "bandwidth",
        "bytes",
        "download",
    )?.nonNegativeLongOrNull()
}

private fun timestampMs(element: JsonElement?): Long? {
    val primitive = element as? JsonPrimitive ?: return null
    val raw = primitive.content.trim()
    if (raw.isBlank()) return null
    return parseTimestampMs(raw)
}

private fun parseTimestampMs(rawValue: String): Long? {
    val raw = rawValue.trim()
    if (raw.isBlank()) return null

    val numeric = raw.toDoubleOrNull()
    if (numeric != null) {
        if (!numeric.isFinite() || numeric <= 0.0) return null
        val value = numeric.toLong()
        return if (value < 100_000_000_000L) value * 1000L else value
    }

    val candidate = if (DebridIsoDateRegex.matches(raw)) "${raw}T00:00:00Z" else raw.replace(' ', 'T')
    val zoned = if (ZoneSuffixRegex.containsMatchIn(candidate)) candidate else "${candidate}Z"
    return runCatching { Instant.parse(candidate) }
        .recoverCatching { Instant.parse(zoned) }
        .getOrNull()
        ?.toEpochMilliseconds()
}

private fun JsonElement.intValueOrNull(): Int? =
    (this as? JsonPrimitive)?.content?.trim()?.toIntOrNull()

private fun JsonElement.stringValueOrNull(): String? =
    (this as? JsonPrimitive)?.content

private fun JsonElement.booleanValueOrNull(): Boolean? =
    (this as? JsonPrimitive)?.content?.trim()?.toBooleanStrictOrNull()
