# Personal running limits and the 30-day run comparison · version 1

The Plan tab offers personal running limits and a switch for the distance comparison.
A completed training has an optional section for additional details. The comparison and help
are descriptive. Neither changes a plan, assigns a training, prevents a start or gives an injury prognosis.

## Weekly limits

Each entry records a maximum, a source or personal note and two inclusive dates. Zero is
valid. Multiple limits can apply at the same time. Running days are distinct local dates,
running minutes use active running milliseconds divided by 60,000, and kilometres use
running metres divided by 1,000. Compare before rounding for display. Only a **strictly
higher** value exceeds the maximum.

- Use the local start date of the training, including for all its movements. Use the same
  Monday–Sunday week as the weekly volumes in [SPEC 3.7](../SPEC.md#37-belastung).
  A custom plan week spanning two volume weeks shows both. Count only days inside the
  validity period. A shorter first or last week keeps the full maximum.
- Recorded totals use finished trainings. Count running segments, excluding pauses, walking,
  strength and other movements. A late assignment changes whether an appointment is still
  open. It leaves the actual volume on the date of the workout.
- A preview adds open dated sessions from all plans and due dated templates from today
  onward. Skip paused dates and already linked appointments. An edited appointment replaces
  its earlier version in the preview. Weekly quotas have no date and do not enter the sum.
  Repeated intervals count with their multiplicity. A free run supplies a running day.
  A timed running step supplies a duration and a distance step supplies metres. Neither pace
  nor a duration supplies a missing target distance. A partial sum is labelled as a lower bound.
- The history lists each exceeded limit and date range, including expired limits. It uses
  current entries so corrections, late entries and deletions are reflected. Editing a limit
  updates its entire period. To keep the earlier rule, leave it in place with its end date
  and add a separate one. Deleting a limit removes its history after confirmation.

For example, two 10-minute runs on Wednesday followed by a planned five-minute run on
Friday give two running days and 25 minutes including the plan. A maximum of 25 minutes
is reached. A maximum of one running day conflicts with the plan. If the Friday entry
contains only a time, its kilometres remain unknown.

## Run distance and coverage

One completed training gives at most one run. Sum only its separately recorded running
movements. An entered distance takes precedence over the stored distance. A speed entered
without an independent distance source cannot supply metres. A movement with a single
distance covering running and walking, rest or another movement contributes its active
running time, but the distance cannot be split. Do not divide a mixed total in proportion
to time, copy targets into the log or substitute zero. In a plan, compare only if **every**
running interval has an explicit distance. Walking intervals do not need a distance.

For a run dated D, the window covers local calendar days D−30 through D−1. Exclude all
runs on D. Show its dates, the logged run count, distinct running days, missing distances
and an expandable list of the underlying runs. Days without entries remain unknown.
The user can explicitly confirm that every run in the entire window was logged, or withdraw
the confirmation. This is possible on D or later. A future plan cannot have confirmed
coverage in advance. The confirmation applies to the window and its exact set of run
identities, dates and distances. Changing these inputs invalidates the match.

Show no percentage when the current running distance is missing, the window is empty,
any running distance in it is unknown or nonpositive, or coverage is unconfirmed.
Otherwise choose the **longest single run** in the window, using the most recent date
in a tie. With reference R and current or planned distance D in metres, show the reference
date and distance, signed difference (D − R) / 1,000 km and 100 × (D − R) / R percent.

Only D > 1.10 × R adds brief context from the
[Frandsen et al. cohort study, BJSM 2025](https://bjsm.bmj.com/content/59/17/1203)
([abstract](https://pubmed.ncbi.nlm.nih.gov/40623829/)). The association in 5,205 runners
concerned single-session distance and overuse injuries. It supplies neither an individual
prediction nor a threshold for running minutes. The exact window and explicit coverage
confirmation are app conventions. A 5,500 m run after 5,000 m is +0.5 km and +10%.
Only a longer run adds the study context.

## Additional details and planning help

Jump contacts and descent in metres are optional non-negative whole numbers. Surface
is optional free text. Blank removes a value and zero is retained. The manual descent
remains independent of a sensor-derived profile. These entries do not feed a load score.

An optional disclosure on the Plan tab summarises
[Schumann et al., Sports Medicine 2022](https://doi.org/10.1007/s40279-021-01587-7).
The review of 43 studies found no clear average disadvantage for muscle growth or maximal
strength. Smaller gains in explosive strength were more apparent for combined sessions.
Three hours describes the separation used in the subgroup comparison. It is not a
minimum required by Athlete or an alert criterion.

## Storage and reference tests

The existing Room settings table and full backup carry the following versioned keys.

| Key | Content |
| --- | --- |
| `running.limits.v1` | JSON array with ID, measure, maximum in days, whole minutes or metres, dates and note |
| `running.comparison.v1` | Visibility flag, enabled by default |
| `running.coverage.v1.<date>` | SHA-256 digest of the reference window, URL-safe Base64 without padding |
| `training.extras.v1.<kind>.<id>` | JSON with optional `jumps`, `descentM` and `surface` |

A write checks the finished owner in the transaction. Clearing all fields removes the key.
Deleting a training removes its details in the same transaction. The kind distinguishes
strength and endurance IDs. No raw tracks or duplicate log entries are stored in settings.

Reference implementation in [Running.kt](../../app/src/main/kotlin/malteish/athlete/training/Running.kt).
Synthetic examples and Room integration tests in
[RunningTest](../../app/src/test/kotlin/malteish/athlete/training/RunningTest.kt) and
[TrainingSettingsTest](../../app/src/test/kotlin/malteish/athlete/data/TrainingSettingsTest.kt).
