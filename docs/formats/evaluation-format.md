# Evaluation export, version 1

A report containing a training with movement sections uses `athlete-evaluation/2`. A `training` item contains a `sections` array of movement recordings in start order. Each has its own ID, role, sport and optional programme. The parent holds the training rating, exercises and overall elapsed time. With metrics enabled, parent `activeSeconds` is the union of active windows, `strengthSeconds` is the union of set windows and `transitionSeconds` excludes pauses. Child values may include `averageWatts` and `speedKmh`. Apply the notes, location and metrics options to every level. Count the parent once. An activity the user named has `sport` `other` and its name in `activity`. `countsAsTraining` is only present as `false`, for entries such as an ice bath that the user does not count as training. They are left out of `volumes`. An entry without a duration has no `activeSeconds`. See [training](../gemeinsames-training.md).

A summary of a period for whoever updates the plan (spec 3.5, "Auswertungs-Export"). The user picks the period and
the parts, sees a preview and saves the file; the app sends nothing anywhere. The code is
`core/plan/.../Evaluation.kt`; it is a summary, not a backup (the backup is described in
[backup-format.md](backup-format.md)).

## Parts

| option | default | contents |
| --- | --- | --- |
| plan vs actual | on | `planWeeks` (with weekly quotas) and, per linked activity, `planned` with its comparison or `quota` |
| sets | on | `exercises[].sets` of strength workouts |
| metrics | on | times, distance, heart rate, exertion (RPE), interval program, minutes per movement |
| notes | on | session, workout and exercise notes |
| location | **off** | only `start` (first position) of outdoor sessions; never the track |
| body | **off** | daily means and rolling seven-day means for the six standard body measurements |
| nutrition | **off** | daily intake and rolling seven-day means for known nutrients |
| health targets | **off** | optional personal target on each day of the selected health sections |

Weekly volumes are always included.

The two optional health sections use stored readings from the selected source for each day. The export
does not request new Health Connect access. The calculation uses only dates in `period`. The file contains
the exact preview, even when a new measurement arrives before the destination is chosen.

Both sections contain `version` (1), `daily` (`mean` for body, `sum` for intake), `windowDays` (7),
`minimumDays` (3), `usesEarlierDays` (false) and an array `series`. Each series has a standard
`metric`, its `unit` and `days`. The local `date`, nullable daily `value`, nullable `rolling7`
and `coverage` count are present for each date with at least one observation in the window. An
absent date has no coverage. A reported zero counts. Missing days have no weight in the mean.
`partial` marks a known incomplete daily sum. `rollingPartial` marks a seven-day mean
that includes at least one such sum. `target` appears only with separate consent and
an active Athlete target. Energy is in kJ and basal metabolic rate in kJ/d. Custom names, images,
individual observations, device identifiers, meal data and food diary notes are excluded.
When both sections are disabled, the previous document structure and defaults are unchanged.

## Document

```json
{
  "format": "athlete-evaluation/1",
  "createdUtcMs": 1799000000000,
  "period": {"from": "2027-01-04", "to": "2027-01-17"},
  "included": ["planVsActual", "sets", "metrics", "notes"],
  "units": {"time": "s", "distance": "m", "heartRate": "1/min", "load": "as given in loadUnit", "date": "local date of the session, yyyy-MM-dd"},
  "weeklyVolumes": [
    {"weekStart": "2027-01-04", "runSeconds": 60, "walkSeconds": 120, "aerobicSeconds": 180, "activities": 1}
  ],
  "planWeeks": [
    {"planId": "acceptance-3", "weekStart": "2027-01-04", "weekEnd": "2027-01-10", "completed": 2, "planned": 3,
     "open": [{"sessionKey": "strength-b", "localDate": "2027-01-07", "title": "Strength B"}],
     "quotas": [
       {"quotaKey": "easy-run", "title": "Easy run", "kind": "endurance", "timesPerWeek": 2, "counted": 1,
        "activities": [{"id": "0191…", "kind": "endurance", "countedBy": "automatic"}]}
     ]}
  ],
  "activities": [
    {
      "id": "0190…",
      "kind": "endurance",
      "localDate": "2027-01-05",
      "timeZone": "Europe/Berlin",
      "sport": "running",
      "outdoor": true,
      "activeSeconds": 180,
      "elapsedSeconds": 190,
      "distanceMeters": 420.5,
      "rpe": 4,
      "program": "walk 60; 2x(run 30; walk 30)",
      "movementSeconds": {"walk": 120, "run": 60},
      "note": "Invented example",
      "planned": {
        "planId": "acceptance-3", "sessionKey": "walk-run-a", "planRevision": "r1-…", "title": "Walk-run intervals",
        "plannedDate": "2027-01-05",
        "comparison": [
          {"subject": "run", "quantity": "time", "unit": "s", "planned": 60, "actual": 60},
          {"subject": "walk", "quantity": "time", "unit": "s", "planned": 120, "actual": 120}
        ]
      }
    },
    {
      "id": "0191…",
      "kind": "endurance",
      "localDate": "2027-01-06",
      "timeZone": "Europe/Berlin",
      "sport": "running",
      "quota": {"planId": "acceptance-3", "quotaKey": "easy-run", "title": "Easy run", "countedBy": "automatic"}
    }
  ]
}
```

