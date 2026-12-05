package com.prayertimetable.timetable

import com.prayertimetable.adhan.CalculationMethod
import com.prayertimetable.adhan.CalculationParameters
import com.prayertimetable.adhan.Coordinates
import com.prayertimetable.adhan.HighLatitudeRule
import com.prayertimetable.adhan.Madhab
import com.prayertimetable.adhan.PrayerTimes
import kotlinx.datetime.LocalDate
import com.prayertimetable.adhan.Prayer as AdhanPrayer

private val ZERO_ADJUSTMENTS: Map<AdhanPrayer, Int> = mapOf(
    AdhanPrayer.FAJR to 0,
    AdhanPrayer.SUNRISE to 0,
    AdhanPrayer.DHUHR to 0,
    AdhanPrayer.ASR to 0,
    AdhanPrayer.MAGHRIB to 0,
    AdhanPrayer.ISHA to 0,
)

/**
 * Astronomical calculation source for a timetable.
 *
 * Wraps [PrayerTimes] with `adhan_dart`'s `TimetableCalc` semantics: the
 * Muslim World League method is used as a container and the angles, madhab and
 * high-latitude rule are taken from these parameters. `ishaAngle` defaults to
 * [fajrAngle]; the high-latitude rule defaults to
 * [HighLatitudeRule.TWILIGHT_ANGLE].
 *
 * ```kotlin
 * val calc = TimetableCalc(
 *     date = LocalDate(2026, 12, 5),
 *     timezone = "Europe/Dublin",
 *     lat = 53.3498,
 *     lng = -6.2603,
 *     precision = true,
 *     fajrAngle = 14.6,
 * )
 * ```
 */
public class TimetableCalc(
    public val date: LocalDate,
    public val timezone: String,
    public val lat: Double,
    public val lng: Double,
    public val precision: Boolean,
    public val fajrAngle: Double,
    public val ishaAngle: Double? = null,
    public val highLatitudeRule: HighLatitudeRule? = null,
    public val madhab: Madhab? = null,
    public val adjustments: Map<AdhanPrayer, Int>? = null,
    public val methodAdjustments: Map<AdhanPrayer, Int>? = null,
) {

    /** The computed times for [date]. */
    public val prayerTimes: PrayerTimes = PrayerTimes(
        coordinates = Coordinates(lat, lng),
        date = date,
        calculationParameters = CalculationParameters(
            method = CalculationMethod.MUSLIM_WORLD_LEAGUE,
            fajrAngle = fajrAngle,
            ishaAngle = ishaAngle ?: fajrAngle,
            highLatitudeRule = highLatitudeRule ?: HighLatitudeRule.TWILIGHT_ANGLE,
            madhab = madhab ?: Madhab.SHAFI,
            adjustments = adjustments ?: ZERO_ADJUSTMENTS,
            methodAdjustments = methodAdjustments ?: ZERO_ADJUSTMENTS,
        ),
        precision = precision,
    )

    /** Copy with some parameters replaced, recomputing [prayerTimes]. */
    public fun copyWith(
        date: LocalDate? = null,
        timezone: String? = null,
        lat: Double? = null,
        lng: Double? = null,
        precision: Boolean? = null,
        fajrAngle: Double? = null,
        ishaAngle: Double? = null,
        highLatitudeRule: HighLatitudeRule? = null,
        madhab: Madhab? = null,
        adjustments: Map<AdhanPrayer, Int>? = null,
        methodAdjustments: Map<AdhanPrayer, Int>? = null,
    ): TimetableCalc = TimetableCalc(
        date = date ?: this.date,
        timezone = timezone ?: this.timezone,
        lat = lat ?: this.lat,
        lng = lng ?: this.lng,
        precision = precision ?: this.precision,
        fajrAngle = fajrAngle ?: this.fajrAngle,
        ishaAngle = ishaAngle ?: this.ishaAngle ?: this.fajrAngle,
        highLatitudeRule = highLatitudeRule ?: this.highLatitudeRule,
        madhab = madhab ?: this.madhab,
        adjustments = adjustments ?: this.adjustments,
        methodAdjustments = methodAdjustments ?: this.methodAdjustments,
    )

    override fun toString(): String =
        "TimetableCalc(date: $date, timezone: $timezone, lat: $lat, lng: $lng, " +
            "precision: $precision, fajrAngle: $fajrAngle)"

    public companion object {
        /** `'middleofthenight' | 'seventhofthenight' | 'twilightangle'` (case-insensitive). */
        public fun parseHighLatitudeRule(value: String?): HighLatitudeRule? =
            when (value?.lowercase()) {
                "middleofthenight" -> HighLatitudeRule.MIDDLE_OF_THE_NIGHT
                "seventhofthenight" -> HighLatitudeRule.SEVENTH_OF_THE_NIGHT
                "twilightangle" -> HighLatitudeRule.TWILIGHT_ANGLE
                else -> null
            }

        /** `'shafi' | 'hanafi'` (case-insensitive). */
        public fun parseMadhab(value: String?): Madhab? = when (value?.lowercase()) {
            "shafi" -> Madhab.SHAFI
            "hanafi" -> Madhab.HANAFI
            else -> null
        }

        /** `'fajr' … 'isha'` (case-insensitive). */
        public fun parsePrayer(value: String): AdhanPrayer? = when (value.lowercase()) {
            "fajr" -> AdhanPrayer.FAJR
            "sunrise" -> AdhanPrayer.SUNRISE
            "dhuhr" -> AdhanPrayer.DHUHR
            "asr" -> AdhanPrayer.ASR
            "maghrib" -> AdhanPrayer.MAGHRIB
            "isha" -> AdhanPrayer.ISHA
            else -> null
        }

        /** Converts a `{'fajr': 2, …}` map from config/JSON into prayer adjustments. */
        public fun parseAdjustments(adjustments: Map<String, Int>?): Map<AdhanPrayer, Int>? {
            if (adjustments == null) return null
            val result = adjustments.mapNotNull { (key, value) ->
                parsePrayer(key)?.let { it to value }
            }.toMap()
            return result.ifEmpty { null }
        }
    }
}
