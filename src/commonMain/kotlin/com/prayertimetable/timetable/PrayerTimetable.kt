package com.prayertimetable.timetable

import com.prayertimetable.timetable.internal.localToInstant
import com.prayertimetable.timetable.internal.monthGen
import com.prayertimetable.timetable.internal.monthHijriGen
import com.prayertimetable.timetable.internal.prayersGen
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus

/**
 * A day of prayers plus the analysis around it: yesterday's, today's and
 * tomorrow's times, and [Utils] for "now".
 *
 * Three sources, like `prayer_timetable_dart`:
 * - a pre-calculated [TimetableMap] (month → day → `[hour, minute]`),
 * - a [TimetableList] of seconds since midnight plus [MonthlyDifferences],
 * - a [TimetableCalc] for astronomical calculation via `adhan-kotlin`.
 *
 * ```kotlin
 * val timetable = PrayerTimetable.calc(
 *     timezone = "Europe/Dublin",
 *     now = LocalDateTime(2026, 12, 5, 14, 32, 45),
 *     timetableCalc = TimetableCalc(
 *         date = LocalDate(2026, 12, 5),
 *         timezone = "Europe/Dublin",
 *         lat = 53.3498, lng = -6.2603,
 *         precision = true, fajrAngle = 14.6,
 *     ),
 *     jamaahOn = true,
 * )
 * println(timetable.current[0].prayerTime)
 * println(timetable.utils.countDown)
 * ```
 *
 * @param now the local wall clock being analysed (date *and* time).
 */
