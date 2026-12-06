# Astronomical prayer-time generator

The "real accuracy" path behind the app tables: every time comes from the Sun's
**actual apparent topocentric position** (JPL DE440s via Skyfield), not from a
solar-angle convention, and the two photometric prayers are separated from the
geometric ones instead of being treated as angles.

```
Dhuhr    apparent meridian transit (+ optional zawāl)
Asr      shadow condition  cot h = m + tan|φ − δ|, solved on the apparent Sun
Maghrib  upper limb on the *local* horizon: centre at h_horizon − 0.833°
Sunrise  same, morning
Fajr     centre at −fajr_angle   ← an explicit parameter, not a derived quantity
Isha     centre at −isha_angle   ← see "What Fajr and Isha really are"
```

Roots are found by sampling the altitude and bisecting — no flat-Earth hour-angle
approximation. The table is emitted in the app's own format, in **standard time**
(Ireland: GMT), so the app keeps adding the DST hour itself.

## Usage

```bash
python3 -m venv .venv && .venv/bin/pip install -r requirements.txt

# the table the app consumes (dublin.json shape), plus a per-day report
.venv/bin/python generate.py \
    --lat 53.3047 --lon -6.2344 --elev 20 \
    --year 2026 --fajr-angle 18 --isha-angle 17 \
    --out dublin.json --report dublin-report.tsv

# leap-year variant (Feb 29)
.venv/bin/python generate.py ... --leap --out dublin_leap.json

# compare sunrise/sunset with two independent services
.venv/bin/python generate.py --lat 53.3047 --lon -6.2344 --validate 12
```

Options worth knowing:

| Flag | Meaning |
|---|---|
| `--elev` | observer height (m); adds the horizon dip `1.76′·√h` |
| `--horizon FILE` | measured horizon profile, `azimuth,altitude` lines (degrees); overrides `--elev` |
| `--asr shafi\|hanafi` | shadow factor 1 or 2 |
| `--zawal MIN` | minutes after transit for the limb to clear the meridian (0 = pure transit) |
| `--on-missing seventh\|middle\|fixed\|blank` | what to use on days the twilight criterion never occurs |
| `--standard-offset H` | hours between the table and UTC (Ireland 0, CET 1) |

The DE440s ephemeris (~32 MB) is downloaded on first use into `~/.skyfield`
(override with `--data-dir` / `SKYFIELD_DATA`).

## Output

`--out` writes the app's month/day table:

```json
{"1":{"1":[[6,30],[8,40],[12,29],[14,2],[16,17],[18,20]], ...}, ...}
```

`--report` writes one line per day with the diagnostics the table cannot carry:

```
date        fajr    sunrise  dhuhr   asr     maghrib  isha    min_alt_fajr min_alt_isha  fajr_criterion  isha_criterion  fallback
2026-06-21  02:57   03:57    12:27   16:53   20:57    21:57   -13.26       -13.01        NOT MET         NOT MET         fajr+isha
```

`min_alt_*` is the deepest the Sun gets that night; if it never reaches the
requested angle the criterion column says `NOT MET` and the time in the table is
the documented fallback, not a computed twilight.

## Accuracy

Internal check against **PyEphem** (independent VSOP87 implementation, standard
34′ refraction, upper limb) at Dublin, sampled across the year:

```
2026-01-01  ours 08:39:57  ephem 08:39:55  Δ +2 s
2026-06-21  ours 03:56:51  ephem 03:56:53  Δ −2 s
2026-12-31  ours 08:40:05  ephem 08:40:03  Δ +2 s        worst |Δ| = 3 s
```

Against the public services the spread is about a minute — and they disagree
with each other by the same amount, because they use a fixed −0.833°:

```
2026-01-01  ours 08:39:57   MET Norway Δ 57 s   NOAA Δ 15 s
2026-03-14  ours 06:42:02   MET Norway Δ  2 s   NOAA Δ 43 s
```

Error budget for sunrise/sunset:

| Term | Size |
|---|---|
| ephemeris + root finding | < 1 s |
| refraction model (34′ at the horizon) | 10–30 s depending on pressure/temperature |
| horizon dip / local terrain | **seconds to many minutes** — dominate everything |
| rounding to the minute in the app table | 30 s |

Which is why `--horizon` exists: a 3° obstruction delays sunrise by ~12–15 min at
Dublin's latitude, more than every other error combined.

## What Fajr and Isha really are

They are defined by **sky brightness**, not by a solar angle: the disappearance
of the twilight glow is a photometric/contrast threshold (Rayleigh + aerosol
scattering of sunlight, ozone in the Chappuis band, plus moonlight and light
pollution). The familiar 18°/17°/15°/12° values are 18th-century visibility
conventions, inherited — not derived.

So the generator treats them as **parameters with a diagnosis**:

* the angle is whatever the user asks for (`--fajr-angle`, `--isha-angle`);
* the report states the Sun's deepest altitude that night, so it is visible when
  the criterion cannot occur;
* on those days a documented substitute is used (default `seventh`: one seventh
  of the night before sunrise / after sunset), and the row is flagged.

At Dublin (53.30°N) the Sun never gets deeper than **13.26°**, so:

| Criterion | Days per year without it |
|---|---|
| Fajr/Isha at −18° (MWL, astronomical twilight) | **76** — 15 May → 29 July |
| at −16.5°/−15° (IFI-style) | 62 |
| at −12° (nautical twilight) | none |

That is a physical fact, not a tuning problem: for part of the summer the
phenomenon simply does not happen, and any table that shows a Fajr time there is
using a convention (middle of the night, one seventh, or a fixed clock time).

## Reproducing what the app ships today

The IFI/Vakat tables are data, not formulas. Fitting this generator to
`prayer_timetable_dart`'s `dublin.json` recovers:

* Fajr **16.5°**, Isha **15.0°** where those angles occur;
* sunrise/sunset at an effective horizon of **−1.26°** (≈3½ min outside the
  standard −0.833°);
* Dhuhr = transit + 1 min, Asr Shafi, Maghrib = sunset;
* the no-twilight block (mid-April → late August) matches **no** rule — it was
  produced separately (angle/60 would put Fajr 20–25 min later, one-seventh
  60 min later, middle-of-night 3½ h later).

The generator is the honest replacement: same architecture (an offline table the
phone reads), but every value traceable to an ephemeris, an explicit angle, a
horizon, and a documented fallback.
