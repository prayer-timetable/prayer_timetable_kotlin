package com.prayertimetable.timetable.internal

import com.prayertimetable.timetable.DEFAULT_JAMAAH_METHODS
import com.prayertimetable.timetable.DEFAULT_JAMAAH_OFFSETS
import com.prayertimetable.timetable.DEFAULT_JAMAAH_PER_PRAYER_OFF
import com.prayertimetable.timetable.MonthlyDifferences
import com.prayertimetable.timetable.PRAYER_NAMES
import com.prayertimetable.timetable.Prayer
import com.prayertimetable.timetable.TimetableCalc
import com.prayertimetable.timetable.TimetableList
import com.prayertimetable.timetable.TimetableMap
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Core generator: one day of six [Prayer]s from a pre-calculated map, a
 * seconds-based list, or astronomical calculation.
 *
 * `now` carries both the civil date and the wall-clock time used for the
 * "current / next / jamaah pending" flags, exactly like `adhan_dart`'s
 * `timestamp`.
 */
internal fun prayersGen(
    now: LocalDateTime,
    zone: TimeZone,
    timetableMap: TimetableMap? = null,
    timetableList: TimetableList? = null,
    differences: MonthlyDifferences? = null,
    timetableCalc: TimetableCalc? = null,
    hijriOffset: Int = 0,
    jamaahOn: Boolean = false,
    jamaahMethods: List<String> = DEFAULT_JAMAAH_METHODS,
    jamaahOffsets: List<List<Int>> = DEFAULT_JAMAAH_OFFSETS,
    jamaahPerPrayer: List<Boolean> = DEFAULT_JAMAAH_PER_PRAYER_OFF,
    joinDhuhr: Boolean = false,
    joinMaghrib: Boolean = false,
    prayerLength: Int = 10,
): List<Prayer> {
    val day = now.date.plus(hijriOffset, DateTimeUnit.DAY)
    val timestamp = localToInstant(LocalDateTime(day, now.time), zone)

    val dayBegin = day.atStartOfDayIn(zone)
    val dayEnd = day.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone)

    // Add an hour to winter times while daylight saving is active.
    val adjDst = if (isDaylightSaving(zone, timestamp)) 1 else 0

    val month = day.month.ordinal + 1
    val dayOfMonth = day.day

    val calc = timetableCalc?.prayerTimes

    val result = ArrayList<Prayer>(6)

    for (prayerId in 0..5) {
        var prayerTime: Instant
        var prayerEndTime: Instant

        when {
            timetableMap != null -> {
                val monthData = timetableMap[month]
                    ?: error("timetableMap is missing month $month")
                val dayData = monthData[dayOfMonth]
                    ?: error("timetableMap is missing day $dayOfMonth in month $month")
                val hm = dayData[prayerId]

                prayerTime = wallTime(day, hm[0], hm[1], zone) + adjDst.hours

                prayerEndTime = if (prayerId == 5) {
                    dayEnd
                } else {
                    val next = dayData[prayerId + 1]
                    wallTime(day, next[0], next[1], zone) + adjDst.hours
                }
            }

            timetableList != null -> {
                val monthRow = timetableList[month - 1]
                val dayRow = monthRow[dayOfMonth - 1]
                val offset = differences?.getOrNull(month - 1)?.getOrNull(prayerId) ?: 0

                prayerTime = dayEnd
                    .plus(-24L + adjDst, DateTimeUnit.HOUR)
                    .plus(dayRow[prayerId].toLong() + offset, DateTimeUnit.SECOND)

                prayerEndTime = if (prayerId == 5) {
                    dayEnd
                } else {
                    val nextOffset =
                        differences?.getOrNull(month - 1)?.getOrNull(prayerId + 1) ?: 0
                    dayEnd
                        .plus(-24L + adjDst, DateTimeUnit.HOUR)
                        .plus(dayRow[prayerId + 1].toLong() + nextOffset, DateTimeUnit.SECOND)
                }
            }

            calc != null -> {
                when (prayerId) {
                    0 -> {
                        prayerTime = calc.fajr
                        prayerEndTime = calc.sunrise
                    }

                    1 -> {
                        prayerTime = calc.sunrise
                        prayerEndTime = calc.dhuhr
                    }

                    2 -> {
                        prayerTime = calc.dhuhr
                        prayerEndTime = calc.asr
                    }

                    3 -> {
                        prayerTime = calc.asr
                        prayerEndTime = calc.maghrib
                    }

                    4 -> {
                        prayerTime = calc.maghrib
                        prayerEndTime = calc.isha
                    }

                    else -> {
                        prayerTime = calc.isha
                        prayerEndTime = dayEnd
                    }
                }
            }

            else -> error("No timetable source: pass timetableMap, timetableList or timetableCalc")
        }

        val jamaahOffsetMinutes = jamaahOffsets[prayerId][0] * 60 + jamaahOffsets[prayerId][1]
        val method = jamaahMethods.getOrElse(prayerId) { "" }

        var jamaahTime: Instant = when {
            !jamaahPerPrayer.getOrElse(prayerId) { false } -> prayerTime
            method == "afterthis" -> prayerTime + jamaahOffsetMinutes.minutes
            method == "fixed" -> wallTime(
                prayerTime.toLocalDateTime(zone).date,
                jamaahOffsets[prayerId][0],
                jamaahOffsets[prayerId][1],
                zone,
            )

            else -> prayerTime
        }

        // The jamaah time is never before the adhan time.
        if (jamaahTime < prayerTime) prayerTime = jamaahTime

        // Joined prayers: Isha follows Maghrib's jamaah, Asr follows Dhuhr's.
        if (joinMaghrib && prayerId == 5) {
            val joined = result[4].jamaahTime + prayerLength.minutes
            prayerTime = joined
            jamaahTime = joined
        }
        if (joinDhuhr && prayerId == 3) {
            val joined = result[2].jamaahTime + prayerLength.minutes
            prayerTime = joined
            jamaahTime = joined
        }

        val isJamaahPending = jamaahOn && timestamp > prayerTime && timestamp < jamaahTime

        var isCurrent = false
        // Isha is current between midnight and Fajr.
        if (prayerId == 5 && timestamp > dayBegin && timestamp <= result[0].prayerTime) {
            isCurrent = true
        }
        if ((timestamp > prayerTime && timestamp < prayerEndTime) ||
            isJamaahPending ||
            timestamp == prayerEndTime
        ) {
            isCurrent = true
        }

        result.add(
            Prayer(
                id = prayerId,
                name = PRAYER_NAMES[prayerId],
                prayerTime = prayerTime,
                jamaahTime = jamaahTime,
                endTime = prayerEndTime,
                diff = prayerTime - timestamp,
                isCurrent = isCurrent,
                isNext = false,
                isJamaahPending = isJamaahPending,
            ),
        )
    }

    // The next prayer is the one after the current one (or the one whose
    // jamaah is pending).
    val isNext = BooleanArray(6)
    for (prayer in result) {
        val nextId = if (prayer.id != 5) prayer.id + 1 else 0
        if ((prayer.isCurrent && !prayer.isJamaahPending) || result[nextId].isJamaahPending) {
            isNext[nextId] = true
        }
    }

    return result.map { it.copy(isNext = isNext[it.id]) }
}

/** Builds a wall-clock instant, stepping the date when the hour is out of range. */
private fun wallTime(day: LocalDate, hour: Int, minute: Int, zone: TimeZone): Instant {
    var date = day
    var h = hour
    while (h >= 24) {
        h -= 24
        date = date.plus(1, DateTimeUnit.DAY)
    }
    while (h < 0) {
        h += 24
        date = date.minus(1, DateTimeUnit.DAY)
    }
    return localToInstant(LocalDateTime(date, LocalTime(h, minute, 0)), zone)
}
