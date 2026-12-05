package com.prayertimetable.timetable.internal

import com.prayertimetable.timetable.DEFAULT_JAMAAH_METHODS
import com.prayertimetable.timetable.DEFAULT_JAMAAH_OFFSETS
import com.prayertimetable.timetable.DEFAULT_JAMAAH_PER_PRAYER_OFF
import com.prayertimetable.timetable.HijriCalendar
import com.prayertimetable.timetable.MonthlyDifferences
import com.prayertimetable.timetable.Prayer
import com.prayertimetable.timetable.TimetableCalc
import com.prayertimetable.timetable.TimetableList
import com.prayertimetable.timetable.TimetableMap
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** One day of prayers for every day of a Gregorian month. */
internal fun monthGen(
    year: Int,
    month: Int,
    timezone: String,
    timetable: TimetableMap? = null,
    list: TimetableList? = null,
    differences: MonthlyDifferences? = null,
    calc: TimetableCalc? = null,
    hijriOffset: Int = 0,
    jamaahOn: Boolean = false,
    jamaahMethods: List<String> = DEFAULT_JAMAAH_METHODS,
    jamaahOffsets: List<List<Int>> = DEFAULT_JAMAAH_OFFSETS,
    joinDhuhr: Boolean = false,
    joinMaghrib: Boolean = false,
    jamaahPerPrayer: List<Boolean> = DEFAULT_JAMAAH_PER_PRAYER_OFF,
    prayerLength: Int = 10,
): List<List<Prayer>> {
    val zone = TimeZone.of(timezone)
    val firstDay = LocalDate(year, month, 1)
    val daysInMonth = firstDay.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY).day

    return (0 until daysInMonth).map { index ->
        generateDay(
            date = LocalDate.fromEpochDays(firstDay.toEpochDays() + index),
            zone = zone,
            timetable = timetable,
            list = list,
            differences = differences,
            calc = calc,
            hijriOffset = hijriOffset,
            jamaahOn = jamaahOn,
            jamaahMethods = jamaahMethods,
            jamaahOffsets = jamaahOffsets,
            jamaahPerPrayer = jamaahPerPrayer,
            joinDhuhr = joinDhuhr,
            joinMaghrib = joinMaghrib,
            prayerLength = prayerLength,
        )
    }
}

/** One day of prayers for every day of a Hijri month. */
internal fun monthHijriGen(
    hYear: Int,
    hMonth: Int,
    timezone: String,
    timetable: TimetableMap? = null,
    list: TimetableList? = null,
    differences: MonthlyDifferences? = null,
    calc: TimetableCalc? = null,
    hijriOffset: Int = 0,
    jamaahOn: Boolean = false,
    jamaahMethods: List<String> = DEFAULT_JAMAAH_METHODS,
    jamaahOffsets: List<List<Int>> = DEFAULT_JAMAAH_OFFSETS,
    joinDhuhr: Boolean = false,
    joinMaghrib: Boolean = false,
    jamaahPerPrayer: List<Boolean> = DEFAULT_JAMAAH_PER_PRAYER_OFF,
    prayerLength: Int = 10,
): List<List<Prayer>> {
    val zone = TimeZone.of(timezone)
    val daysInMonth = HijriCalendar.monthLength(hYear, hMonth)
    val firstDay = HijriCalendar.toGregorian(hYear, hMonth, 1)

    return (0 until daysInMonth).map { index ->
        generateDay(
            date = LocalDate.fromEpochDays(firstDay.toEpochDays() + index),
            zone = zone,
            timetable = timetable,
            list = list,
            differences = differences,
            calc = calc,
            hijriOffset = hijriOffset,
            jamaahOn = jamaahOn,
            jamaahMethods = jamaahMethods,
            jamaahOffsets = jamaahOffsets,
            jamaahPerPrayer = jamaahPerPrayer,
            joinDhuhr = joinDhuhr,
            joinMaghrib = joinMaghrib,
            prayerLength = prayerLength,
        )
    }
}

/**
 * One day at 03:00 local — after any midnight time change, like the Dart
 * `monthGen` / `monthHijriGen`.
 */
private fun generateDay(
    date: LocalDate,
    zone: TimeZone,
    timetable: TimetableMap?,
    list: TimetableList?,
    differences: MonthlyDifferences?,
    calc: TimetableCalc?,
    hijriOffset: Int,
    jamaahOn: Boolean,
    jamaahMethods: List<String>,
    jamaahOffsets: List<List<Int>>,
    jamaahPerPrayer: List<Boolean>,
    joinDhuhr: Boolean,
    joinMaghrib: Boolean,
    prayerLength: Int,
): List<Prayer> = prayersGen(
    now = LocalDateTime(date, LocalTime(3, 0, 0)),
    zone = zone,
    timetableMap = timetable,
    timetableList = list,
    differences = differences,
    timetableCalc = calc?.copyWith(date = date),
    hijriOffset = hijriOffset,
    jamaahOn = jamaahOn,
    jamaahMethods = jamaahMethods,
    jamaahOffsets = jamaahOffsets,
    jamaahPerPrayer = jamaahPerPrayer,
    joinDhuhr = joinDhuhr,
    joinMaghrib = joinMaghrib,
    prayerLength = prayerLength,
)
