# Stage 2 acceptance: device test protocol

Covers the stage 2 acceptance criteria (spec 11): "a workout with a superset, a decimal load and a mis-confirmation,
without data loss; export → import round trip gives the same data". The logic is covered by unit tests
(`./gradlew :core:strength:test :app:testStableDebugUnitTest`: `StrengthTest`, `FormatDocsTest`,
`StrengthMappingTest`, `MigrationTest`, `DatabaseDumpTest`). The tests below check the screens, the process lifecycle
and accessibility (spec 6), which need a phone.

## Setup

As in [stage 1](acceptance-stage-1.md#setup): a stable debug build, `adb`, `sqlite3`. Record the build and app
version. Use only invented values. Put results in a copy of this file under `docs/acceptance/`.

## 1. Live workout with superset, decimal load and Undo (spec 3.2, 11)

1. *Training → Strength → Start empty workout*. Add *Bench press* and *Barbell row*; link them as a superset.
2. Bench press: confirm 3 sets, one with load `42,5` (decimal comma) and one with `41.25`.
   Expect: the loads show exactly as typed, the timer *since last set* restarts at each confirmation.
3. Confirm a row set. Keep both cards open and check for *Undo* beside each timer. Undo the last bench set.
   The bench input should show its values and the row set should still count. Restore the bench set under
   *Removed sets*. Check that the input has no duplicate pending row and the correction can be revoked.
4. Tap the middle bench set and change its reps. Check the value and the correction time. Open the same
   set with the keyboard up and use *Delete set*. The other two sets should remain in order, without
   leading numbers. Restore the deleted set and check its position. Repeat after finishing the workout.
5. Add an own exercise from the picker (search a name that does not exist → *Create*), confirm a set with an
   assistance (negative) load for a body-weight exercise.
6. Swipe the app away from recents mid-workout, open it again. Expect: *Continue workout* with every confirmed set.
7. Finish, then open the workout from *History*. Add a forgotten set. Expect: marked as added later.
8. Copy the database (`run-as`), check: `strength_set` rows are never changed — each correction is its own
   `strength_correction` row.

### Record celebrations

1. Use an exercise whose best previous workout had three sets of 90 kg × 3. Match all three and check
   that there is no celebration. Add two more identical sets. Expect one celebration each at four and five.
2. With the previous top load still at 90 kg, confirm three sets of 95 kg × 3. Check for a weight record
   followed by two set records. Confirm the last two quickly enough for the banner to still be visible.
   Confetti should restart for each new record. Reopening the workout should be quiet.
3. Repeat with a per-side exercise. Check its unit label. Mark a set as warm-up or withdraw it and check
   that the next count reflects the correction. Editing and restoring should never start a celebration.

## 2. Next workout: last time, template, progress (spec 3.2, 3.8)

1. *Save as template* from the finished workout. Start the template. Check the first set and note against
   the last workout and verify the superset. Change six reps to three and lower the load. Confirm the set.
   The next input should keep three reps and the lower load. The old values remain visible for comparison.
2. Open an exercise from the workout (or *Exercises*). Expect: personal bests, a progress chart once there are two
   workouts, all sets grouped by workout, the instruction with its source and licence line.

## 3. Export → import round trip (spec 4, 11)

1. *Profile → Strength data → Export JSON*; also *Export CSV* and open it in a spreadsheet.
2. Clear app data (or a fresh install), *Import* the JSON. Expect: the same workouts, sets, corrections, templates
   and own exercises. Import the same file again: "nothing new", no duplicates.
3. Edit one set value in the file and import: expect a `conflict` error report and nothing stored.

## 4. Large text, wet hands, screen reader (spec 6)

1. Font size and display size at maximum: run test 1 steps 1–3. Expect: nothing cut off, the confirm button
   reachable without scrolling sideways.
2. With TalkBack: every −/+ button, the confirm button, Undo and the set rows are announced with a meaning.
3. Gloves or wet fingers: the confirm and −/+ buttons hit reliably.
4. In Dark, Light and Pink, check the full outline of each exercise against both the page and the card fill.
   The controls and confirmation that belong to one exercise must share that outline.

### Keeping a set under the finger

1. Start a free workout with a pull-up. Enter a negative load and a repetition count. The short load label,
   repetitions, markers and confirm button should be together, before exercise notes. No fixed confirm bar.
2. With the keyboard closed, confirm three sets at the same screen coordinates. Include the first set, when
   the timer appears. Verify the brief saved state, one stored set per tap and the next button's position.
   Scroll manually to a different position, focus the reps field and repeat with the keyboard open.
3. Finish, start another workout with the same exercise and copy the previous sets. Check that the button is
   under the first pending set, including after an edit. Confirm through the last copy into free entry.
4. Add dips and a third exercise. Inspect the other rows without changing the running exercise. Open the two
   bodyweight exercises in parallel. Change the load on one and the reps on the other. Alternate confirmations,
   inspect the third row and return. Check the two drafts, counters and clocks independently.
5. Enable strength heart rate, scroll to the inputs and change exercises. The title bar should keep showing
   either a fresh reading or a missing signal. End the last exercise, start another, pause and resume the
   workout. Check that the manual choice survives. Switch it off, change exercises again and start another
   free workout. With a real strap check that movement and strength recordings never duplicate the pulse.

## 5. Repeat a selected workout

1. Finish five workouts with different loads for the same exercise. Include a warm-up, a superset, a corrected
   set, a withdrawn set and a note in the second most recent workout. Leave one exercise unused.
2. From Start → Strength → Repeat a workout, check the dates of 1–4, then use Older and Newer to reach 5 and
   return. Select 2. Compare the preview with the recorded values. Cancel and check that no new workout exists.
3. Select 2 again and start. Expect the performed exercises in order, the superset and the note for reference.
   No sets should be logged yet. Check the warm-up flag and corrected values against workout 2. The withdrawn
   set and unused exercise should be absent. Change and confirm a load and reps. Reopen the app and continue.
   The comparison should still come from 2. The input should keep today's load and reps. Check that an extra
   set is available after the suggested sets.
4. Finish and repeat 1. Its proposals should reflect the new values. The previous workouts and saved templates
   should be unchanged. Check that the old dated plan assignment was not copied.
