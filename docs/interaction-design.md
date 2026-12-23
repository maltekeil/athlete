# Athlete interaction design

| Area | Primary actions | Details |
| --- | --- | --- |
| Start | Open the morning measurement. One training card continues the running training, starts today's appointment or repeats the last training, and names where it comes from. "New training" opens the exercise picker, "Templates" everything else. | A plain week row, weighing, interrupted recordings and backup problems. |
| Plan | See one week day by day: finished trainings and what is due. Start today's entry, put a template on an empty day, start a weekly quota. | "Templates" and "Whole plan": plans, import, goals, phases, calendar, weekly volumes, comparisons and export. |
| Insights | See the week, strength and movement at a glance. Open a training day, an exercise, the movement history or one of the last trainings. | One plain list: tests, benchmarks, training load, day records, body, nutrition and the morning trend. |
| Profile | Check the chest strap, heart rate zones and backup status. | Morning protocol, permissions, storage, strength data and help. |

Profile opens from the top right of each tab. On Start, the palette beside Profile opens a menu with Dark, Light and Pink. The selection applies immediately and stays on this device. Dark is the default. Pink uses the same pink background on regular pages, during endurance recording and during the morning measurement.

On Plan and Insights a shared control above the tabs resumes an active recording, workout or morning measurement. If activities overlap, one control reveals the available choices. Returning from a linked screen preserves the parent screen's selection.

## Morning measurement

On Start, the morning row always opens preparation or today's saved result. A separate Start button is available when today's result is absent, the protocol is loaded, heart rate is streaming and contact has no reported loss. The button rechecks the recording and sensor state after the notification prompt and opens the measurement screen as the service starts. A strap without contact reporting can be ready on the strength of its heart rate signal.

Preparation shows a central pulse button when ready. When contact is lost, the same region explains how to adjust the strap and updates with the next signal. Bluetooth, access and setup issues link to the device controls. The guide and protocol options open in place.

During recording, a ring frames the single countdown to the end of the measurement. The current phase, posture and breathing guidance are visible while raw values and the RR trace are optional. Cancelling requires confirmation.

The result puts its technical status and time above the optional rating. The five face rows pair a number with a word. The selected row has a check and a violet accent. Tapping saves the rating. Clear removes only that rating. Notes and measurement details open inline. The app-wide eye hides the results' measurements and charts while status and the self-report remain available. A measurement that cannot be used has a reason and a retry action. The bottom button is always available. It returns directly to Start, or back to the trend when the result was opened there. The menu exposes retry, protocol changes and deletion with confirmation.

## Training

There is only "a training". Movements and exercises share one picker, with the recently used ones on top. The setup of a movement starts with last time's choice. Roles such as warm-up are not asked for. A missing strap is a small neutral hint.

In intervals the current step, its remaining time and the next step come first. Otherwise the live screen groups current, average and peak heart rate above the stopwatch. The average and peak cover active periods. Outdoor sessions also show distance and pace. Total elapsed time appears after a pause. **Keep the screen on** and the heart rate switch are in the menu. The screen option works while this view is visible, including during a pause. Pause and resume stay in the same position. Within a training, finishing a movement returns to the training list without asking. A run started from a plan appointment or a weekly quota is such a training too, so strength exercises can follow.

The zone strip uses the saved boundaries for the sport and the local day the session started. Without them, the setup button opens the editor with both fields filled in. Tap the strip to change the live target from zone 2 to another zone. The choice leaves the stored boundaries unchanged. The tall segment and text identify the current zone. Outside the target, the number shows how many beats per minute separate the pulse from the nearest edge. If the signal drops out, the target stays visible while the current zone and difference clear.

The training page is one list. Every exercise is a card that folds independently. A folded card shows the next set with its prefilled values and a 56 dp check button that confirms exactly those, so a circuit of any size takes one tap per exercise. If a value is missing or invalid, the check opens the card. An open card shows last time, today's sets as chips, weight and reps side by side, the confirmation, the rest time and undo. The fields stack when the width divided by the font scale falls below 300 dp. After saving, the list compensates for the change in height so the next set can be confirmed at the same spot.

A handle reorders the cards; the same moves are available as menu items and accessibility actions. Set kinds, note, history, copying last time's sets, supersets, changing and removing are in the card's menu. Pause, heart rate, training note, body weight and deletion are in the page's menu.

The next set keeps the most recently confirmed weight and repetitions for that exercise. Exercise times need no buttons: the time since the last boundary belongs to the exercise whose set is confirmed. A new weight record triggers a brief banner and confetti.

"Finish training" asks nothing and opens a summary with a comparison, exertion in one row and a note. All of it is optional and saved at once. "Keep training after all" reopens the same training and counts the time in between as a break. Corrections and forgotten sets are reached from the summary and from the history.

The training's heart rate switch keeps the user's choice across exercises in the current workout. A training pause suspends recording. The app bar shows a recent pulse or a signal status while scrolling. A movement has its own switch.

## Plan and templates

The Plan tab is a week. With a plan it is the plan's own week, which can be shorter than seven days; without one it runs from Monday to Sunday. Arrows step to other weeks. Each day lists finished trainings by what was done, then what is due. Plan appointments and templates with a day look the same. Only today's open entries have a Start button. Tapping an entry opens it. An empty day from today on has a plus that puts a template there. If the plan has weekly quotas, they stand above the days as "1 of 3".

An appointment is shown by its training once that is finished. A template counts as done on a day when a finished training was started from it that day. This is only what the page shows; it never changes how plans and quotas count.

All templates share one list with start, edit and days. Older strength templates open in their own editor and cannot hold days, so giving one a day saves a copy. New templates and "Save as template" include movements. The editor uses the same picker and handle as the training page, the plan's step editor for a movement's programme, and a month in which days are tapped on and off.

Weekly targets are chosen from a list and get a number. Names the app does not know are shown and kept. Time zones are not asked for: new entries use the device's zone, stored ones keep theirs.

## Insights

Three cards answer how the week went, whether the lifts went up and how running is going. They describe and never judge: no targets, streaks or advice. The small charts have no gestures. Values and dates are in the text beside them, and tapping opens the existing detailed view.

The week card has a bar for each day with its minutes above it. The whole column is the touch target. If a day has more than one training, a menu asks which one to open. Arrows step through earlier weeks, back to the first training. The strength card has a line for each of the three exercises done last. The movement card shows weekly minutes; one week alone is written as text without a chart.

A card without data is left out, and its detailed view then appears in the list below. Rows for trainings name the exercises and movements, in the history as well.

## Accessibility

Each chart has a spoken summary: one per training day in the week card, first and latest value for an exercise, and every week with movement in the movement card.


Exercise cards and other grouped controls share a continuous outline. The outline must reach a contrast of at least 3:1 against both the page and the card. The contrast tests use the tile style from the app's Material color scheme in all three themes.

Status and selection have text or symbols as well as color. The morning shortcut is a separate touch target of at least 48 dp. A compact layout gives it its own line at large text sizes. Rating rows expose their selection state to screen readers. Scrollable content is independent of the primary completion controls, and live countdown ticks do not trigger repeated screen reader announcements.
