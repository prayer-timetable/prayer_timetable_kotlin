#!/usr/bin/env python3
"""Astronomical prayer-time generator (the "real accuracy" path).

Computes the prayers from the Sun's actual apparent position (JPL DE440s via
Skyfield) instead of a solar-angle convention, splits the physically determined
events from the photometric ones, and emits:

  * a month/day table in the format the app consumes (``dublin.json``:
    ``{"1": {"1": [[h, m] x 6], ...}}``, standard time, minute precision), and
  * a per-day report with the Sun's depression angle at Fajr/Isha and a flag for
    the days when the twilight criterion does not occur at all.

What is computed, and how
-------------------------
Dhuhr    apparent meridian transit (sun's centre at maximum altitude) + optional
         "zawal" interval for the limb to clear the meridian.
Asr      shadow condition  cot(h) = m + tan|lat - decl|  solved on the apparent
         Sun (m = 1 Shafi, 2 Hanafi).
Sunrise  apparent upper limb on the *local* horizon: solved for the Sun's centre
Maghrib  at  h_horizon - 0.833 deg  (0.833 = 34' refraction + 16' semidiameter).
Fajr     Sun's centre at -fajr_angle, where the angle is an explicit parameter
Isha     (it is a photometric criterion, not a derived quantity - see README).

All roots are found by sampling the altitude and bisecting; no flat-Earth hour
angle approximation is used, so the result is good to about a second before the
horizon/refraction model is applied.

Usage
-----
    python generate.py --lat 53.3047 --lon -6.2344 \
        --fajr-angle 18 --isha-angle 17 \
        --out dublin.json --report dublin-report.tsv

    python generate.py ... --validate 12      # compare with MET Norway + NOAA

Requirements: skyfield (``pip install -r requirements.txt``). The DE440s
ephemeris (~32 MB) is downloaded on first use into ``~/.skyfield``.
"""

from __future__ import annotations

import argparse
import datetime as dt
import json
import math
import os
import sys
import urllib.parse
import urllib.request

import numpy as np
from skyfield.api import Loader, wgs84

# --------------------------------------------------------------------------- #
# constants

SUN_APPARENT_RADIUS = 16.0 / 60.0     # degrees
HORIZON_REFRACTION = 34.0 / 60.0      # degrees at the horizon
SUNRISE_ALTITUDE = -(HORIZON_REFRACTION + SUN_APPARENT_RADIUS)   # -0.833 deg
USER_AGENT = "prayer-timetable-astronomical/1.0 (ensar@farend.net)"


def dip_degrees(elevation_m: float) -> float:
    """Horizon dip for an observer above sea level (1.76' * sqrt(h))."""
    if elevation_m <= 0:
        return 0.0
    return (1.76 * math.sqrt(elevation_m)) / 60.0


# --------------------------------------------------------------------------- #
# solar geometry


class Sun:
    """Apparent topocentric altitude/azimuth of the Sun, vectorised over time."""

    def __init__(self, lat: float, lon: float, elevation_m: float, loader_dir: str):
        load = Loader(loader_dir)
        self.ts = load.timescale()
        self.eph = load("de440s.bsp")
        self.sun = self.eph["sun"]
        self.observer = self.eph["earth"] + wgs84.latlon(lat, lon, elevation_m=elevation_m)

    def times(self, jd_utc: np.ndarray):
        return self.ts.tt_jd(jd_utc)

    def altaz(self, jd_utc):
        t = self.ts.tt_jd(jd_utc)
        alt, az, _ = self.observer.at(t).observe(self.sun).apparent().altaz()
        return np.asarray(alt.degrees, dtype=float), np.asarray(az.degrees, dtype=float)


def jd_midnight_utc(sun: Sun, day: dt.date) -> float:
    """Julian date of 00:00 UTC on ``day``."""
    return sun.ts.utc(day.year, day.month, day.day, 0, 0, 0).tt


