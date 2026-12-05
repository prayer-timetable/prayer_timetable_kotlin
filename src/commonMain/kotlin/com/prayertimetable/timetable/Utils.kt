package com.prayertimetable.timetable

import com.prayertimetable.adhan.Coordinates
import com.prayertimetable.adhan.Qibla
import com.prayertimetable.timetable.internal.minutesBetween
import com.prayertimetable.timetable.internal.round2Decimals
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toLocalDateTime
import kotlin.math.floor
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Analysis of "now" against a day of prayers: which prayer is current, which is
 * next, how long until it, the sunnah night times, the qibla and the Hijri date.
 *
 * Constructed by [PrayerTimetable]; can also be used directly.
 *
 * @param time the instant being analysed.
 * @param zone the timetable's time zone (used for the Hijri date and offset).
 * @param now the wall clock used to choose the "before dawn" branch for the
 *   sunnah times. `adhan_dart` reads its `time` field here, which is still
 *   "now" while the constructor runs; this reproduces that, and lets tests
 *   pin it.
 */
public class Utils(
    public val time: Instant,
    prayersCurrent: List<Prayer>,
    prayersNext: List<Prayer>,
    prayersPrevious: List<Prayer>,
    jamaahOn: Boolean? = false,
    lat: Double = 0.0,
    lng: Double = 0.0,
    jamaahPerPrayer: List<Boolean>? = null,
    zone: TimeZone = TimeZone.UTC,
    now: Instant = Clock.System.now(),
) {

    /** Start of the current prayer. */
    public var current: Instant = time
        private set

    /** Start of the next prayer. */
    public var next: Instant = time
        private set

    /** Start of the previous prayer. */
    public var previous: Instant = time
        private set

    /** Id (0–5) of the current prayer. */
    public var currentId: Int = 1
        private set

    /** Id (0–5) of the previous prayer. */
    public var previousId: Int = 0
        private set

    /** Id (0–5) of the next prayer. */
    public var nextId: Int = 2
        private set

    /** Whether the jamaah of the current prayer has not started yet. */
    public var isJamaahPending: Boolean = false
        private set

    /** Whether "now" is after tonight's Isha (so the next day is the focus). */
    public var isAfterIsha: Boolean = false
        private set

    /** Islamic midnight (halfway between sunset and dawn). */
    public var midnight: Instant = time
        private set

    /** Last third of the night (Tahajjud). */
    public var lastThird: Instant = time
        private set

    /** Time until [next]. */
    public var countDown: Duration = Duration.ZERO
        private set

    /** Time since [current] started. */
    public var countUp: Duration = Duration.ZERO
        private set

    /** Percentage of the current period elapsed (0–100). */
    public var percentage: Double = 0.0
        private set

    /** Qibla direction in degrees from true north. */
    public var qibla: Double = 0.0
        private set

    /** Hijri date as `[year, month, day]`. */
    public var hijri: List<Int> = emptyList()
        private set

    /** Hijri date with the month length. */
    public var hijriDate: HijriDate? = null
        private set

    /** `year % 4 == 0` — kept from the Dart library. */
    public var isLeap: Boolean = false
        private set

    /** UTC offset in hours for the analysed date. */
    public val utcOffsetHours: Int

    init {
        var tempCurrent = current
        var tempNext = next
        var tempPrevious = previous
        var tempCurrentId = currentId
        var tempIsAfterIsha = false
        var tempJamaahPending = false

        if (jamaahOn == false) {
            when {
                // midnight – fajr
                time < prayersCurrent[0].prayerTime -> {
                    tempPrevious = prayersPrevious[4].prayerTime
                    tempCurrent = prayersPrevious[5].prayerTime
                    tempNext = prayersCurrent[0].prayerTime
                    tempCurrentId = 5
                }
                // fajr – sunrise
                time < prayersCurrent[1].prayerTime -> {
                    tempPrevious = prayersPrevious[5].prayerTime
                    tempCurrent = prayersCurrent[0].prayerTime
                    tempNext = prayersCurrent[1].prayerTime
                    tempCurrentId = 0
                }
                // sunrise – dhuhr
                time < prayersCurrent[2].prayerTime -> {
                    tempPrevious = prayersCurrent[0].prayerTime
                    tempCurrent = prayersCurrent[1].prayerTime
                    tempNext = prayersCurrent[2].prayerTime
                    tempCurrentId = 1
                }
                // dhuhr – asr
                time < prayersCurrent[3].prayerTime -> {
                    tempPrevious = prayersCurrent[1].prayerTime
                    tempCurrent = prayersCurrent[2].prayerTime
                    tempNext = prayersCurrent[3].prayerTime
                    tempCurrentId = 2
                }
                // asr – maghrib
                time < prayersCurrent[4].prayerTime -> {
                    tempPrevious = prayersCurrent[2].prayerTime
                    tempCurrent = prayersCurrent[3].prayerTime
                    tempNext = prayersCurrent[4].prayerTime
                    tempCurrentId = 3
                }
                // maghrib – isha
                time < prayersCurrent[5].prayerTime -> {
                    tempPrevious = prayersCurrent[3].prayerTime
                    tempCurrent = prayersCurrent[4].prayerTime
                    tempNext = prayersCurrent[5].prayerTime
                    tempCurrentId = 4
                }
                // isha – midnight
                else -> {
                    tempPrevious = prayersCurrent[4].prayerTime
                    tempCurrent = prayersCurrent[5].prayerTime
                    tempNext = prayersNext[0].prayerTime
                    tempCurrentId = 5
                    tempIsAfterIsha = true
                }
            }
        }

        if (jamaahOn == true) {
            val perPrayer = jamaahPerPrayer ?: DEFAULT_JAMAAH_PER_PRAYER_ON

            fun jamaah(index: Int): Instant =
                if (perPrayer.getOrElse(index) { false }) {
                    prayersCurrent[index].jamaahTime
                } else {
                    prayersCurrent[index].prayerTime
                }

            fun jamaahPrevious(index: Int): Instant =
                if (perPrayer.getOrElse(index) { false }) {
                    prayersPrevious[index].jamaahTime
                } else {
                    prayersPrevious[index].prayerTime
                }

            when {
                // midnight – fajr
                time < prayersCurrent[0].prayerTime -> {
                    tempPrevious = prayersPrevious[4].prayerTime
                    tempCurrent = jamaahPrevious(5)
                    tempNext = prayersCurrent[0].prayerTime
                    tempCurrentId = 5
                }
                // fajr – fajr jamaah
                time < prayersCurrent[0].jamaahTime -> {
                    tempPrevious = prayersPrevious[5].prayerTime
                    tempCurrent = prayersCurrent[0].prayerTime
                    tempNext = if (perPrayer.getOrElse(0) { false }) {
                        prayersCurrent[0].jamaahTime
                    } else {
                        prayersCurrent[1].prayerTime
                    }
                    tempCurrentId = 0
                    tempJamaahPending = perPrayer.getOrElse(0) { false }
                }
                // fajr jamaah – sunrise
                time < prayersCurrent[1].prayerTime -> {
                    tempPrevious = prayersPrevious[5].prayerTime
                    tempCurrent = jamaah(0)
                    tempNext = prayersCurrent[1].prayerTime
                    tempCurrentId = 0
                }
                // sunrise – dhuhr
                time < prayersCurrent[2].prayerTime -> {
                    tempPrevious = prayersCurrent[0].prayerTime
                    tempCurrent = prayersCurrent[1].prayerTime
                    tempNext = prayersCurrent[2].prayerTime
                    tempCurrentId = 1
                }
                // dhuhr – dhuhr jamaah
                time < prayersCurrent[2].jamaahTime -> {
                    tempPrevious = prayersCurrent[1].prayerTime
                    tempCurrent = prayersCurrent[2].prayerTime
                    tempNext = if (perPrayer.getOrElse(2) { false }) {
                        prayersCurrent[2].jamaahTime
                    } else {
                        prayersCurrent[3].prayerTime
                    }
                    tempCurrentId = 2
                    tempJamaahPending = perPrayer.getOrElse(2) { false }
                }
                // dhuhr jamaah – asr
                time < prayersCurrent[3].prayerTime -> {
                    tempPrevious = prayersCurrent[1].prayerTime
                    tempCurrent = jamaah(2)
                    tempNext = prayersCurrent[3].prayerTime
                    tempCurrentId = 2
                }
                // asr – asr jamaah
                time < prayersCurrent[3].jamaahTime -> {
                    tempPrevious = prayersCurrent[2].prayerTime
                    tempCurrent = prayersCurrent[3].prayerTime
                    tempNext = if (perPrayer.getOrElse(3) { false }) {
                        prayersCurrent[3].jamaahTime
                    } else {
                        prayersCurrent[4].prayerTime
                    }
                    tempCurrentId = 3
                    tempJamaahPending = perPrayer.getOrElse(3) { false }
                }
                // asr jamaah – maghrib
                time < prayersCurrent[4].prayerTime -> {
                    tempPrevious = prayersCurrent[2].prayerTime
                    tempCurrent = jamaah(3)
                    tempNext = prayersCurrent[4].prayerTime
                    tempCurrentId = 3
                }
                // maghrib – maghrib jamaah
                time < prayersCurrent[4].jamaahTime -> {
                    tempPrevious = prayersCurrent[3].prayerTime
                    tempCurrent = prayersCurrent[4].prayerTime
                    tempNext = if (perPrayer.getOrElse(4) { false }) {
                        prayersCurrent[4].jamaahTime
                    } else {
                        prayersCurrent[5].prayerTime
                    }
                    tempCurrentId = 4
                    tempJamaahPending = perPrayer.getOrElse(4) { false }
                }
                // maghrib jamaah – isha
                time < prayersCurrent[5].prayerTime -> {
                    tempPrevious = prayersCurrent[3].prayerTime
                    tempCurrent = jamaah(4)
                    tempNext = prayersCurrent[5].prayerTime
                    tempCurrentId = 4
                }
                // isha – isha jamaah
                time < prayersCurrent[5].jamaahTime -> {
                    tempPrevious = prayersCurrent[4].prayerTime
                    tempCurrent = prayersCurrent[5].prayerTime
                    tempNext = if (perPrayer.getOrElse(5) { false }) {
                        prayersCurrent[5].jamaahTime
                    } else {
                        prayersNext[0].prayerTime
                    }
                    tempCurrentId = 5
                    tempJamaahPending = perPrayer.getOrElse(5) { false }
                }
                // isha jamaah – midnight
                else -> {
                    tempPrevious = prayersCurrent[4].prayerTime
                    tempCurrent = prayersCurrent[5].prayerTime
                    tempNext = prayersNext[0].prayerTime
                    tempCurrentId = 5
                    tempIsAfterIsha = true
                }
            }
        }

        nextId = if (tempCurrentId == 5) 0 else tempCurrentId + 1
        previousId = if (tempCurrentId == 0) 5 else tempCurrentId - 1

        // Sunnah times. The Dart library branches on its `time` field, which is
        // still "now" here; `now` reproduces that and stays testable.
        val dawnTomorrow = prayersNext[0].prayerTime
        val dawnToday = prayersCurrent[0].prayerTime
        val sunsetToday = prayersCurrent[4].prayerTime
        val sunsetYesterday = prayersPrevious[4].prayerTime

        val nightStart: Instant
        val nightEnd: Instant
        if (now < dawnToday) {
            nightStart = sunsetYesterday
            nightEnd = dawnToday
        } else {
            nightStart = sunsetToday
            nightEnd = dawnTomorrow
        }

        val nightMinutes = minutesBetween(nightStart, nightEnd)
        midnight = nightStart + floor(nightMinutes / 2.0).toLong().minutes
        lastThird = nightStart + floor(nightMinutes * 2.0 / 3.0).toLong().minutes

        current = tempCurrent
        next = tempNext
        previous = tempPrevious
        currentId = tempCurrentId
        isAfterIsha = tempIsAfterIsha
        isJamaahPending = tempJamaahPending

        countDown = tempNext - time
        countUp = time - tempCurrent

        val totalSeconds = countDown.inWholeSeconds + countUp.inWholeSeconds
        percentage = if (totalSeconds == 0L) {
            0.0
        } else {
            round2Decimals(100.0 * countUp.inWholeSeconds / totalSeconds)
        }

        qibla = Qibla.qibla(Coordinates(lat, lng))

        val localDate = time.toLocalDateTime(zone).date
        val converted = HijriCalendar.fromGregorian(localDate)
        hijriDate = converted
        hijri = listOf(converted.year, converted.month, converted.day)
        isLeap = localDate.year % 4 == 0

        utcOffsetHours = zone.offsetAt(localDate.atStartOfDayIn(zone)).totalSeconds / 3600
    }

    public companion object {

        /** Converts a Hijri date to its Gregorian [LocalDate]. */
        public fun hijriToGregorian(hijriYear: Int, hijriMonth: Int, hijriDay: Int): LocalDate =
            HijriCalendar.toGregorian(hijriYear, hijriMonth, hijriDay)

        /** Converts a Gregorian date to its Hijri date. */
        public fun gregorianToHijri(date: LocalDate): HijriDate =
            HijriCalendar.fromGregorian(date)

        /** First day of a Hijri month. */
        public fun getHijriMonthStart(hijriYear: Int, hijriMonth: Int): LocalDate =
            HijriCalendar.toGregorian(hijriYear, hijriMonth, 1)

        /** Last day of a Hijri month. */
        public fun getHijriMonthEnd(hijriYear: Int, hijriMonth: Int): LocalDate =
            HijriCalendar.toGregorian(
                hijriYear,
                hijriMonth,
                HijriCalendar.monthLength(hijriYear, hijriMonth),
            )

        /** Number of days in a Hijri month. */
        public fun getHijriMonthLength(hijriYear: Int, hijriMonth: Int): Int =
            HijriCalendar.monthLength(hijriYear, hijriMonth)

        /** First day of a Hijri year. */
        public fun getHijriYearStart(hijriYear: Int): LocalDate =
            HijriCalendar.toGregorian(hijriYear, 1, 1)

        /** Last day of a Hijri year. */
        public fun getHijriYearEnd(hijriYear: Int): LocalDate =
            HijriCalendar.toGregorian(hijriYear, 12, HijriCalendar.monthLength(hijriYear, 12))

        /** `1446-09-26` style formatting. */
        public fun formatHijriDate(hijriYear: Int, hijriMonth: Int, hijriDay: Int): String =
            HijriCalendar.format(HijriDate(hijriYear, hijriMonth, hijriDay, 0))

        /** Arabic month name. */
        public fun getHijriMonthNameArabic(hijriMonth: Int): String =
            HijriCalendar.monthNameArabic(hijriMonth)

        /** English month name. */
        public fun getHijriMonthNameEnglish(hijriMonth: Int): String =
            HijriCalendar.monthNameEnglish(hijriMonth)
    }
}
