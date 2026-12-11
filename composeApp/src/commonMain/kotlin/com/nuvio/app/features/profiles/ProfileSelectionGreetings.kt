package com.nuvio.app.features.profiles

import kotlin.random.Random
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

internal enum class GreetingDayPeriod {
    MORNING,
    AFTERNOON,
    EVENING,
    LATE_NIGHT,
}

internal fun greetingDayPeriodForHour(hour: Int): GreetingDayPeriod {
    val normalizedHour = ((hour % 24) + 24) % 24
    return when (normalizedHour) {
        in 5..11 -> GreetingDayPeriod.MORNING
        in 12..16 -> GreetingDayPeriod.AFTERNOON
        in 17..21 -> GreetingDayPeriod.EVENING
        else -> GreetingDayPeriod.LATE_NIGHT
    }
}

internal fun profileSelectionGreetingsForPeriod(period: GreetingDayPeriod): List<String> = when (period) {
    GreetingDayPeriod.MORNING -> listOf(
        "Good morning",
        "Morning watch",
        "Early start",
        "Coffee & a show",
    )
    GreetingDayPeriod.AFTERNOON -> listOf(
        "Good afternoon",
        "Afternoon break",
        "Midday escape",
        "Press play",
    )
    GreetingDayPeriod.EVENING -> listOf(
        "Movie night",
        "Good evening",
        "Lights down",
        "Unwind time",
    )
    GreetingDayPeriod.LATE_NIGHT -> listOf(
        "Late night watch",
        "One more episode",
        "Night owl",
        "Still up?",
    )
}

internal fun profileSelectionGreetingsForHour(hour: Int): List<String> =
    profileSelectionGreetingsForPeriod(greetingDayPeriodForHour(hour))

internal fun currentLocalHour(): Int =
    Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).hour

internal fun pickNextGreetingIndex(
    poolSize: Int,
    previousIndex: Int?,
    initialIndex: Int,
    random: Random = Random.Default,
): Int {
    if (poolSize <= 1) return 0
    val safeInitial = ((initialIndex % poolSize) + poolSize) % poolSize
    val safePrevious = if (previousIndex != null && previousIndex in 0 until poolSize) previousIndex else -1
    return if (safeInitial == safePrevious) {
        (safeInitial + random.nextInt(1, poolSize)) % poolSize
    } else {
        safeInitial
    }
}
