package com.prayertimetable.timetable

import com.prayertimetable.adhan.HighLatitudeRule
import com.prayertimetable.adhan.Madhab
import com.prayertimetable.adhan.Prayer as AdhanPrayer
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Platform-independent behaviour of the timetable rules, using UTC and
 * synthetic tables so the expectations hold on every target.
 */
class TimetableRulesTest {

    private val zone = TimeZone.UTC
    private val day = LocalDate(2015, 1, 15)

    /** A map table with the same times every day: 05, 07, 12, 15, 17, 19. */
    private fun fixedMap(): TimetableMap {
        val times = listOf(
            listOf(5, 0),
            listOf(7, 0),
            listOf(12, 0),
            listOf(15, 0),
            listOf(17, 0),
            listOf(19, 0),
        )
        val days = (1..31).associateWith { times }
        return (1..12).associateWith { days }
    }

    /** The same times as seconds since midnight. */
    private fun fixedList(): TimetableList =
        (1..12).map {
            (1..31).map {
                listOf(5, 7, 12, 15, 17, 19).map { hour -> hour * 3600 }
            }
        }

    private fun timetable(
        now: LocalDateTime,
        jamaahOn: Boolean = false,
        jamaahPerPrayer: List<Boolean>? = null,
        jamaahMethods: List<String>? = null,
        jamaahOffsets: List<List<Int>>? = null,
        joinDhuhr: Boolean = false,
        joinMaghrib: Boolean = false,
    ): PrayerTimetable = PrayerTimetable.map(
        timezone = "UTC",
        now = now,
        timetableMap = fixedMap(),
        jamaahOn = jamaahOn,
        jamaahPerPrayer = jamaahPerPrayer,
        jamaahMethods = jamaahMethods,
        jamaahOffsets = jamaahOffsets,
        joinDhuhr = joinDhuhr,
        joinMaghrib = joinMaghrib,
    )

    private fun at(hour: Int, minute: Int = 0): Instant =
        LocalDateTime(day, kotlinx.datetime.LocalTime(hour, minute)).toInstant(zone)

    @Test
    fun mapSourceUsesTheTableTimes() {
        val timetable = timetable(LocalDateTime(2015, 1, 15, 13, 30))

        assertEquals(at(5), timetable.current[0].prayerTime)
        assertEquals(at(7), timetable.current[1].prayerTime)
        assertEquals(at(12), timetable.current[2].prayerTime)
        assertEquals(at(15), timetable.current[3].prayerTime)
        assertEquals(at(17), timetable.current[4].prayerTime)
        assertEquals(at(19), timetable.current[5].prayerTime)

        // Period endings follow the next prayer; Isha ends at midnight.
        assertEquals(at(7), timetable.current[0].endTime)
        assertEquals(at(19), timetable.current[4].endTime)
        assertEquals(LocalDateTime(2015, 1, 16, 0, 0).toInstant(zone), timetable.current[5].endTime)
    }

    @Test
    fun listSourceMatchesTheSameTable() {
        val timetable = PrayerTimetable.list(
            timezone = "UTC",
            now = LocalDateTime(2015, 1, 15, 13, 30),
            timetableList = fixedList(),
        )

        for (id in 0..5) {
            assertEquals(
                timetable.current[id].prayerTime,
                PrayerTimetable.map(
                    timezone = "UTC",
                    now = LocalDateTime(2015, 1, 15, 13, 30),
                    timetableMap = fixedMap(),
                ).current[id].prayerTime,
                "prayer $id",
            )
        }
    }

    @Test
    fun currentAndNextFollowTheClock() {
        val timetable = timetable(LocalDateTime(2015, 1, 15, 13, 30))

        assertEquals(2, timetable.utils.currentId)
        assertEquals(3, timetable.utils.nextId)
        assertEquals(1, timetable.utils.previousId)
        assertFalse(timetable.utils.isAfterIsha)
        assertTrue(timetable.current[2].isCurrent)
        assertTrue(timetable.current[3].isNext)
        assertEquals(90.minutes, timetable.utils.countDown)
        assertEquals(90.minutes, timetable.utils.countUp)
        assertEquals(50.0, timetable.utils.percentage)
    }

    @Test
    fun afterIshaMovesFocusToTomorrow() {
        val timetable = timetable(LocalDateTime(2015, 1, 15, 22, 0))

        assertTrue(timetable.utils.isAfterIsha)
        assertEquals(5, timetable.utils.currentId)
        assertEquals(0, timetable.utils.nextId)
        assertTrue(timetable.focus[0].isNext)
        assertFalse(timetable.focus[5].isNext)
        assertEquals(LocalDateTime(2015, 1, 16, 5, 0).toInstant(zone), timetable.next[0].prayerTime)
        assertEquals(timetable.next, timetable.focus)
    }

