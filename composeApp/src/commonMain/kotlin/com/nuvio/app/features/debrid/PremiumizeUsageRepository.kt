package com.nuvio.app.features.debrid

import kotlin.concurrent.Volatile
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

internal data class PremiumizeUsageUiState(
    val isLoading: Boolean = false,
    /** False until the account has loaded once; the plan fields mean nothing before that. */
    val accountLoaded: Boolean = false,
    val customerId: String? = null,
    val isActive: Boolean = false,
    val isPremium: Boolean = false,
    val isExpired: Boolean = false,
    val premiumUntilEpochMs: Long? = null,
    val daysLeft: Long? = null,
    val limitUsed: Double? = null,
    val pointsUsed: Int = 0,
    val pointsRemaining: Int = 1000,
    val boosterPoints: Int = 0,
    val todayDownloadedBytes: Long = 0L,
    val monthlyDownloadedBytes: Long = 0L,
    val loadFailed: Boolean = false,
    val errorMessage: String? = null,
)

internal class PremiumizeUsageStore(
    private val loadDailyBytes: () -> String?,
    private val saveDailyBytes: (String) -> Unit,
    private val fetchAccountInfo: suspend (String) -> DebridApiResponse<PremiumizeAccountInfoDto>,
    private val nowMs: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    private val _uiState = MutableStateFlow(PremiumizeUsageUiState())
    val uiState: StateFlow<PremiumizeUsageUiState> = _uiState.asStateFlow()

    private val refreshMutex = Mutex()
    private val stateMutex = Mutex()
    @Volatile
    private var stateGeneration = 0L
    private var hasLoadedLocal = false
    private var dailyBytes: Map<String, Long> = emptyMap()

    private var accountLoaded = false
    private var customerId: String? = null
    private var isActive = false
    private var isPremium = false
    private var isExpired = false
    private var premiumUntilEpochMs: Long? = null
    private var limitUsed: Double? = null
    private var pointsUsed = 0
    private var pointsRemaining = 1000
    private var boosterPoints = 0
    private var lastRefreshAtMs = 0L
    private var lastRefreshApiKey: String? = null
    private var remoteLoaded = false
    private var lastPublishedDateKey: String? = null

    fun ensureLoaded() {
        val generation = stateGeneration
        if (hasLoadedLocal) {
            val todayKey = localDateForEpochMs(nowMs(), timeZone()).toString()
            if (lastPublishedDateKey != todayKey && stateGeneration == generation) {
                publish()
            }
            return
        }
        val stored = runCatching { decodeDailyBytes(loadDailyBytes()) }.getOrDefault(emptyMap())
        if (stateGeneration != generation) return
        dailyBytes = mergeMonotonicDailyBytes(stored, dailyBytes)
        hasLoadedLocal = true
        publish()
    }

    private fun resetInMemoryState() {
        stateGeneration += 1L
        hasLoadedLocal = false
        dailyBytes = emptyMap()
        accountLoaded = false
        customerId = null
        isActive = false
        isPremium = false
        isExpired = false
        premiumUntilEpochMs = null
        limitUsed = null
        pointsUsed = 0
        pointsRemaining = 1000
        boosterPoints = 0
        lastRefreshAtMs = 0L
        lastRefreshApiKey = null
        remoteLoaded = false
        lastPublishedDateKey = null
        _uiState.value = PremiumizeUsageUiState()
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
            val shouldProceed = stateMutex.withLock {
                if (stateGeneration != requestGeneration) return@withLock false
                if (lastRefreshApiKey != normalizedApiKey) {
                    lastRefreshApiKey = normalizedApiKey
                    accountLoaded = false
                    customerId = null
                    isActive = false
                    isPremium = false
                    isExpired = false
                    premiumUntilEpochMs = null
                    limitUsed = null
                    pointsUsed = 0
                    pointsRemaining = 1000
                    boosterPoints = 0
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

            var requestError: Throwable? = null
            val response = try {
                fetchAccountInfo(normalizedApiKey)
            } catch (cancelled: CancellationException) {
                withContext(NonCancellable) {
                    stateMutex.withLock {
                        if (stateGeneration == requestGeneration) {
                            publish(loading = false)
                        }
                    }
                }
                throw cancelled
            } catch (error: Exception) {
                requestError = error
                null
            }

            stateMutex.withLock {
                if (stateGeneration != requestGeneration) return@withLock
                val data = response?.body
                val isSuccess = response?.isSuccessful == true &&
                    data?.status?.trim().equals("success", ignoreCase = true)
                val parsed = isSuccess && data != null && parseAccount(data)
                remoteLoaded = parsed
                val errorMessage = when {
                    response == null -> requestError?.let {
                        safeDebridFailureMessage("Premiumize", it, normalizedApiKey)
                    } ?: "Premiumize network request failed."
                    !response.isSuccessful -> response.errorMessage ?: "HTTP ${response.status}"
                    data == null -> response.errorMessage ?: "Unable to parse Premiumize account response."
                    !isSuccess -> safeDebridProviderMessage(data?.message, normalizedApiKey)
                        ?: data?.status?.takeIf { it.isNotBlank() }
                        ?: "Premiumize did not report a successful account response."
                    !parsed -> "Unable to parse Premiumize account information."
                    else -> null
                }
                publish(loading = false, failed = errorMessage != null, error = errorMessage)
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
            val next = if (hasLoadedLocal) {
                mergeMonotonicDailyBytes(stored, dailyBytes)
            } else {
                stored.toMutableMap()
            }
            val dateKey = localDateForEpochMs(timestampMs, zone).toString()
            next[dateKey] = (next[dateKey] ?: 0L).safeAdd(bytes)
            dailyBytes = pruneDailyBytes(next, timestampMs, zone)
            hasLoadedLocal = true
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

    private fun parseAccount(data: PremiumizeAccountInfoDto): Boolean {
        val premiumUntilSeconds = data.premiumUntil
        val now = Instant.fromEpochMilliseconds(nowMs())
        val expiryInstant = premiumUntilSeconds?.let { seconds ->
            runCatching { Instant.fromEpochSeconds(seconds) }.getOrNull()
        }
        if (premiumUntilSeconds != null && expiryInstant == null) return false
        val expiryEpochMs = expiryInstant?.let { expiry ->
            runCatching { expiry.toEpochMilliseconds() }.getOrNull()
        }
        if (expiryInstant != null && expiryEpochMs == null) return false

        customerId = data.customerId?.trim()?.takeIf { it.isNotBlank() }
        premiumUntilEpochMs = expiryEpochMs
        isActive = expiryInstant != null && expiryInstant > now
        isPremium = expiryInstant != null
        isExpired = expiryInstant != null && !isActive

        val clampedLimit = data.limitUsed
            ?.takeIf { it.isFinite() }
            ?.coerceIn(0.0, 1.0)
        limitUsed = clampedLimit
        pointsUsed = clampedLimit?.let { (it * 1000.0).roundToInt() } ?: 0
        pointsRemaining = clampedLimit?.let { 1000 - (it * 1000.0).roundToInt() } ?: 1000
        boosterPoints = (data.boosterPoints ?: 0).coerceAtLeast(0)
        accountLoaded = true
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

        val localToday = dailyBytes[todayKey] ?: 0L
        val localMonthly = premiumizeCalendarMonthUsageKeys(today).fold(0L) { total, dateKey ->
            total.safeAdd(dailyBytes[dateKey] ?: 0L)
        }

        val computedDaysLeft = premiumUntilEpochMs?.let { daysLeftFrom(it, timestampMs) }

        _uiState.value = PremiumizeUsageUiState(
            isLoading = loading,
            accountLoaded = accountLoaded,
            customerId = customerId,
            isActive = isActive,
            isPremium = isPremium,
            isExpired = isExpired,
            premiumUntilEpochMs = premiumUntilEpochMs,
            daysLeft = computedDaysLeft,
            limitUsed = limitUsed,
            pointsUsed = pointsUsed,
            pointsRemaining = pointsRemaining,
            boosterPoints = boosterPoints,
            todayDownloadedBytes = localToday,
            monthlyDownloadedBytes = localMonthly,
            loadFailed = failed,
            errorMessage = error,
        )
    }
}

internal object PremiumizeUsageRepository {
    private val store = PremiumizeUsageStore(
        loadDailyBytes = DebridSettingsStorage::loadPremiumizeUsageDailyBytes,
        saveDailyBytes = DebridSettingsStorage::savePremiumizeUsageDailyBytes,
        fetchAccountInfo = PremiumizeApiClient::accountInfo,
    )

    val uiState: StateFlow<PremiumizeUsageUiState> = store.uiState

    fun ensureLoaded() = store.ensureLoaded()

    fun onProfileChanged() = store.onProfileChanged()

    fun clearLocalState() = store.clearLocalState()

    suspend fun refresh(apiKey: String, force: Boolean = false) = store.refresh(apiKey, force)

    suspend fun recordStreamedBytes(bytes: Long) = store.recordStreamedBytes(bytes)

    suspend fun refreshUsageWindow() = store.refreshUsageWindow()
}

internal fun premiumizeCalendarMonthUsageKeys(today: LocalDate): List<String> =
    calendarMonthUsageKeys(today)