public class PrayerTimetable(
    public val timezone: String,
    public val now: LocalDateTime,
    public val timetableMap: TimetableMap? = null,
    public val timetableList: TimetableList? = null,
    public val differences: MonthlyDifferences? = null,
    public val timetableCalc: TimetableCalc? = null,
    public val hijriOffset: Int = 0,
    public val jamaahOn: Boolean = false,
    public val jamaahMethods: List<String> = DEFAULT_JAMAAH_METHODS,
    public val jamaahOffsets: List<List<Int>> = DEFAULT_JAMAAH_OFFSETS,
    public val jamaahPerPrayer: List<Boolean>? = null,
    public val joinMaghrib: Boolean = false,
    public val joinDhuhr: Boolean = false,
    public val prayerLength: Int = 10,
    public val lat: Double = 0.0,
    public val lng: Double = 0.0,
    public val useTz: Boolean = true,
) {

    /** Today's six prayers. */
    public val current: List<Prayer>

    /** Tomorrow's six prayers. */
    public val next: List<Prayer>

    /** Yesterday's six prayers. */
    public val previous: List<Prayer>

    /** Live analysis of [now] against [current] / [next] / [previous]. */
    public val utils: Utils

    /** Which list the UI should show: tomorrow's after Isha, otherwise today's. */
    public val focus: List<Prayer>

    init {
        require(
            timetableMap != null || timetableList != null || timetableCalc != null,
        ) { "Pass timetableMap, timetableList or timetableCalc" }

        val zone = TimeZone.of(timezone)
        val time = localToInstant(now, zone)

        // adhan_dart: jamaah is all-off when disabled, and defaults to all-on
        // when enabled without an explicit per-prayer list.
        val perPrayer = if (!jamaahOn) {
            DEFAULT_JAMAAH_PER_PRAYER_OFF
        } else {
            jamaahPerPrayer ?: DEFAULT_JAMAAH_PER_PRAYER_ON
        }

        val nextDay = now.date.plus(1, DateTimeUnit.DAY)
        val previousDay = now.date.plus(-1, DateTimeUnit.DAY)

        val currentPrayers = prayersGen(
            now = now,
            zone = zone,
            timetableMap = timetableMap,
            timetableList = timetableList,
            differences = differences,
            timetableCalc = timetableCalc?.copyWith(date = now.date),
            hijriOffset = hijriOffset,
            jamaahOn = jamaahOn,
            jamaahMethods = jamaahMethods,
            jamaahOffsets = jamaahOffsets,
            jamaahPerPrayer = perPrayer,
            joinDhuhr = joinDhuhr,
            joinMaghrib = joinMaghrib,
            prayerLength = prayerLength,
        )

        val nextPrayers = prayersGen(
            now = nextDay.atTime(now.time),
            zone = zone,
            timetableMap = timetableMap,
            timetableList = timetableList,
            differences = differences,
            timetableCalc = timetableCalc?.copyWith(date = nextDay),
            hijriOffset = hijriOffset,
            jamaahOn = jamaahOn,
            jamaahMethods = jamaahMethods,
            jamaahOffsets = jamaahOffsets,
            jamaahPerPrayer = perPrayer,
            joinDhuhr = joinDhuhr,
            joinMaghrib = joinMaghrib,
            prayerLength = prayerLength,
        )

        val previousPrayers = prayersGen(
            now = previousDay.atTime(now.time),
            zone = zone,
            timetableMap = timetableMap,
            timetableList = timetableList,
            differences = differences,
            timetableCalc = timetableCalc?.copyWith(date = previousDay),
            hijriOffset = hijriOffset,
            jamaahOn = jamaahOn,
            jamaahMethods = jamaahMethods,
            jamaahOffsets = jamaahOffsets,
            jamaahPerPrayer = perPrayer,
            joinDhuhr = joinDhuhr,
            joinMaghrib = joinMaghrib,
            prayerLength = prayerLength,
        )

        val analysis = Utils(
            time = time,
            prayersCurrent = currentPrayers,
            prayersNext = nextPrayers,
            prayersPrevious = previousPrayers,
            jamaahOn = jamaahOn,
            lat = lat,
            lng = lng,
            jamaahPerPrayer = perPrayer,
            zone = zone,
        )

        current = currentPrayers
        previous = previousPrayers
        utils = analysis

        // After Isha the UI moves on to tomorrow, where Fajr is the next prayer.
        next = if (analysis.isAfterIsha) {
            nextPrayers.map { prayer ->
                when (prayer.id) {
                    5 -> prayer.copy(isNext = false)
                    0 -> prayer.copy(isNext = true)
                    else -> prayer
                }
            }
        } else {
            nextPrayers
        }

        focus = if (analysis.isAfterIsha) next else current
    }

    public companion object {

        /** Timetable from a pre-calculated map. */
        public fun map(
            timezone: String,
            now: LocalDateTime,
            timetableMap: TimetableMap,
            hijriOffset: Int = 0,
            jamaahOn: Boolean = false,
            jamaahMethods: List<String>? = null,
            jamaahOffsets: List<List<Int>>? = null,
            jamaahPerPrayer: List<Boolean>? = null,
            joinMaghrib: Boolean = false,
            joinDhuhr: Boolean = false,
            prayerLength: Int = 10,
            lat: Double = 0.0,
            lng: Double = 0.0,
            useTz: Boolean = true,
        ): PrayerTimetable = PrayerTimetable(
            timezone = timezone,
            now = now,
            timetableMap = timetableMap,
            hijriOffset = hijriOffset,
            jamaahOn = jamaahOn,
            jamaahMethods = jamaahMethods ?: DEFAULT_JAMAAH_METHODS,
            jamaahOffsets = jamaahOffsets ?: DEFAULT_JAMAAH_OFFSETS,
            jamaahPerPrayer = jamaahPerPrayer,
            joinMaghrib = joinMaghrib,
            joinDhuhr = joinDhuhr,
            prayerLength = prayerLength,
            lat = lat,
            lng = lng,
            useTz = useTz,
        )

        /** Timetable from a seconds-since-midnight list (+ optional per-month differences). */
        public fun list(
            timezone: String,
            now: LocalDateTime,
            timetableList: TimetableList,
            differences: MonthlyDifferences? = null,
            hijriOffset: Int = 0,
            jamaahOn: Boolean = false,
            jamaahMethods: List<String>? = null,
            jamaahOffsets: List<List<Int>>? = null,
            jamaahPerPrayer: List<Boolean>? = null,
            joinMaghrib: Boolean = false,
            joinDhuhr: Boolean = false,
            prayerLength: Int = 10,
            lat: Double = 0.0,
            lng: Double = 0.0,
            useTz: Boolean = true,
        ): PrayerTimetable = PrayerTimetable(
            timezone = timezone,
            now = now,
            timetableList = timetableList,
            differences = differences,
            hijriOffset = hijriOffset,
            jamaahOn = jamaahOn,
            jamaahMethods = jamaahMethods ?: DEFAULT_JAMAAH_METHODS,
            jamaahOffsets = jamaahOffsets ?: DEFAULT_JAMAAH_OFFSETS,
            jamaahPerPrayer = jamaahPerPrayer,
            joinMaghrib = joinMaghrib,
            joinDhuhr = joinDhuhr,
            prayerLength = prayerLength,
            lat = lat,
            lng = lng,
            useTz = useTz,
        )

        /** Timetable from astronomical calculation. */
        public fun calc(
            timezone: String,
            now: LocalDateTime,
            timetableCalc: TimetableCalc,
            hijriOffset: Int = 0,
            jamaahOn: Boolean = false,
            jamaahMethods: List<String>? = null,
            jamaahOffsets: List<List<Int>>? = null,
            jamaahPerPrayer: List<Boolean>? = null,
            joinMaghrib: Boolean = false,
            joinDhuhr: Boolean = false,
            prayerLength: Int = 10,
            lat: Double = 0.0,
            lng: Double = 0.0,
            useTz: Boolean = true,
        ): PrayerTimetable = PrayerTimetable(
            timezone = timezone,
            now = now,
            timetableCalc = timetableCalc,
            hijriOffset = hijriOffset,
            jamaahOn = jamaahOn,
            jamaahMethods = jamaahMethods ?: DEFAULT_JAMAAH_METHODS,
            jamaahOffsets = jamaahOffsets ?: DEFAULT_JAMAAH_OFFSETS,
            jamaahPerPrayer = jamaahPerPrayer,
            joinMaghrib = joinMaghrib,
            joinDhuhr = joinDhuhr,
            prayerLength = prayerLength,
            lat = lat,
            lng = lng,
            useTz = useTz,
        )

        /** Every day of a Gregorian month. */
        public fun monthTable(
            year: Int,
            month: Int,
            timezone: String,
            timetable: TimetableMap? = null,
            list: TimetableList? = null,
            differences: MonthlyDifferences? = null,
            calc: TimetableCalc? = null,
            hijriOffset: Int = 0,
            jamaahOn: Boolean = false,
            jamaahMethods: List<String>? = null,
            jamaahOffsets: List<List<Int>>? = null,
            jamaahPerPrayer: List<Boolean> = DEFAULT_JAMAAH_PER_PRAYER_OFF,
            joinDhuhr: Boolean = false,
            joinMaghrib: Boolean = false,
            prayerLength: Int = 10,
        ): List<List<Prayer>> = monthGen(
            year = year,
            month = month,
            timezone = timezone,
            timetable = timetable,
            list = list,
            differences = differences,
            calc = calc,
            hijriOffset = hijriOffset,
            jamaahOn = jamaahOn,
            jamaahMethods = jamaahMethods ?: DEFAULT_JAMAAH_METHODS,
            jamaahOffsets = jamaahOffsets ?: DEFAULT_JAMAAH_OFFSETS,
            joinDhuhr = joinDhuhr,
            joinMaghrib = joinMaghrib,
            jamaahPerPrayer = jamaahPerPrayer,
            prayerLength = prayerLength,
        )

        /** Every day of a Hijri month. */
        public fun monthHijriTable(
            hYear: Int,
            hMonth: Int,
            timezone: String,
            timetable: TimetableMap? = null,
            list: TimetableList? = null,
            differences: MonthlyDifferences? = null,
            calc: TimetableCalc? = null,
            hijriOffset: Int = 0,
            jamaahOn: Boolean = false,
            jamaahMethods: List<String>? = null,
            jamaahOffsets: List<List<Int>>? = null,
            jamaahPerPrayer: List<Boolean> = DEFAULT_JAMAAH_PER_PRAYER_OFF,
            joinDhuhr: Boolean = false,
            joinMaghrib: Boolean = false,
            prayerLength: Int = 10,
        ): List<List<Prayer>> = monthHijriGen(
            hYear = hYear,
            hMonth = hMonth,
            timezone = timezone,
            timetable = timetable,
            list = list,
            differences = differences,
            calc = calc,
            hijriOffset = hijriOffset,
            jamaahOn = jamaahOn,
            jamaahMethods = jamaahMethods ?: DEFAULT_JAMAAH_METHODS,
            jamaahOffsets = jamaahOffsets ?: DEFAULT_JAMAAH_OFFSETS,
            joinDhuhr = joinDhuhr,
            joinMaghrib = joinMaghrib,
            jamaahPerPrayer = jamaahPerPrayer,
            prayerLength = prayerLength,
        )
    }
}
