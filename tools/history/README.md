# Training history and journal

[Deutsche Anleitung](ANLEITUNG.md) · [Katalog](KATALOG.md) · [Beispiel mit eigenen Übungen](beispiel.json)
[CSV für den Trainingsimport](CSV.md) · [Leere Vorlage](vorlage.csv) · [Ausgefülltes Beispiel](trainingsverlauf.csv)


The [format specification](ANLEITUNG.md), [schema](athlete-history-v1.schema.json), exercise catalogue and checker describe Athlete history v1 independently of any app release. The checker reads files locally. A successful check does not establish compatibility with a specific importer.

This example describes a run, a strength session without times and a journal entry covering two days.

```json
{
  "format": "athlete-history",
  "schemaVersion": 1,
  "timeZone": "Europe/Berlin",
  "sessions": [
    {"id":"run-1", "date":"2020-05-01", "sport":"running", "startTime":"09:30:00", "durationSeconds":1800, "distanceMeters":5100, "outdoor":true},
    {"id":"gym-1", "date":"2020-05-02", "sport":"strength", "exercises":[
      {"exercise":"athlete:bench-press", "sets":[{"reps":8, "load":{"value":42.5,"unit":"kg"}}]}
    ]}
  ],
  "journal": [
    {"id":"note-1", "date":"2020-05-03", "endDate":"2020-05-04", "note":"Rest days"}
  ]
}
```

See the [v1 schema](athlete-history-v1.schema.json) for all fields. Omit unknown values. Supply an empty sessions array for a journal-only file. Use a unique ID across both lists. Define local exercises in an optional top-level `exercises` list. Give each a unique `local:` ref, name, profile and optional loadConvention (total by default, or per_side). From Athlete 0.34.0 on, a definition may also name its `variantOf`, `category`, `primaryMuscles` and `secondaryMuscles`. Older app versions reject files with these fields. Include each local definition once per file for independent validation. The same ref must have the same definition across files.

For endurance, supply the known duration in seconds even if the start time is unknown. A one-hour ride uses `"sport":"cycling","durationSeconds":3600`. Use `inline_skating` for skating. Omit an unknown `startTime`. Midnight is an actual start time. Athlete 0.28.0 kept rides without start times in the calendar only. Reimport the unchanged file after updating to include those rides in statistics.

Without a duration an entry still counts as a session from Athlete 0.33.0 on. It is only missing from time totals. A start time without a duration stays in the calendar only. For `"sport":"other"`, `sportName` becomes an activity of that name in the app. List it in an optional top-level `activities` array to set whether it counts as training, for example `{"name":"Ice bath","countsAsTraining":false}`. An activity with the name of an own exercise is the same thing as that exercise, so its sets are not strength. Activities already in the app keep their switch. Older app versions reject files with `activities`.

A strength session with a date counts as a workout even if the start or duration is missing. Omit unknown times. Never infer total duration by adding set durations. Set distances belong in individual sets. An aggregate distance without known splits can be preserved in the exercise note.

## Offline checker

Check one or more UTF-8 Athlete history v1 documents offline. Keep the schema next to the checker.
From this directory, with Python 3.10 or later and a user account, run the following commands.

```sh
python3 -m venv .venv
.venv/bin/python -m pip install -r requirements.txt
.venv/bin/python check_history.py history.json
```

On Windows use `py -m venv .venv` and `.venv\Scripts\python.exe`. Pass several filenames together to detect duplicate IDs across files. The checker reads the input without changing it. It reports the first syntax error per file and collects independent validation errors for parseable files.

`history.json:48:13 $.sessions[2].exercises[0].sets[1].reps` identifies line 48, column 13, third session, first exercise, second set. Missing fields point to the containing object. Lines and columns start at 1, array indices at 0.

Exit codes are 0 for no errors, 1 for invalid input and 2 for setup or file access failures. Warnings about local exercises do not fail validation. Built-in profiles are listed in KATALOG.md. Update the profile table when the app catalogue changes. The checker validates profiles defined in each file and compares definitions across files. It cannot verify definitions or conflicts on the phone. It does not import data.

Run tests with `python3 -B -m unittest -v` in the same environment.
