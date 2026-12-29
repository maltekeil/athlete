# Table export (CSV), version 1

Plan, health, morning and [training detail tables](training-tables.md) can export rows as CSV.
With an active search the export covers the matching rows. Selecting rows narrows it further, across pages.
See [signal tables](../methods/signal-tables.md) for per-recording samples and raw file exports.
The common writer lives in `core/plan/.../TableCsv.kt`.

## File

- UTF-8, comma as separator, decimal point, `\n` line ends.
- First come metadata lines starting with `# `, as `# key: value`. The first line without `#` is the header.
- A cell containing `,`, `"`, `#` or a line break is quoted with `"`; a `"` inside is doubled.
- A text cell starting with `=`, `+`, `-`, `@`, a tab or a carriage return gets a leading `'`, so a spreadsheet does
  not run it as a formula. Numbers such as `-1.5` are written unchanged.
- A **missing value is an empty cell**. It never means zero.

Metadata keys, always in this order:

| key | meaning |
| --- | --- |
| `format` | `athlete-table-csv/1` |
| `view` | which view the rows come from, e.g. `volumes`, `plan-vs-actual-<planId>`, `goal-<key>` |
| `time base` | how time is given, e.g. "week starting Monday, by local training date" |
| `filter` | which rows are in the table, in words |
| `gaps` | what a gap is in this table and how it appears |
| `missing value` | `empty cell` |

Header cells are `name [unit]`, or only `name` for columns without a unit (dates, keys, text). Numbers have no
exponent and no trailing zeros.

## Example

```csv
# format: athlete-table-csv/1
# view: volumes
# time base: week starting Monday, by local training date
# filter: finished endurance sessions, corrections applied, last 4 weeks
# gaps: a week without endurance sessions has empty minute cells; it is not counted as zero
# missing value: empty cell
week_start,run [min],walk [min],aerobic [min],endurance_sessions [count],strength_workouts [count]
2027-01-11,,,,0,1
2027-01-04,2,6,8,1,2
```

## Views

| view | columns |
| --- | --- |
| `volumes` | `week_start`, `run [min]`, `walk [min]`, `aerobic [min]`, `endurance_sessions [count]`, `strength_workouts [count]` |
| `plan-vs-actual-<planId>` | `week_start`, `planned_date`, `session_key`, `title`, `status` (`completed`/`open`/`paused`), `plan_changed_since` (see below). A weekly quota is a row with `session_key` `quota:<key>`, no `planned_date`, and `status` written as counted of asked, e.g. `3 of 2`, followed by `, removed` (no longer in the plan that week, nothing open) or `, paused`. Weeks are the plan's weeks (a plan week, else Monday to Sunday, shorter next to a plan week). |
| `goal-<key>` (process goal) | `week_start`, `sessions [count]` (empty: no entries), `target [count]`, `state` (`reached`, `not_reached`, `no_entries`) |
| `goal-<key>` (performance or event goal) | `date`, `<metric> [<unit>]`, `note` |
| `morning-notes` | `local_date`, `start_time` (HH:mm, local), `protocol`, `validity` (`valid`, `too_many_artifacts`, `too_short`, `interrupted`, `no_rr`, `pending`), `counted_for_baseline` (`true`/`false`: the day's first valid measurement, if its protocol is the one in effect that day), `resting_hr [bpm]`, `rmssd [ms]`, `ln_rmssd [ln ms]`, `baseline_position` (`below`, `within`, `above`, `not_enough_data`; empty when not valid), `note`, `feeling` (`1`–`5`, empty for none) |

The [plan balance](../methods/plan-history.md) closes pending weeks before writing. For a completed session,
`plan_changed_since` compares the pinned session with the plan at week end, or the current plan in a running
week. A difference or removal gives `true`, an unchanged session gives `false`. The cell stays empty for open
and paused sessions, quotas and old records without a recoverable comparison.

The `morning-notes` view (morning measurement) has one row per measurement attempt, oldest first; figures that are
not valid are empty. `note` is the measurement's note, `feeling` its 5-point feeling rating (1 very bad, 2 bad,
3 okay, 4 good, 5 very good); an empty cell means none, never the middle point. The export always holds every value,
whether values are shown on screen or not. Files written by v0.7.x have the former blind-mode columns instead
(`taken_blind`, `note_written_blind`, `note_written_blind_at`, `note_later`, `note_later_at`, `feeling_given_blind`,
`feeling_given_blind_at`, `feeling_later`, `feeling_later_at`).

Running and walking minutes: with an interval program, its steps decide (rest counts as neither and not as
aerobic); time beyond the program, and sessions without one, count by sport. Hiking counts as walking. Aerobic is
running, walking, hiking, cycling, rowing and other cardio without rest.

## Health tables

`health-daily` contains local dates, the selected measure, display unit, daily value,
seven-day mean, coverage, change from the mean seven days earlier, known incomplete
totals (`partial` for a day and `rolling_partial` for the mean), data origin, time zone,
update timestamp in UTC and calculation version. The
first visible date can use earlier readings, just like the chart. The separate
[evaluation export](evaluation-format.md) restricts calculations to its selected dates.

`measurement-attempts` includes saved sessions and the order and identity of raw
attempts, even excluded trials. It states the selection rule and result alongside
the site, side, method, unit and optional device, time and note. Drafts, deleted sessions
and previous versions are omitted. These CSV files are unencrypted. Both screens
ask for confirmation before writing them through the Android document picker.

## Machine samples

A finished session with recorded equipment readings offers the `machine-samples` view.
The rows follow recording order through the effective end, inclusive. Each valid `MACHINE_SAMPLE`
event supplies one row. Distinct events can have the same timestamp. Unavailable measurements
stay empty, and no rows are inserted during pauses or reception gaps.

| Column | Meaning |
| --- | --- |
| `elapsed [ms]` | Milliseconds since the start of recording, including pauses. |
| `speed [km/h]` | Received speed converted from metres per second. |
| `grade [%]` | Reported incline, including negative values for a decline. |
| `distance [m]` | Cumulative distance during active measurement. The recorder uses changes in the distance counter where available and integrates speed otherwise. |
| `source` | `TREADMILL`, `BIKE` or `RUN_SENSOR`. No Bluetooth identifier. |
| `time_utc` | ISO 8601 receipt instant on the session clock, suitable for aligning the readings with the RR export. |

A Life Fitness QR preview is a separate, temporary summary. It never adds events to this table.
