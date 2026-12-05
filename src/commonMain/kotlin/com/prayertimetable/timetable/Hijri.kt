package com.prayertimetable.timetable

import com.prayertimetable.timetable.internal.UMM_AL_QURA_MONTH_STARTS
import kotlinx.datetime.LocalDate
import kotlin.math.floor

/** A Hijri date with the length of its month, in the Umm al-Qura calendar. */
public data class HijriDate(
    public val year: Int,
    public val month: Int,
    public val day: Int,
    public val lengthOfMonth: Int,
)

/**
 * Gregorian ↔ Hijri conversion using the Umm al-Qura tables.
 *
 * A straight port of the Dart `hijri` package (`HijriCalendar`) that
 * `prayer_timetable_dart` depends on, so the Hijri dates match the reference.
 * Supported range: 1356 AH (14 March 1937) – 1500 AH (16 November 2077).
 */
public object HijriCalendar {

    private val MONTH_STARTS: IntArray = UMM_AL_QURA_MONTH_STARTS

    private val MONTH_NAMES_ENGLISH: List<String> = listOf(
        "Muharram",
        "Safar",
        "Rabi' al-awwal",
        "Rabi' al-thani",
        "Jumada al-awwal",
        "Jumada al-thani",
        "Rajab",
        "Sha'ban",
        "Ramadan",
        "Shawwal",
        "Dhu al-Qi'dah",
        "Dhu al-Hijjah",
    )

    private val MONTH_NAMES_ARABIC: List<String> = listOf(
        "محرم",
        "صفر",
        "ربيع الأول",
        "ربيع الثاني",
        "جمادى الأولى",
        "جمادى الثانية",
        "رجب",
        "شعبان",
        "رمضان",
        "شوال",
        "ذو القعدة",
        "ذو الحجة",
    )

    /** Converts a Gregorian [date] to its Umm al-Qura Hijri date. */
    public fun fromGregorian(date: LocalDate): HijriDate =
        fromGregorian(date.year, date.month.ordinal + 1, date.day)

    /** Converts a Gregorian calendar date to its Umm al-Qura Hijri date. */
    public fun fromGregorian(year: Int, month: Int, day: Int): HijriDate {
        var m = month
        var y = year

        // Regard March as the first month of the year to simplify leap-day corrections.
        if (m < 3) {
            y -= 1
            m += 12
        }

        // Offset between the Julian and Gregorian calendars.
        val a0 = floor(y / 100.0).toInt()
        val jgc = a0 - floor(a0 / 4.0).toInt() - 2

        // Chronological Julian Day Number.
        val cjdn = floor(365.25 * (y + 4716)).toInt() +
            floor(30.6001 * (m + 1)).toInt() +
            day - jgc - 1524

        val mcjdn = cjdn - 2400000

        var i = 0
        while (i < MONTH_STARTS.size && index(i) <= mcjdn) i++

        val iln = i + 16260
        val ii = floor((iln - 1) / 12.0).toInt()
        val hYear = ii + 1
        val hMonth = iln - 12 * ii
        val hDay = mcjdn - index(i - 1) + 1
        val monthLength = index(i) - index(i - 1)

        return HijriDate(hYear, hMonth, hDay, monthLength)
    }

    /** Converts a Hijri date to its Gregorian [LocalDate]. */
    public fun toGregorian(year: Int, month: Int, day: Int): LocalDate {
        val iln = ((year - 1) * 12) + 1 + (month - 1)
        val i = iln - 16260
        val mcjdn = day + index(i - 1) - 1
        val cjdn = mcjdn + 2400000
        return julianToGregorian(cjdn)
    }

    /**
     * Number of days in a Hijri month (29 or 30).
     *
     * `adhan_dart`/`prayer_timetable_dart` returned the length of *today's*
     * Hijri month here (the field was never recomputed after changing the
     * year/month); this looks the month up in the table instead.
     */
    public fun monthLength(year: Int, month: Int): Int {
        val i = iln(year, month) - 16260
        return index(i) - index(i - 1)
    }

    /** English month name (`1..12`), empty when out of range. */
    public fun monthNameEnglish(month: Int): String =
        MONTH_NAMES_ENGLISH.getOrNull(month - 1) ?: ""

    /** Arabic month name (`1..12`), empty when out of range. */
    public fun monthNameArabic(month: Int): String =
        MONTH_NAMES_ARABIC.getOrNull(month - 1) ?: ""

    /** `1446-09-26` style formatting. */
    public fun format(date: HijriDate): String =
        "${date.year}-${two(date.month)}-${two(date.day)}"

    private fun two(value: Int): String = value.toString().padStart(2, '0')

    private fun iln(year: Int, month: Int): Int = ((year - 1) * 12) + 1 + (month - 1)

    private fun index(i: Int): Int {
        if (i < 0 || i >= MONTH_STARTS.size) {
            error("Valid date should be between 1356 AH (14 March 1937 CE) to 1500 AH (16 November 2077 CE)")
        }
        return MONTH_STARTS[i]
    }

    private fun julianToGregorian(julianDate: Int): LocalDate {
        // Source: http://keith-wood.name/calendars.html
        var z = floor(julianDate + 0.5).toInt()
        var a = floor((z - 1867216.25) / 36524.25).toInt()
        a = z + 1 + a - floor(a / 4.0).toInt()
        val b = a + 1524
        val c = floor((b - 122.1) / 365.25).toInt()
        val d = floor(365.25 * c).toInt()
        val e = floor((b - d) / 30.6001).toInt()
        val day = b - d - floor(e * 30.6001).toInt()
        val month = e - if (e > 13.5) 13 else 1
        var year = c - if (month > 2.5) 4716 else 4715
        if (year <= 0) year -= 1
        return LocalDate(year, month, day)
    }
}
