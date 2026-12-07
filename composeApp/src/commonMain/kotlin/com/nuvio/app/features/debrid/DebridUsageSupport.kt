package com.nuvio.app.features.debrid

import kotlin.math.ceil
import kotlin.time.Instant
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal const val DEBRID_USAGE_DAY_MS = 24L * 60L * 60L * 1000L
internal const val DEBRID_USAGE_STORAGE_DAYS = 60
internal const val DEBRID_USAGE_MIN_REFRESH_INTERVAL_MS = 60_000L

internal val DebridIsoDateRegex = Regex("""^\d{4}-\d{2}-\d{2}$""")

/** Returns ISO date strings from [today] back through the first day of [today]'s calendar month. */
internal fun calendarMonthUsageKeys(today: LocalDate): List<String> =
    (0 until today.dayOfMonth).map { offset ->
        today.minus(DatePeriod(days = offset)).toString()
    }

internal fun localDateForEpochMs(
    epochMs: Long,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): LocalDate = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(timeZone).date

internal fun pruneDailyBytes(
    values: Map<String, Long>,
    nowMs: Long,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
    storageDays: Int = DEBRID_USAGE_STORAGE_DAYS,
): Map<String, Long> {
    val today = localDateForEpochMs(nowMs, timeZone)
    val oldestKey = today.minus(DatePeriod(days = storageDays)).toString()
    return values.filterKeys { it in oldestKey..today.toString() }
}

internal fun mergeMonotonicDailyBytes(
    stored: Map<String, Long>,
    inMemory: Map<String, Long>,
): MutableMap<String, Long> {
    val merged = stored.toMutableMap()
    inMemory.forEach { (dateKey, bytes) ->
        merged[dateKey] = maxOf(merged[dateKey] ?: 0L, bytes)
    }
    return merged
}

internal fun decodeDailyBytes(raw: String?): Map<String, Long> {
    if (raw.isNullOrBlank()) return emptyMap()
    val root = runCatching { DebridApiJson.json.parseToJsonElement(raw) }
        .getOrNull() as? JsonObject
        ?: return emptyMap()
    return root.toDailyBytesMap()
}

internal fun JsonObject?.toDailyBytesMap(): Map<String, Long> {
    if (this == null) return emptyMap()
    return mapNotNull { (dateKey, value) ->
        if (!DebridIsoDateRegex.matches(dateKey)) return@mapNotNull null
        val bytes = (value as? JsonPrimitive)?.nonNegativeLongOrNull() ?: return@mapNotNull null
        dateKey to bytes
    }.toMap()
}

internal fun encodeDailyBytes(values: Map<String, Long>): String =
    values.toDailyBytesJsonObject().toString()

internal fun Map<String, Long>.toDailyBytesJsonObject(): JsonObject =
    buildJsonObject {
        entries.sortedBy { it.key }.forEach { (dateKey, bytes) -> put(dateKey, bytes) }
    }

internal fun daysLeftFrom(expiryMs: Long, nowMs: Long): Long {
    val remaining = expiryMs - nowMs
    if (remaining <= 0L) return 0L
    return ceil(remaining.toDouble() / DEBRID_USAGE_DAY_MS.toDouble()).toLong()
}

internal fun JsonElement?.nonNegativeLongOrNull(): Long? {
    val raw = (this as? JsonPrimitive)?.content?.trim() ?: return null
    val number = raw.toDoubleOrNull() ?: return null
    if (!number.isFinite() || number < 0.0) return null
    return number.toLong()
}

internal fun Long.safeAdd(delta: Long): Long {
    if (delta <= 0L) return this
    return if (Long.MAX_VALUE - this < delta) Long.MAX_VALUE else this + delta
}

internal fun apiKeyFingerprint(apiKey: String): String {
    val bytes = apiKey.trim().encodeToByteArray()
    fun fnv1a64(seed: ULong, salt: Byte): String {
        var hash = seed xor (salt.toULong() and 0xFFuL)
        hash *= 0x100000001b3uL
        for (byte in bytes) {
            hash = hash xor (byte.toULong() and 0xFFuL)
            hash *= 0x100000001b3uL
        }
        return hash.toString(16).padStart(16, '0')
    }
    return fnv1a64(0xcbf29ce484222325uL, 0x01) +
        fnv1a64(0xcbf29ce484222325uL xor 0x5A5A5A5A5A5A5A5AuL, 0x02)
}
