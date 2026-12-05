package com.prayertimetable.timetable

import kotlin.time.Duration.Companion.ZERO
import kotlin.time.Instant
import kotlin.time.Duration as KotlinDuration

/**
 * One prayer/time period with its adhan time, jamaah time and status flags.
 *
 * Ids follow the library-wide order: `0` Fajr, `1` Sunrise, `2` Dhuhr, `3` Asr,
 * `4` Maghrib, `5` Isha.
 *
 * @property prayerTime the adhan time (start of the period).
 * @property jamaahTime the congregation time; equal to [prayerTime] when the
 *   prayer has no jamaah.
 * @property endTime when the period ends (next prayer, or midnight for Isha).
 * @property diff adhan time minus the analysed "now" (`adhan_dart` leaves this
 *   field at zero; this port fills it in).
 */
public data class Prayer(
    public val id: Int = 0,
    public val name: String = "",
    public val prayerTime: Instant,
    public val jamaahTime: Instant,
    public val endTime: Instant,
    public val diff: KotlinDuration = ZERO,
    public val isCurrent: Boolean = false,
    public val isNext: Boolean = false,
    public val isJamaahPending: Boolean = false,
) {
    override fun toString(): String =
        "Prayer{id: $id, name: $name, prayerTime: $prayerTime, " +
            "jamaahTime: $jamaahTime, isCurrent: $isCurrent, isNext: $isNext}"
}
