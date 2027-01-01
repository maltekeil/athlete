<img src="assets/icon.svg" width="64" height="64" alt="">

# Athlete

A local-first Android training companion for strength, endurance and training plans.
No account, no cloud; the app does not request network access.

**Status:** the main flows of stages 1–4 of the [specification](docs/SPEC.md) are implemented. See the [remaining work](docs/umsetzungsstand.md) (German). Device acceptance is pending (device test
protocols for [stage 1](docs/acceptance-stage-1.md), [stage 2](docs/acceptance-stage-2.md), [stage 3](docs/acceptance-stage-3.md) and [stage 4](docs/acceptance-stage-4.md)). The app records endurance sessions indoors or outdoors (GPS) with an
optional Polar H10 chest strap (heart rate, RR intervals, raw ECG and accelerometer), runs [time and distance intervals](docs/methods/distance-intervals.md)
with spoken, tone and vibration cues, is designed to lose at most 5 seconds of received data when the process dies,
lets you add past sessions by hand and correct exertion, notes and distance with a traceable history, shows session
details with zoomable charts and session HRV, exports GPX for OsmAnd, and makes checked, optionally encrypted full
backups to a folder of your choice that can be restored on a fresh install. A guided morning measurement records
resting heart rate and HRV under a versioned protocol and shows their long-term course. Strength workouts are logged
live or afterwards with supersets, exact decimal loads, notes, templates, an Undo for mis-confirmed sets and
traceable corrections, from a built-in catalogue of exercises with self-written instructions or your own; each
exercise shows its progress and personal bests. Plans with phases and weeks are imported, edited in the app,
exported and imported again against their old version with every difference shown first; workouts start from a
planned session and are compared with the version in force at their start. Goals with milestones, a calendar,
weekly volumes, plan vs actual and a table view with CSV export complete it, plus an evaluation export for whoever
writes the plan. The app does not write plans or give training advice. Formats: [plan
exchange](docs/formats/plan-format.md) (`core/plan`), [table CSV](docs/formats/table-csv.md), [evaluation
export](docs/formats/evaluation-format.md), [strength data](docs/formats/strength-format.md)
(`core/strength`), [training history and journal](tools/history/README.md), [raw
sensor data](docs/formats/raw-stream-format.md) (`core/recording`), [full backup](docs/formats/backup-format.md)
(`core/backup`). Methods: [RR correction and HRV](docs/methods/rr-correction-and-hrv.md),
[morning measurement](docs/methods/morning-measurement.md) (`core/hrv`).

In **Insights → All trainings**, open a finished workout and choose **Correct time**.
You can enter a duration or end time, preview the change and later restore the
[original time](docs/methods/training-time-edits.md). The [training feature plan](docs/training-umsetzungsplan.md)
covers splits, joins, training limits, comparisons and exports. See also the
[run analysis](docs/methods/run-review.md), [sensor tables](docs/methods/signal-tables.md)
and [experimental DFA α1 ramp test](docs/methods/dfa.md). Its estimates can be adopted as heart-rate zones.

Under Start training → Record movement → Other options → H10 memory, start a heart-rate recording on the strap and reconnect
after training to stop and import it. [Heart-rate zones](docs/methods/hr-zones.md) include sport-specific
Friel zones. Plan phases can track [benchmark targets](docs/methods/benchmarks.md) by protocol version.
[Combined training](docs/gemeinsames-training.md) keeps a warm-up, strength sets and a
cooldown together in one entry. Heart rate is optional for each exercise. You can save the
sequence as a routine, schedule dates and [exchange routines](docs/formats/training-routines-v2.example.json).

The [Health Connect guide](docs/health-connect.md) (German) covers optional, read-only
body measurements and nutrition, rolling seven-day means, the shared training day,
personal targets, measurement trials and local exchange with openScale and Waistline.
Body and nutrition connections use an explicit source. A separate step permission lets
Athlete display seven days of combined Health Connect totals without storing a copy. The separate
Waistline Sync test build writes daily nutrition to Health Connect after changes and checks again
about hourly. The original [Waistline Health Connect 0.1.0](https://github.com/maltekeil/waistline-health-connect/releases/tag/v0.1.0)
requires a manually shared backup for each update.
The [daily CSV and measurement log](docs/formats/table-csv.md#health-tables) work offline.

## Install and update with Obtainium

Releases are signed APKs for arm64 devices running Android 14 or newer.

| Channel | App ID | Obtainium setup |
|---|---|---|
| Stable | `malteish.athlete` | Add `https://github.com/maltekeil/athlete`. Leave pre-releases excluded. |
| Nightly | `malteish.athlete.nightly` | Add the same URL as a second app, include pre-releases and filter release titles by `Nightly`. |

Both channels install side by side and keep separate data.

Before the first install, compare the signing certificate (for example with
[AppVerifier](https://github.com/soupslurpr/AppVerifier)) with these SHA-256 fingerprints:

```
Stable   37:D7:83:59:D9:3E:FB:73:0D:05:8A:E6:44:DB:38:C9:92:CB:B6:54:C8:94:B8:3C:2A:8D:ED:D5:D1:CB:6B:2A
Nightly  23:A2:26:16:BD:A2:AF:80:6D:4D:E5:F0:0B:3D:20:3B:F2:5A:29:F8:1C:66:E1:16:67:7F:1B:5F:C5:DC:62:3E
```

## Build

Requires JDK 21 and the Android SDK (`ANDROID_HOME`).

```
./gradlew :core:plan:test :core:recording:test :core:backup:test :core:hrv:test :core:strength:test :core:training:test :core:health:test :tools:inspect:test :app:testStableDebugUnitTest   # unit tests
./gradlew :app:assembleStableDebug                                             # debug APK
```

Releasing is described in [docs/RELEASING.md](docs/RELEASING.md). To look for recording faults in a backup, see
[docs/backup-inspection.md](docs/backup-inspection.md) (`tools/inspect`, a developer tool outside the app).

## Licence

MIT, see [LICENSE](LICENSE). Released APKs include the Polar BLE SDK under its own licence, see
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