    @Test
    fun midnightIsIshaCurrent() {
        val timetable = timetable(LocalDateTime(2015, 1, 15, 0, 30))

        assertEquals(5, timetable.utils.currentId)
        assertTrue(timetable.current[5].isCurrent)
        // Yesterday's Isha is the current prayer up to Fajr.
        assertEquals(LocalDateTime(2015, 1, 14, 19, 0).toInstant(zone), timetable.utils.current)
    }

    @Test
    fun jamaahAfterthisAddsTheOffset() {
        val timetable = timetable(
            now = LocalDateTime(2015, 1, 15, 12, 5),
            jamaahOn = true,
            jamaahPerPrayer = listOf(false, false, true, true, true, true),
            jamaahMethods = listOf("afterthis", "", "afterthis", "afterthis", "afterthis", "afterthis"),
            jamaahOffsets = listOf(
                listOf(0, 0),
                listOf(0, 0),
                listOf(0, 15),
                listOf(0, 10),
                listOf(0, 5),
                listOf(0, 20),
            ),
        )

        assertEquals(at(12), timetable.current[2].prayerTime)
        assertEquals(at(12).plus(15.minutes), timetable.current[2].jamaahTime)
        assertTrue(timetable.current[2].isJamaahPending)
        assertTrue(timetable.current[2].isNext)
        assertTrue(timetable.utils.isJamaahPending)
        assertEquals(2, timetable.utils.currentId)
    }

    @Test
    fun jamaahFixedUsesAClockTime() {
        val timetable = timetable(
            now = LocalDateTime(2015, 1, 15, 6, 30),
            jamaahOn = true,
            jamaahPerPrayer = listOf(true, false, false, false, false, false),
            jamaahMethods = listOf("fixed", "", "afterthis", "afterthis", "afterthis", "afterthis"),
            jamaahOffsets = listOf(
                listOf(6, 30),
                listOf(0, 0),
                listOf(0, 0),
                listOf(0, 0),
                listOf(0, 0),
                listOf(0, 0),
            ),
        )

        assertEquals(at(5), timetable.current[0].prayerTime)
        assertEquals(at(6, 30), timetable.current[0].jamaahTime)
        // At 06:30 the jamaah has just started, so it is no longer pending.
        assertFalse(timetable.current[0].isJamaahPending)
        assertEquals(0, timetable.utils.currentId)
    }

    @Test
    fun jamaahBeforeAdhanPullsThePrayerTimeBack() {
        val timetable = timetable(
            now = LocalDateTime(2015, 1, 15, 5, 0),
            jamaahOn = true,
            jamaahPerPrayer = listOf(true, false, false, false, false, false),
            jamaahMethods = listOf("fixed", "", "afterthis", "afterthis", "afterthis", "afterthis"),
            jamaahOffsets = listOf(
                listOf(4, 45),
                listOf(0, 0),
                listOf(0, 0),
                listOf(0, 0),
                listOf(0, 0),
                listOf(0, 0),
            ),
        )

        assertEquals(at(4, 45), timetable.current[0].jamaahTime)
        assertEquals(at(4, 45), timetable.current[0].prayerTime)
    }

    @Test
    fun joinedPrayersFollowTheEarlierJamaah() {
        val timetable = timetable(
            now = LocalDateTime(2015, 1, 15, 19, 30),
            jamaahOn = true,
            jamaahPerPrayer = listOf(true, false, true, true, true, true),
            jamaahMethods = listOf("afterthis", "", "afterthis", "afterthis", "afterthis", "afterthis"),
            jamaahOffsets = listOf(
                listOf(0, 15),
                listOf(0, 0),
                listOf(0, 15),
                listOf(0, 10),
                listOf(0, 5),
                listOf(0, 15),
            ),
            joinDhuhr = true,
            joinMaghrib = true,
        )

        // Asr joins Dhuhr + prayerLength (10 min) after Dhuhr's jamaah.
        assertEquals(at(12).plus(25.minutes), timetable.current[3].prayerTime)
        assertEquals(timetable.current[3].prayerTime, timetable.current[3].jamaahTime)

        // Isha joins Maghrib + 10 min after Maghrib's jamaah.
        assertEquals(at(17).plus(15.minutes), timetable.current[5].prayerTime)
    }