## Rules

- `localDate` is the training date in the session's own `timeZone`; weeks start on Monday.
- Missing values are left out (or `null` in a comparison line); they never mean zero.
- `enteredAfterwards: true` marks activities entered after the fact.
- A set's `corrected: true` says one of its values comes from a later correction; withdrawn sets are left out.
  Flags are `warmup`, `drop`, `failure`.
- `program` uses the compact [interval syntax](../methods/distance-intervals.md). For example,
  `run 400m@p330` means 400 metres at a target pace of 330 seconds per kilometre.
  `movementSeconds` reports active time derived from the observed transitions, including distance steps.
- `planned.comparison` compares with the plan version pinned when the workout started (or when it was linked), not
  with today's plan. `planRevision` names that version.
- Activities are ordered by start time.
- A plan week counts sessions on days marked as a pause (sick, travel, pause; spec 3.4) apart: they are listed under
  `paused` (only when there are any) and are not part of `planned` or `open`.
- Plan weeks are the plan's own weeks, the same as in the app: a week of the plan (seven days from its start date),
  otherwise Monday to Sunday, cut short where it meets a plan week. `weekEnd` (added 2026-12-13) is the last day; a
  week can be shorter than seven days. Each workout belongs to exactly one week of a plan. Every week that overlaps
  the period is listed whole.
- Weekly quotas (`planWeeks[].quotas`, only when a week has any; added 2026-12-13 within version 1, readers ignore
  what they do not know): `timesPerWeek` is what the quota asked for in that week, as the plan said when the week
  ended, not today. For a finished week the week's figures (dated sessions with `completed`, `planned`, `open` and
  `paused`, quotas, counts, `countedBy`) come from the week as the app stored it; later plan or template changes,
  a session added later for a day of that week, time zone changes and later imports of the plan do not change them.
  The user's own corrections to that week's workouts or days (late or imported workout, deleting, assigning,
  detaching, "do not count", pause marker) do, each only its own entry (spec 3.4). A workout's own `planned` uses the
  target pinned to that workout. Assigning a saved appointment uses its historical title, date and revision,
  even after a rename or removal. Older links keep their original targets. Every export stores every ended week
  before it is written, whatever parts are chosen; `counted` is how many finished workouts
  counted in the whole week, which may be more than asked. `completed` and `planned` of the week include each quota
  with what it asked for and at most that many done. `paused: true` means every day of the week on which the quota
  applies was marked as a pause. Its open rest is then excluded from `planned`. A quota that applies on even
  one day of a week asks for the full weekly number, including when `validUntil` falls within that week.
  `removed: true` means the closing plan removed the quota or it applied on none of the days that week.
  The workouts that counted stay counted. Only those workouts contribute to `planned` and nothing remains open.
- `quotas[].activities` lists only workouts inside the chosen period, with `id`, `kind` (`endurance` or `strength`;
  an ID is unique only per kind) and `countedBy`. A combined training is listed here as `strength`, while the same ID
  has the kind `training` in `activities`: read a `strength` reference as the `strength` or `training` item with that ID. The numbers stay those of the whole week, so a period that cuts a
  week has `counted` larger than the list. The export never names a workout outside the period.
- `countedBy` is `started` (started from the quota), `assigned` (assigned afterwards) or `automatic` (a finished
  workout that was never linked to anything and matches: a strength workout from the quota's template, or any
  strength workout for a quota without a template; an endurance workout of the quota's sport, or any for a quota
  without a sport) and fits quotas of only one plan; a workout that fits quotas of several plans counts automatically
  for none of them until the user assigns it. An activity has `planned` or `quota`, never both. A workout that is still running or was
  interrupted counts for nothing until it is finished.
