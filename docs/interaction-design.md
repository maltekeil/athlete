# Athlete interaction design

| Area | Primary actions | Details |
| --- | --- | --- |
| Start | Open the morning measurement. One training card continues the running training, starts today's appointment or repeats the last training, and names where it comes from. "New training" opens the exercise picker, "Templates" everything else. | A plain week row, weighing, interrupted recordings and backup problems. |
| Plan | Select a day in the plan's current week. Open a dated appointment or a flexible weekly quota. | Weekly volume, goals, phases, calendar, plan changes and export. |
| Insights | Open the timeline, latest completed training, morning trend and comparison with notes. | Strength progress, endurance history, tests, benchmarks, training load and day records. |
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

In intervals the current step, its remaining time and the next step come first. Otherwise the live screen groups current, average and peak heart rate above the stopwatch. The average and peak cover active periods. Outdoor sessions also show distance and pace. Total elapsed time appears after a pause. **Keep the screen on** and the heart rate switch are in the menu. The screen option works while this view is visible, including during a pause. Pause and resume stay in the same position. Within a training, finishing a movement returns to the training list without asking. A recording started from a plan asks first and then opens its post-session entries.

The zone strip uses the saved boundaries for the sport and the local day the session started. Without them, the setup button opens the editor with both fields filled in. Tap the strip to change the live target from zone 2 to another zone. The choice leaves the stored boundaries unchanged. The tall segment and text identify the current zone. Outside the target, the number shows how many beats per minute separate the pulse from the nearest edge. If the signal drops out, the target stays visible while the current zone and difference clear.

The training page is one list. Every exercise is a card that folds independently. A folded card shows the next set with its prefilled values and a 56 dp check button that confirms exactly those, so a circuit of any size takes one tap per exercise. If a value is missing or invalid, the check opens the card. An open card shows last time, today's sets as chips, weight and reps side by side, the confirmation, the rest time and undo. The fields stack when the width divided by the font scale falls below 300 dp. After saving, the list compensates for the change in height so the next set can be confirmed at the same spot.

A handle reorders the cards; the same moves are available as menu items and accessibility actions. Set kinds, note, history, copying last time's sets, supersets, changing and removing are in the card's menu. Pause, heart rate, training note, body weight and deletion are in the page's menu.

The next set keeps the most recently confirmed weight and repetitions for that exercise. Exercise times need no buttons: the time since the last boundary belongs to the exercise whose set is confirmed. A new weight record triggers a brief banner and confetti.

"Finish training" asks nothing and opens a summary with a comparison, exertion in one row and a note. All of it is optional and saved at once. "Keep training after all" reopens the same training and counts the time in between as a break. Corrections and forgotten sets are reached from the summary and from the history.

The training's heart rate switch keeps the user's choice across exercises in the current workout. A training pause suspends recording. The app bar shows a recent pulse or a signal status while scrolling. A movement has its own switch.

## Accessibility

Exercise cards and other grouped controls share a continuous outline. The outline must reach a contrast of at least 3:1 against both the page and the card. The contrast tests use the tile style from the app's Material color scheme in all three themes.

Status and selection have text or symbols as well as color. The morning shortcut is a separate touch target of at least 48 dp. A compact layout gives it its own line at large text sizes. Rating rows expose their selection state to screen readers. Scrollable content is independent of the primary completion controls, and live countdown ticks do not trigger repeated screen reader announcements.