    @Test
    fun islamicMidnightAndLastThird() {
        val timetable = timetable(LocalDateTime(2015, 1, 15, 13, 30))
        val utils = Utils(
            time = LocalDateTime(2015, 1, 15, 13, 30).toInstant(zone),
            prayersCurrent = timetable.current,
            prayersNext = timetable.next,
            prayersPrevious = timetable.previous,
            jamaahOn = false,
            zone = zone,
            now = LocalDateTime(2015, 1, 15, 13, 30).toInstant(zone),
        )

        // Maghrib 17:00 → next Fajr 05:00 is a 12 hour night.
        assertEquals(LocalDateTime(2015, 1, 15, 23, 0).toInstant(zone), utils.midnight)
        assertEquals(LocalDateTime(2015, 1, 16, 1, 0).toInstant(zone), utils.lastThird)
        assertEquals(0, utils.utcOffsetHours)
    }

    @Test
    fun hijriConversions() {
        val converted = HijriCalendar.fromGregorian(LocalDate(2025, 3, 26))
        assertEquals(1446, converted.year)
        assertEquals(9, converted.month)
        assertEquals(26, converted.day)
        assertEquals(29, converted.lengthOfMonth)

        assertEquals(LocalDate(2025, 3, 26), HijriCalendar.toGregorian(1446, 9, 26))
        assertEquals(29, HijriCalendar.monthLength(1446, 9))
        assertEquals("Ramadan", HijriCalendar.monthNameEnglish(9))
        assertEquals("رمضان", HijriCalendar.monthNameArabic(9))
        assertEquals("1446-09-26", HijriCalendar.format(converted))

        assertEquals(LocalDate(2025, 3, 1), Utils.getHijriMonthStart(1446, 9))
        assertEquals(LocalDate(2025, 3, 29), Utils.getHijriMonthEnd(1446, 9))
    }

    @Test
    fun timetableCalcDefaultsMatchTheDartLibrary() {
        val calc = TimetableCalc(
            date = day,
            timezone = "UTC",
            lat = 53.3498,
            lng = -6.2603,
            precision = true,
            fajrAngle = 14.6,
        )

        assertEquals(14.6, calc.ishaAngle ?: calc.fajrAngle)
        assertNull(calc.highLatitudeRule)
        assertNull(calc.madhab)
        assertTrue(calc.prayerTimes.fajr < calc.prayerTimes.sunrise)
    }

    @Test
    fun stringParsersMatchTheDartHelpers() {
        assertEquals(HighLatitudeRule.TWILIGHT_ANGLE, TimetableCalc.parseHighLatitudeRule("twilightAngle"))
        assertEquals(HighLatitudeRule.MIDDLE_OF_THE_NIGHT, TimetableCalc.parseHighLatitudeRule("MIDDLEOFTHENIGHT"))
        assertNull(TimetableCalc.parseHighLatitudeRule("nonsense"))
        assertEquals(Madhab.HANAFI, TimetableCalc.parseMadhab("Hanafi"))
        assertNull(TimetableCalc.parseMadhab(null))
        assertEquals(AdhanPrayer.DHUHR, TimetableCalc.parsePrayer("dhuhr"))
        assertNull(TimetableCalc.parsePrayer("asr2"))

        val adjustments = assertNotNull(TimetableCalc.parseAdjustments(mapOf("fajr" to 2, "dhuhr" to -1)))
        assertEquals(2, adjustments[AdhanPrayer.FAJR])
        assertEquals(-1, adjustments[AdhanPrayer.DHUHR])
        assertNull(TimetableCalc.parseAdjustments(emptyMap()))
    }

    @Test
    fun monthTableCoversEveryDayOfTheMonth() {
        val february = PrayerTimetable.monthTable(
            year = 2024,
            month = 2,
            timezone = "UTC",
            timetable = fixedMap(),
        )
        assertEquals(29, february.size, "2024 is a leap year")
        assertEquals(31, PrayerTimetable.monthTable(2015, 1, "UTC", timetable = fixedMap()).size)
        assertEquals(30, PrayerTimetable.monthTable(2015, 4, "UTC", timetable = fixedMap()).size)
    }

    @Test
    fun monthHijriTableCoversEveryDayOfTheHijriMonth() {
        val ramadan = PrayerTimetable.monthHijriTable(
            hYear = 1446,
            hMonth = 9,
            timezone = "UTC",
            timetable = fixedMap(),
        )
        assertEquals(29, ramadan.size)
        assertEquals(LocalDate(2025, 3, 1), ramadan.first()[0].prayerTime.toUtcDate())
        assertEquals(LocalDate(2025, 3, 29), ramadan.last()[0].prayerTime.toUtcDate())
    }

    private fun Instant.toUtcDate(): LocalDate = toLocalDateTimeUtc().date

    private fun Instant.toLocalDateTimeUtc(): LocalDateTime =
        this.toLocalDateTime(TimeZone.UTC)
}