def bisect_root(f, lo: float, hi: float, tol: float = 1e-7, iterations: int = 60) -> float:
    """Root of a monotonic-ish function on [lo, hi] (Julian-date arguments)."""
    f_lo, f_hi = f(lo), f(hi)
    if f_lo == 0:
        return lo
    if f_hi == 0:
        return hi
    if f_lo * f_hi > 0:
        raise ValueError("no sign change on the bracket")
    for _ in range(iterations):
        mid = 0.5 * (lo + hi)
        f_mid = f(mid)
        if abs(f_mid) < tol or (hi - lo) < 1e-9:
            return mid
        if f_lo * f_mid <= 0:
            hi, f_hi = mid, f_mid
        else:
            lo, f_lo = mid, f_mid
    return 0.5 * (lo + hi)


def hour(dt_utc: dt.datetime) -> dt.time:
    return dt_utc.time()


def day_events(sun: Sun, day: dt.date, opts) -> dict:
    """All six times for one civil (UTC) day, plus the twilight diagnostics."""
    jd0 = jd_midnight_utc(sun, day)
    minutes = np.arange(0.0, 24 * 60.0, 2.0)          # 2-minute sampling
    jds = jd0 + minutes / 1440.0
    alt, az = sun.altaz(jds)

    # Local horizon altitude as a function of azimuth (0 for a flat horizon).
    if opts.horizon is not None:
        h_loc = np.interp(az, opts.horizon_az, opts.horizon_alt, period=360.0)
    else:
        h_loc = np.full_like(alt, -dip_degrees(opts.elev))
    target = h_loc + SUNRISE_ALTITUDE

    def alt_at(jd: float) -> float:
        return float(sun.altaz(np.array([jd]))[0][0])

    def az_at(jd: float) -> float:
        return float(sun.altaz(np.array([jd]))[1][0])

    def horizon_target(jd: float) -> float:
        if opts.horizon is None:
            return -dip_degrees(opts.elev) + SUNRISE_ALTITUDE
        return float(np.interp(az_at(jd), opts.horizon_az, opts.horizon_alt, period=360.0)) \
            + SUNRISE_ALTITUDE

    # transit: maximum altitude (vectorised, then refined)
    i_transit = int(np.argmax(alt))
    lo_jd, hi_jd = jds[max(i_transit - 1, 0)], jds[min(i_transit + 1, len(jds) - 1)]
    for _ in range(60):
        m1 = lo_jd + (hi_jd - lo_jd) / 3
        m2 = hi_jd - (hi_jd - lo_jd) / 3
        if alt_at(m1) < alt_at(m2):
            lo_jd = m1
        else:
            hi_jd = m2
    jd_transit = 0.5 * (lo_jd + hi_jd)
    jd_transit += opts.zawal_minutes / 1440.0

    # sunrise / sunset: alt = local horizon - 0.833
    def rise_f(jd: float) -> float:
        return alt_at(jd) - horizon_target(jd)

    crossings = []
    for i in range(len(jds) - 1):
        f0, f1 = alt[i] - target[i], alt[i + 1] - target[i + 1]
        if f0 == 0 or (f0 < 0) != (f1 < 0):
            try:
                crossings.append(bisect_root(rise_f, jds[i], jds[i + 1]))
            except ValueError:
                pass
    rises = [c for c in crossings if c < jd_transit]
    sets = [c for c in crossings if c > jd_transit]
    jd_rise = max(rises) if rises else None
    jd_set = min(sets) if sets else None

    # asr: shadow ratio m + tan|lat - decl|, solved on the apparent Sun
    def asr_target(jd: float) -> float:
        _, decl, _ = sun.observer.at(sun.ts.tt_jd(jd)).observe(sun.sun).apparent().radec()
        return math.degrees(math.atan(1.0 / (opts.shadow + math.tan(abs(opts.lat - decl.degrees) * math.pi / 180.0))))

    jd_asr = None
    if jd_transit is not None:
        lo_jd, hi_jd = jd_transit, jd_set if jd_set else jd0 + 1.0
        target_asr = asr_target(jd_transit)
        if alt_at(jd_transit) > target_asr > alt_at(hi_jd):
            jd_asr = bisect_root(lambda jd: alt_at(jd) - asr_target(jd), lo_jd, hi_jd)

    # fajr / isha: explicit solar depression angle
    def twilight(window_lo, window_hi, angle, morning: bool):
        """Root of alt = -angle inside the window, plus whether it exists."""
        if window_lo is None or window_hi is None:
            return None, None
        sel = (jds >= window_lo) & (jds <= window_hi)
        if not sel.any():
            return None, None
        a = alt[sel]
        j = jds[sel]
        exists = bool(a.min() <= -angle)
        if not exists:
            return None, float(a.min())
        f = lambda jd: alt_at(jd) + angle
        for i in range(len(j) - 1):
            if (a[i] + angle > 0) != (a[i + 1] + angle > 0):
                return bisect_root(f, j[i], j[i + 1]), float(a.min())
        return None, float(a.min())

    jd_fajr, fajr_min_alt = twilight(jd0, jd_rise, opts.fajr_angle, True)
    jd_isha, isha_min_alt = twilight(jd_set, jd0 + 1.0, opts.isha_angle, False)

    return {
        "jd_rise": jd_rise,
        "jd_transit": jd_transit,
        "jd_asr": jd_asr,
        "jd_set": jd_set,
        "jd_fajr": jd_fajr,
        "jd_isha": jd_isha,
        "min_alt_fajr": fajr_min_alt,
        "min_alt_isha": isha_min_alt,
    }


