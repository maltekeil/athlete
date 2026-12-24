# Training detail tables

These views use [athlete-table-csv/1](table-csv.md). Each export uses the active view and row filter.
Selecting rows narrows it further, across pages. With no selection all matching rows are written.
Search text itself stays out of the file. The CSV is unencrypted and may include notes, measurements
and test inputs. Column names and status codes are stable across app languages. Time and gap
descriptions use the language of the screen.

Dates use the local training day or the date entered for a test. Fields ending in `_utc` are ISO 8601
instants. Decimal points separate fractions. Missing or inapplicable values leave the cell empty.
A measured or entered zero is written as `0`.

## Strength

| View | Contents |
| --- | --- |
| `strength-workout` | One workout. Elapsed time, duration used for load, strength time, pauses and transitions in seconds. Counts of confirmed and working sets, RPE (0–10), subjective load (AU), rating time, manual entry flag, note, start and workout ID. |
| `strength-sets` | One row per set, with date, exercise, position within the exercise, load and unit, repetitions, seconds, metres, RIR, flags, correction and withdrawal status, load convention, late entry, confirmation time, exercise note and identifiers. |
| `exercise-progress` | One row per workout of the selected variant. The selected column is `top_load` in kg or machine levels, `total_reps`, `working_sets`, `max_duration` in seconds or `max_distance` in metres. |

Workout totals use current durations. When section times exist the duration for subjective load counts
overlapping exercises once. Otherwise the workout duration applies. Missing pause details stay empty.

Set filters use the current exercise assignment. The original view retains the exercise and values at
confirmation and includes withdrawn sets. The flags `corrected` and `withdrawn` describe the current
state in both views. The current view omits withdrawals. The working-set view also omits warm-ups and
drop parts. A negative load can mean assistance. A machine level has no conversion to kilograms.
`convention` distinguishes total weight, weight per side and bodyweight adjustments. A late confirmation time indicates when
the set was entered. It cannot locate the exercise in a recording.

## Benchmarks and field tests

`benchmark` contains the results of one [protocol version](../methods/benchmarks.md) with its custom
unit, date, name, result ID, note and `best_so_far`. The first observation and each strict improvement
qualify for the records filter. Ties keep the earlier record.

[Field tests](../methods/field-tests.md) include date, note, stored method version and test ID. A
recording ID links sensor-based tests to the original session when available. They use the saved
test fields. Subsequent changes to a recording do not rerun a stored test.

| View | Measured inputs and results |
| --- | --- |
| `test-hr_peak` | Peak in bpm, milliseconds since recording start, sport. |
| `test-time_trial_30` | Mean bpm, coverage in percent, start offset in active minutes, sport. |
| `test-talk` | Last comfortable stage and bpm, first unsure bpm when the next stage was unsure, sport. |
| `test-talk-inputs` | One row per stage, with stage number, bpm, answer and sport. |
| `test-rockport` | Walk time in seconds, two VO₂max estimates in mL/kg/min and L/min, final bpm, age, mass in kg and equation group. Missing inputs or age outside 30–69 leave both estimates empty. |
| `test-cooper` | Distance in metres in 12 minutes. |
| `test-run_2400` | Time in seconds for 2,400 metres. |
| `test-critical_speed` | CS in m/s, D′ in metres, R² and standard error of CS in m/s. |
| `test-critical_speed-inputs` | One row per trial with trial number, metres, seconds and measured minus fitted metres. |

## Heart rate and load

`morning-rr` includes the received beat intervals, including settling and rejected beats.
`morning-nn` includes only the corrected intervals from analysed segments. The two series
can have different row counts and times when a beat was split or merged. Both give elapsed
milliseconds since measurement start, interval length in ms, [correction status](../methods/rr-correction-and-hrv.md),
one-based segment number when analysed and derived beat time in UTC. The filter records the
protocol, measurement window and validity. The eye hides readings on screen only.
The optional counted-only filter on `morning-notes` is applied after computing the full baseline.

`speed-at-similar-hr` uses the selected sport and heart rate band. It gives the matching minutes,
distance in m, speed in m/min, pace in **decimal minutes per kilometre**, mean bpm, status and
excluded minutes by [reason](../methods/speed-at-similar-hr.md). A missing track or too few
matching minutes leaves the speed fields empty. `speed-whole-session` uses current session
totals and active minutes without the band filter.

`load` gives the last 42 days of the selected [load series](../methods/load.md), starting no earlier
than the first entry. The daily sum, both exponential averages and their difference have the same unit.
Coverage is in percent. An incomplete day shows the sum of the available contributions if any.
The averages include earlier history and use zero for days without any known contribution.
`load-subjective` gives duration in minutes, RPE, rating time and AU once per workout.
`load-trimp` gives TRIMP per movement, duration in minutes, heart rate coverage, and resting and
maximum bpm from the zones in effect on the training day. Each row gives the result status or
the reason a contribution was unavailable.
