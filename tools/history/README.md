# Training history and journal

[Deutsche Anleitung](ANLEITUNG.md) · [Katalog](KATALOG.md) · [Beispiel mit eigenen Übungen](beispiel.json)

In Athlete, open **Profile → Data and backup → Training history and journal**. Choose a UTF-8 JSON file (maximum 8 MiB), check the counts, then tap **Import**. The app reads the file locally. Keep a backup before importing a large archive. Split larger files between sessions and keep the IDs stable.

This example imports a run, a strength session without times and a journal entry covering two days.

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

See the [v1 schema](athlete-history-v1.schema.json) for all fields. Omit unknown values. Supply an empty sessions array for a journal-only file. Use a unique ID across both lists. From Athlete 0.28.0, define local exercises in an optional top-level `exercises` list. Give each a unique `local:` ref, name, profile and optional loadConvention (total by default, or per_side). All definitions are imported with the workouts. Matching definitions reuse existing exercises. Any difference in these fields rejects the file. A local reference without a definition must already exist on the device. Times use the session time zone when supplied, otherwise the file time zone. The app rejects ambiguous or nonexistent clock times during daylight saving changes and complete sessions ending in the future.

- With a start time and duration, sessions become manual workouts and update the training log and plan. Endurance defaults to indoor if outdoor is absent. Inline skating uses the Other category with inline_skating in the note. Original sport names and any strength indoor/outdoor flag also go in the note. Set confirmation times record import time.
- Strength workouts count by date even without a start or duration. Known durations count independently. Missing durations and time-based load stay unknown. Reimport the unchanged source file to promote calendar-only strength sessions from 0.27.0.
- Endurance sessions missing either time field appear only in the calendar. Journal entries appear every day through the inclusive end date. Neither affects totals. Use the month shortcuts to find old entries. Removing a calendar entry removes its entire range.
- Repeating the same ID and source content skips the record, even after local edits. Changing the content under an imported ID rejects the entire file. To replace an entry, first remove it in Athlete. Different IDs are independent, even when dates and times match. Full backups include import identities and calendar entries.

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

Exit codes are 0 for no errors, 1 for invalid input and 2 for setup or file access failures. Warnings about local exercises do not fail validation. Built-in profiles reflect Athlete 0.28.0. Update the profile table when the app catalogue changes. The checker validates profiles defined in each file and compares definitions across files. It cannot verify definitions or conflicts on the phone. It does not import data.

Run tests with `python3 -B -m unittest -v` in the same environment.
