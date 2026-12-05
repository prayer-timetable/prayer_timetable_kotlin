package com.prayertimetable.timetable

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Hijri conversion parity with the Dart `hijri` package: every month of the
 * supported range (1356–1500 AH) plus Gregorian samples.
 */
class HijriGoldenTest {

    private fun resource(name: String): List<String> {
        val stream = javaClass.getResourceAsStream("/$name")
            ?: error("missing test resource $name")
        return stream.bufferedReader().readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
    }

    @Test
    fun everyHijriMonthMatchesTheDartTable() {
        val failures = mutableListOf<String>()
        var months = 0

        for (line in resource("hijri-golden.tsv")) {
            val f = line.split('\t')
            if (f[0] == "G") {
                val date = LocalDate.parse(f[1])
                val converted = HijriCalendar.fromGregorian(date)
                val actual = "${converted.year},${converted.month},${converted.day}"
                val wanted = "${f[2]},${f[3]},${f[4]}"
                if (wanted != actual) failures += "G ${f[1]}: dart=$wanted kotlin=$actual"
                if (f[5].toInt() != converted.lengthOfMonth) {
                    failures += "G ${f[1]} length: dart=${f[5]} kotlin=${converted.lengthOfMonth}"
                }
                continue
            }

            months++
            val year = f[0].toInt()
            val month = f[1].toInt()
            val length = f[2].toInt()
            val start = LocalDate.parse(f[3])
            val end = LocalDate.parse(f[4])

            if (HijriCalendar.monthLength(year, month) != length) {
                failures += "$year-$month length: dart=$length kotlin=${HijriCalendar.monthLength(year, month)}"
            }
            if (HijriCalendar.toGregorian(year, month, 1) != start) {
                failures += "$year-$month start: dart=$start kotlin=${HijriCalendar.toGregorian(year, month, 1)}"
            }
            if (HijriCalendar.toGregorian(year, month, length) != end) {
                failures += "$year-$month end: dart=$end kotlin=${HijriCalendar.toGregorian(year, month, length)}"
            }
        }

        assertEquals(1740, months, "expected every month of 1356–1500 AH")
        if (failures.isNotEmpty()) {
            throw AssertionError("${failures.size} hijri mismatches\n" + failures.take(20).joinToString("\n"))
        }
    }

    @Test
    fun utilsHijriHelpersUseTheTable() {
        // Table values from the Dart `hijri` package (the reference).
        assertEquals(LocalDate(2025, 3, 1), Utils.getHijriMonthStart(1446, 9))
        assertEquals(29, Utils.getHijriMonthLength(1446, 9))
        assertEquals(LocalDate(2025, 3, 29), Utils.getHijriMonthEnd(1446, 9))

        assertEquals(LocalDate(2025, 6, 26), Utils.getHijriYearStart(1447))
        assertEquals(29, Utils.getHijriMonthLength(1447, 12))
        assertEquals(LocalDate(2026, 6, 15), Utils.getHijriYearEnd(1447))
        assertEquals("1446-09-26", Utils.formatHijriDate(1446, 9, 26))
        assertEquals("Ramadan", Utils.getHijriMonthNameEnglish(9))
        assertEquals("رمضان", Utils.getHijriMonthNameArabic(9))

        val hijri = Utils.gregorianToHijri(LocalDate(2025, 3, 26))
        assertTrue(hijri.year == 1446 && hijri.month == 9, "got $hijri")
        assertEquals(LocalDate(2025, 3, 26), Utils.hijriToGregorian(1446, 9, 26))
    }
}
