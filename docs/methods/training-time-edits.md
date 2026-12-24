# Method sheet for training time corrections

## User action

Open a finished training in history or the finish summary and select **Correct time**.
Enter elapsed hours and minutes, including pauses, or select the end date and time in the
training’s original time zone. The preview shows the old and new end and elapsed duration.
Suggested times come from the last recorded set, movement or valid pulse when available.
Nothing changes until **Save**. **Restore original duration** followed by **Save** returns
to the exact original millisecond.

When extending a manual entry, the preview warns if the extra time overlaps another completed training. The user can still save the edit.

A recording can only be shortened within its original duration. A manual entry may
also be extended, up to 24 hours and subject to the same clock tolerance as entry creation.
For ambiguous or missing local times during a daylight saving transition use elapsed
duration. A correction never moves the start or changes the calendar day assigned to a training.

## Scope and calculation

- Editing a single movement leaves its parent’s duration unchanged. Shortening a whole
  training also limits each movement and pulse recording. The end must be after the start
  of every movement. Split the training first if a later movement belongs elsewhere.
- Confirmed sets still count, including sets logged after the new end. The preview warns
  about these. The duration of each strength block stops at the corrected end.
- Active time is the sum of the recorded active intervals clipped to the corrected end.
  A manual session has one interval. For example, a 12-hour recording corrected to 2 hours
  with a 30-minute pause inside the new window has 90 active minutes. At RPE 6 the
  endurance load is 540 AU. The rating and its entry time stay unchanged.
- Track, pulse, RR, machine data and GPX use the corrected window. An explicit distance
  remains authoritative. If the sole surviving outdoor distance is a cached total with
  no GPS fixes, that value is preserved. No partial distance can be inferred from it.
- Stored programme assignments and plan weeks keep their original activity identifiers.
  Reports and weekly volume use the new summary and corrected activity durations.

## Recovery and persistence

A single Room transaction checks the preview again and writes the effective end, dependent
records and derived summaries. The original sensor rows, events and training spans stay
intact. A background refresh for an old duration cannot replace a newer summary.
The setting keys `time.v1/strength/<id>` and `time.v1/endurance/<id>` store
`start:originalEnd:chosenEnd` in UTC milliseconds. A movement’s individually chosen end
survives a parent correction and its reversal. Full backups include these markers. Deleting
a training removes them. Data exports include effective figures. Resuming or restructuring
a corrected training requires first restoring its time and any independently edited movements.

Reference tests are `TrainingTimeEditTest`, `TrainingTimeStoreTest`, `CorrectedWindowTest`,
`DatabaseDumpTest` and `SummaryRefreshTest`.
