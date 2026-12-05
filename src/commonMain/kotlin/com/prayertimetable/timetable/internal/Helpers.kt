package com.prayertimetable.timetable.internal

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlin.time.Duration.Companion.seconds
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlin.math.floor
import kotlin.math.roundToLong

/** Dart's `double.parse(value.toStringAsFixed(2))` for non-negative values. */
internal fun round2Decimals(value: Double): Double = roundHalfAway(value, 2)

internal fun roundDecimals(value: Double, decimals: Int): Double = roundHalfAway(value, decimals)

private fun roundHalfAway(value: Double, decimals: Int): Double {
    if (!value.isFinite()) return value
    var factor = 1.0
    repeat(decimals) { factor *= 10 }
    val scaled = value * factor
    val rounded = if (scaled >= 0) floor(scaled + 0.5) else kotlin.math.ceil(scaled - 0.5)
    return rounded / factor
}

/**
 * Whether [instant] falls in daylight saving time in [zone].
 *
 * `kotlinx-datetime` has no `isDst` flag, so this compares the offset with the
 * smaller of the January and July offsets — the standard offset for every real
 * zone (DST always adds time).
 */
internal fun isDaylightSaving(zone: TimeZone, instant: Instant): Boolean {
    val year = instant.toLocalDateTime(zone).year
    val january = zone.offsetAt(LocalDate(year, 1, 1).atStartOfDayIn(zone)).totalSeconds
    val july = zone.offsetAt(LocalDate(year, 7, 1).atStartOfDayIn(zone)).totalSeconds
    val standard = minOf(january, july)
    return zone.offsetAt(instant).totalSeconds > standard
}

/**
 * Wall clock → instant with the Dart `timezone` package's ambiguity rule.
 *
 * Where a local time occurs twice (the hour that repeats at a fall-back), the
 * Dart package picks the **later** instant (standard time); `kotlinx-datetime`
 * picks the earlier one. Where a local time does not exist (spring-forward
 * gap), both shift it forward by the same amount. This keeps the port's times
 * identical to `adhan_dart`'s.
 */
internal fun localToInstant(local: LocalDateTime, zone: TimeZone): Instant {
    val guess = local.toInstant(zone)
    val localSeconds = local.toInstant(TimeZone.UTC).epochSeconds

    val offsets = listOf(
        zone.offsetAt(guess),
        zone.offsetAt(guess + (-24).hours),
        zone.offsetAt(guess + 24.hours),
    ).distinct()

    val candidates = offsets.mapNotNull { offset ->
        val candidate = Instant.fromEpochSeconds(localSeconds - offset.totalSeconds)
        if (candidate.toLocalDateTime(zone) == local) candidate else null
    }

    return candidates.maxOrNull() ?: guess
}

/** Start of the civil day [date] in [zone]. */
internal fun dayStart(date: LocalDate, zone: TimeZone): Instant = date.atStartOfDayIn(zone)

/** Start of the next civil day after [date] in [zone] — the end of [date]. */
internal fun dayEnd(date: LocalDate, zone: TimeZone): Instant =
    date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone)

/** Whole minutes between two instants, truncated like Dart's `Duration.inMinutes`. */
internal fun minutesBetween(from: Instant, to: Instant): Long = (to - from).inWholeMinutes

/** Whole seconds between two instants. */
internal fun secondsBetween(from: Instant, to: Instant): Long = (to - from).inWholeSeconds

/** Two-digit zero padding (`7` → `"07"`). */
public fun twoDigits(value: Int): String = value.toString().padStart(2, '0')

/** Legacy alias of [twoDigits] that only pads values below 10. */
public fun appendZero(unit: Int): String = if (unit < 10) "0$unit" else "$unit"

/** `HH:mm` for a [kotlin.time.Duration]. */
public fun printDuration(
    duration: kotlin.time.Duration,
    adjustSeconds: Long = 0,
    round: Boolean = false,
): String {
    val adjusted = duration + adjustSeconds.seconds
    val hours = adjusted.inWholeHours
    val minutes = adjusted.inWholeMinutes % 60
    val seconds = adjusted.inWholeSeconds % 60
    return if (round) {
        "${twoDigits(hours.toInt())}:${twoDigits(minutes.toInt())}"
    } else {
        "${twoDigits(hours.toInt())}:${twoDigits(minutes.toInt())}:${twoDigits(seconds.toInt())}"
    }
}

/** `2h 30m 15s` for a [kotlin.time.Duration]. */
public fun printDurationAlt(
    duration: kotlin.time.Duration,
    adjustSeconds: Long = 0,
    round: Boolean = false,
): String {
    val adjusted = duration + adjustSeconds.seconds
    val hours = adjusted.inWholeHours
    val minutes = adjusted.inWholeMinutes % 60
    val seconds = adjusted.inWholeSeconds % 60
    val h = if (hours == 0L) "0h" else "${hours}h"
    return if (round) "$h ${minutes}m" else "$h ${minutes}m ${seconds}s"
}

/** Capitalises the first character of [value]. */
public fun capitalise(value: String): String =
    if (value.isNotEmpty()) value[0].uppercase() + value.substring(1) else ""

/** Rounds to the nearest whole number of seconds (helper for time formatting). */
internal fun secondsRound(value: Double): Long = value.roundToLong()

/**
 * Calendar arithmetic helper mirrored from `adhan_dart`: the next civil day is
 * [date] + 1 day, never "this instant + 24 hours".
 */
internal fun dateByAddingDays(date: LocalDate, days: Int): LocalDate =
    if (days >= 0) date.plus(days, DateTimeUnit.DAY) else date.minus(-days, DateTimeUnit.DAY)
