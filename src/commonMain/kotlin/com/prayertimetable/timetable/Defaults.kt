package com.prayertimetable.timetable

/**
 * Pre-calculated timetable: `[month][day][0..5] = [hour, minute]`.
 *
 * Months and days are 1-based (`1..12`, `1..31`), exactly like the Dart
 * `timetableMap`. When the source is JSON with string keys, convert with
 * `jsonObject.map { (m, days) -> m.toInt() to days.map { (d, v) -> d.toInt() to v } }.toMap()`.
 */
public typealias TimetableMap = Map<Int, Map<Int, List<List<Int>>>>

/**
 * Seconds-since-midnight timetable: `[month - 1][day - 1][0..5]`.
 *
 * A single city's base table; per-city offsets belong in
 * [MonthlyDifferences] (`differences`).
 */
public typealias TimetableList = List<List<List<Int>>>

/** Per-month, per-prayer offsets in seconds: `[month - 1][0..5]`. */
public typealias MonthlyDifferences = List<List<Int>>

/** Prayer ids and names, in the order used by every list in this library. */
public val PRAYER_NAMES: List<String> =
    listOf("fajr", "sunrise", "dhuhr", "asr", "maghrib", "isha")

/** Default jamaah rule per prayer: offset from the adhan time, sunrise has none. */
public val DEFAULT_JAMAAH_METHODS: List<String> = listOf(
    "afterthis",
    "",
    "afterthis",
    "afterthis",
    "afterthis",
    "afterthis",
)

/** Default jamaah offsets `[hours, minutes]` per prayer. */
public val DEFAULT_JAMAAH_OFFSETS: List<List<Int>> = listOf(
    listOf(0, 0),
    listOf(0, 0),
    listOf(0, 0),
    listOf(0, 0),
    listOf(0, 0),
    listOf(0, 0),
)

/** Jamaah disabled for every prayer. */
public val DEFAULT_JAMAAH_PER_PRAYER_OFF: List<Boolean> =
    listOf(false, false, false, false, false, false)

/** Jamaah enabled for every prayer. */
public val DEFAULT_JAMAAH_PER_PRAYER_ON: List<Boolean> =
    listOf(true, true, true, true, true, true)