# --------------------------------------------------------------------------- #
# output


def jd_to_datetime(sun: Sun, jd: float) -> dt.datetime:
    t = sun.ts.tt_jd(jd)
    y, mo, d, h, mi, s = t.utc
    return dt.datetime(int(y), int(mo), int(d), int(h), int(mi), int(s), tzinfo=dt.timezone.utc)


def to_standard(dt_utc: dt.datetime, offset_hours: float) -> dt.datetime:
    return dt_utc + dt.timedelta(hours=offset_hours)


def rounded_hm(local: dt.datetime) -> list[int]:
    minutes = local.hour * 60 + local.minute
    if local.second >= 30:
        minutes += 1
    return [minutes // 60 % 24, minutes % 60]


def fallback_times(events: dict, sun: Sun, opts) -> tuple:
    """Night-proportional substitutes for days the twilight criterion misses."""
    rule = opts.on_missing
    if rule == "blank":
        return None, None
    rise = events["jd_rise"]
    sset = events["jd_set"]
    if rise is None or sset is None:
        return None, None
    # night = sunset -> next sunrise
    day = jd_to_datetime(sun, sset).date()
    nxt = day_events(sun, day + dt.timedelta(days=1), opts)
    nxt_rise = nxt["jd_rise"]
    if nxt_rise is None:
        return None, None
    night = (nxt_rise - sset) * 1440.0
    if rule == "seventh":
        return rise - night / 7.0 / 1440.0, sset + night / 7.0 / 1440.0
    if rule == "middle":
        return rise - night / 2.0 / 1440.0, sset + night / 2.0 / 1440.0
    if rule == "fixed":
        jd0 = jd_midnight_utc(sun, day)
        f = jd0 + (opts.fixed_fajr_h * 60 + opts.fixed_fajr_m) / 1440.0
        i = jd0 + (opts.fixed_isha_h * 60 + opts.fixed_isha_m) / 1440.0
        return f, i
    return None, None


def generate(sun: Sun, opts) -> tuple[dict, list]:
    table: dict[str, dict[str, list]] = {}
    report: list[dict] = []
    for month in range(1, 13):
        table[str(month)] = {}
        days = 29 if (month == 2 and opts.leap) else None
        if days is None:
            nxt = dt.date(opts.year, month, 1) + dt.timedelta(days=32)
            nxt = nxt.replace(day=1)
            days = (nxt - dt.date(opts.year, month, 1)).days
        for day in range(1, days + 1):
            date = dt.date(opts.year, month, day)
            ev = day_events(sun, date, opts)

            fajr, isha = ev["jd_fajr"], ev["jd_isha"]
            fajr_fallback = isha_fallback = False
            if fajr is None or isha is None:
                fb_f, fb_i = fallback_times(ev, sun, opts)
                if fb_f is not None:
                    fajr, fajr_fallback = fb_f, True
                if fb_i is not None:
                    isha, isha_fallback = fb_i, True

            row = []
            for jd in (fajr, ev["jd_rise"], ev["jd_transit"], ev["jd_asr"], ev["jd_set"], isha):
                if jd is None:
                    row.append(None)
                else:
                    row.append(rounded_hm(to_standard(jd_to_datetime(sun, jd), opts.standard_offset)))
            table[str(month)][str(day)] = row

            report.append({
                "date": date,
                "fajr": row[0], "sunrise": row[1], "dhuhr": row[2],
                "asr": row[3], "maghrib": row[4], "isha": row[5],
                "fajr_alt": ev["min_alt_fajr"],
                "isha_alt": ev["min_alt_isha"],
                "fajr_met": ev["jd_fajr"] is not None,
                "isha_met": ev["jd_isha"] is not None,
                "fajr_fallback": fajr_fallback,
                "isha_fallback": isha_fallback,
            })
    return table, report


# --------------------------------------------------------------------------- #
# validation


def fetch_json(url: str, timeout: int = 25):
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return json.loads(r.read().decode())


def validate(sun: Sun, opts, samples: int) -> int:
    """Compare sunrise/sunset with MET Norway and NOAA (sunrise-sunset.org)."""
    print(f"validating {samples} sampled days against MET Norway and NOAA ...")
    worst = {"met": 0.0, "noaa": 0.0}
    days = [dt.date(opts.year, 1, 1) + dt.timedelta(days=i) for i in
            np.linspace(0, 364, samples).astype(int).tolist()]
    for date in days:
        ev = day_events(sun, date, opts)
        ours_rise = jd_to_datetime(sun, ev["jd_rise"])
        ours_set = jd_to_datetime(sun, ev["jd_set"])
        q = urllib.parse.urlencode({
            "lat": opts.lat, "lon": opts.lon,
            "date": date.isoformat(), "offset": "+00:00",
        })
        try:
            met = fetch_json(f"https://api.met.no/weatherapi/sunrise/3.0/sun?{q}")
            met_rise = dt.datetime.fromisoformat(met["properties"]["sunrise"]["time"])
            met_set = dt.datetime.fromisoformat(met["properties"]["sunset"]["time"])
            d_rise = abs((ours_rise - met_rise).total_seconds())
            d_set = abs((ours_set - met_set).total_seconds())
            worst["met"] = max(worst["met"], d_rise, d_set)
            met_txt = f"met {d_rise:4.0f}s/{d_set:4.0f}s"
        except Exception as exc:              # network hiccup: report, keep going
            met_txt = f"met n/a ({type(exc).__name__})"

        q2 = urllib.parse.urlencode({
            "lat": opts.lat, "lng": opts.lon, "date": date.isoformat(), "formatted": 0,
        })
        try:
            noaa = fetch_json(f"https://api.sunrise-sunset.org/json?{q2}")
            noaa_rise = dt.datetime.fromisoformat(noaa["results"]["sunrise"])
            noaa_set = dt.datetime.fromisoformat(noaa["results"]["sunset"])
            d_rise = abs((ours_rise - noaa_rise).total_seconds())
            d_set = abs((ours_set - noaa_set).total_seconds())
            worst["noaa"] = max(worst["noaa"], d_rise, d_set)
            noaa_txt = f"noaa {d_rise:4.0f}s/{d_set:4.0f}s"
        except Exception as exc:
            noaa_txt = f"noaa n/a ({type(exc).__name__})"

        print(f"  {date}  ours {ours_rise:%H:%M:%S}/{ours_set:%H:%M:%S}  {met_txt}  {noaa_txt}")

    print(f"worst deviation: MET {worst['met']:.0f}s, NOAA {worst['noaa']:.0f}s")
    return 0 if max(worst.values()) < 60 else 1


# --------------------------------------------------------------------------- #
# cli


def load_horizon(path: str):
    az, alt = [], []
    with open(path, encoding="utf-8") as fh:
        for line in fh:
            line = line.strip()
            if not line or line.startswith("#"):
                continue
            a, h = line.replace(",", " ").split()[:2]
            az.append(float(a))
            alt.append(float(h))
    order = np.argsort(az)
    return np.asarray(az)[order], np.asarray(alt)[order]


def parse_hm(text: str) -> tuple[int, int]:
    h, m = text.split(":")
    return int(h), int(m)


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--lat", type=float, required=True)
    ap.add_argument("--lon", type=float, required=True)
    ap.add_argument("--elev", type=float, default=0.0, help="observer elevation in metres")
    ap.add_argument("--year", type=int, default=dt.date.today().year)
    ap.add_argument("--leap", action="store_true", help="include 29 February (computed from 2028)")
    ap.add_argument("--standard-offset", type=float, default=0.0,
                    help="hours between the table's standard time and UTC (Ireland: 0)")
    ap.add_argument("--fajr-angle", type=float, default=18.0)
    ap.add_argument("--isha-angle", type=float, default=17.0)
    ap.add_argument("--asr", choices=["shafi", "hanafi"], default="shafi")
    ap.add_argument("--zawal", type=float, default=0.0,
                    help="minutes after transit when the shadow starts growing (0 = transit)")
    ap.add_argument("--horizon", help="CSV of 'azimuth,altitude' pairs (degrees); overrides --elev")
    ap.add_argument("--on-missing", choices=["seventh", "middle", "fixed", "blank"], default="seventh",
                    help="what to use when the twilight criterion never occurs")
    ap.add_argument("--fixed-fajr", default="01:45")
    ap.add_argument("--fixed-isha", default="22:30")
    ap.add_argument("--out", help="write the app table JSON here")
    ap.add_argument("--report", help="write the per-day TSV report here")
    ap.add_argument("--validate", type=int, default=0, metavar="N",
                    help="compare sunrise/sunset with MET Norway and NOAA on N sampled days")
    ap.add_argument("--data-dir", default=os.environ.get("SKYFIELD_DATA", os.path.expanduser("~/.skyfield")))
    opts = ap.parse_args(argv)

    opts.year = 2028 if opts.leap and not _is_leap(opts.year) else opts.year
    opts.shadow = 1.0 if opts.asr == "shafi" else 2.0
    opts.zawal_minutes = opts.zawal
    opts.fixed_fajr_h, opts.fixed_fajr_m = parse_hm(opts.fixed_fajr)
    opts.fixed_isha_h, opts.fixed_isha_m = parse_hm(opts.fixed_isha)
    if opts.horizon:
        opts.horizon_az, opts.horizon_alt = load_horizon(opts.horizon)
    else:
        opts.horizon_az = opts.horizon_alt = None
    opts.horizon = opts.horizon

    sun = Sun(opts.lat, opts.lon, opts.elev, opts.data_dir)

    if opts.validate:
        return validate(sun, opts, opts.validate)

    table, report = generate(sun, opts)

    if opts.out:
        with open(opts.out, "w", encoding="utf-8") as fh:
            json.dump(table, fh, separators=(",", ":"))
        print(f"wrote {opts.out}")

    if opts.report:
        with open(opts.report, "w", encoding="utf-8") as fh:
            fh.write("date\tfajr\tsunrise\tdhuhr\tasr\tmaghrib\tisha\t"
                     "min_alt_fajr\tmin_alt_isha\tfajr_criterion\tisha_criterion\tfallback\n")
            for r in report:
                def hm(v):
                    return "--:--" if v is None else f"{v[0]:02d}:{v[1]:02d}"
                fh.write(
                    f"{r['date']}\t{hm(r['fajr'])}\t{hm(r['sunrise'])}\t{hm(r['dhuhr'])}\t"
                    f"{hm(r['asr'])}\t{hm(r['maghrib'])}\t{hm(r['isha'])}\t"
                    f"{_fmt(r['fajr_alt'])}\t{_fmt(r['isha_alt'])}\t"
                    f"{'met' if r['fajr_met'] else 'NOT MET'}\t"
                    f"{'met' if r['isha_met'] else 'NOT MET'}\t"
                    f"{'fajr+isha' if r['fajr_fallback'] and r['isha_fallback'] else 'fajr' if r['fajr_fallback'] else 'isha' if r['isha_fallback'] else ''}\n"
                )
        missing = sum(1 for r in report if not r["fajr_met"] or not r["isha_met"])
        print(f"wrote {opts.report} ({len(report)} days, {missing} with a criterion not met)")

    return 0


def _fmt(value):
    return "n/a" if value is None else f"{value:6.2f}"


def _is_leap(year: int) -> bool:
    return year % 4 == 0 and (year % 100 != 0 or year % 400 == 0)


if __name__ == "__main__":
    sys.exit(main())
