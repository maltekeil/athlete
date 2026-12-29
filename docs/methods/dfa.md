# DFA α1 during an incremental exercise test

Version 1 · 2026-12-24 · [Dfa.kt](../../core/hrv/src/main/kotlin/malteish/athlete/hrv/Dfa.kt)

The plot describes short-term correlation in successive beat intervals. The optional estimates show heart
rates associated with two proposed HRV thresholds. There is no blood lactate or gas exchange measurement,
no claim of individual agreement with LT1 or LT2. Zones change only when the athlete adopts the estimates. The guide lines at
0.75 and 0.50 are named LT1 and LT2 after the thresholds they are meant to approximate.

## Exercise and input

Under Tests, choose a previous recording with RR data, or start a guided running or cycling test. Use a
live RR stream from a connected strap. The H10 internal-memory import contains heart rates only. The guided
option uses the standard recorder and stores the marker `dfa-v1` on its start event. Ordinary interval
programmes of the same length remain ordinary recordings.

The app suggests ten minutes of easy warm-up and eight two-minute stages. Begin easy, increase the speed or
power by a similar small amount at each transition and keep effort steady within each stage. Stay below maximal
effort and stop if unwell. Ending early is possible. This schedule is a product choice. The protocols, step
lengths, instruments and analysis methods in the studies below vary. This precise workflow has no clinical
validation.

Choose 2–60 min of elapsed time. The guided preset uses active minutes 10–26 mapped back to elapsed time,
clamped to the effective end, including any retrospective correction. The manual option first shows only
the curve unless the athlete confirms progressively increasing effort. A range spanning a pause can show
a curve with gaps but cannot show a threshold. Results are recomputed from original notifications on demand.
The time range and its confirmation are temporary view state. This avoids stale estimates after an edit.
The shared HRV eye hides the results, including the table.

## Windows and quality

1. Read notifications within the selected half-open range, preserving receipt time, contact status and
   RR order. One tick is 1000/1024 ms. Apply [RR correction v4](rr-correction-and-hrv.md) once to the
   selection using the recording's active spans. For exercise only, the floors for the beat-change and
   median-deviation thresholds are both 5% of the local median. These are lower bounds for the adaptive
   thresholds. The ordinary HRV and morning measurement defaults stay unchanged.
2. Use 120 s windows, starting every 5 s. Place each plotted point at the centre. Beat timestamps determine
   membership in the half-open window. The sequence within each window follows beat order. HR in bpm is
   60000 divided by the mean corrected interval in ms.
3. Count changed, removed and unjudgeable short-segment raw intervals once per received interval. Divide by
   the number of received intervals in the window. Above 5% discard the window. From 3% through 5% mark it
   for display only. Do not join spans or interpolate missing curve points. Require one valid segment,
   118–122 s of corrected intervals, at least 200 corrected intervals and non-degenerate fluctuations.
   The 200-beat gate can exclude early low-intensity stages even with a good strap signal.
4. The table shows each full two-minute range relative to the recording start. The CSV keeps its midpoint
   in milliseconds. Both give α1, mean HR, NN count, percentage and quality.
   The status states why a point was marked or omitted. Availability and the analysis are independent of
   stored zone settings.

## Live view

The **DFA α1** page shows current heart rate separately from the mean heart rate calculated from the corrected
intervals in the latest two-minute α1 window. Both live and test charts use 40% of the window height (260–460 dp).
The left axis shows α1. The right axis shows mean pulse at the same window centres, with the same gaps.
The pulse scale covers at least 10 bpm and stays fixed when zooming horizontally. The 1, 5 and 10 minute
buttons initially show the period ending at the latest point. When zoomed, they keep the centre in view.
Both curves pan and zoom together. Double-tap to reset.

Green marks α1 above 0.75, orange above 0.50 through 0.75, and red at or below 0.50. These are reference values.
For windows with 3–5% corrections, the live status displays uncertainty and the percentage corrected in
place of the reference range. Live, chart selection and table show the same window mean to one decimal place. The page uses the
same correction and quality rules as analysis from the start of the recording. It shows no threshold estimate.

- A window is calculated once and then kept. It waits for 5 s of later beats and sees 60 s of earlier ones, because
  the correction compares each beat with its neighbours. An analysis of the finished recording sees all beats, so
  single values can differ slightly.
- The first value takes a little over two minutes. A value describes the two minutes before it. In the curve it sits
  at their centre.
- A pause or gap interrupts the curve until two uninterrupted minutes have passed. During a pause, without a current
  heart rate or without a new window for 25 s, the reason is shown instead of a number.
- The curve is calculated from stored notifications while the page is visible. Opening it late or continuing an
  interrupted recording shows the whole curve.

## Numerical definition

Use the sequence of corrected intervals x in beat order. Subtract the smoothness-priors trend
`(I + 500² D₂ᵀ D₂)⁻¹ x`, where each row of D₂ contains the second difference `[1, −2, 1]`.
The implementation solves the banded system by Cholesky factorisation. Centre the residuals and take
their cumulative sums to get the integrated profile.

For each integer size n from 4 through 16, partition the profile into complete non-overlapping boxes
starting from the left and again from the right. Fit a straight line to each box by least squares.
F(n) is the square root of the mean squared residual over both partitions. The slope of ordinary
least squares on the 13 pairs `(ln n, ln F(n))` is DFA α1. A constant sequence or invalid fluctuation
has no reported exponent.

## Optional estimates and limitations

Treat 0.75 (HRVT1) and 0.50 (secondary HRVT2) independently. The following conservative acceptance rules
are app choices, not validated clinical cut-offs.

- At least six clean windows and at least 80% clean overall. Require exactly one downward crossing in the
  displayed curve. Both crossing neighbours must be clean and consecutive. A recrossing, including in
  a marked window, invalidates the estimate.
- Fit the contiguous clean run around the crossing with α1 between 0.35 and 1.10. Require at least six
  windows, at least two on each side including the bracketing pair, a point strictly below the cut,
  no plateau at the cut, a net increase of at least 8 bpm and a net α1 decrease of at least 0.12.
- Fit `α1 = a + b × HR`. Require b below zero and R² of at least 0.60. Report `(cut − a) / b` rounded
  to whole bpm only within the first-to-last HR range of the fitted run. Never extrapolate.
- The windows overlap heavily. The count is not an independent sample size. R² describes fit, with
  no implication of physiological accuracy. A separate talk test may add context. Conversation during
  the ramp can change breathing and beat variability.

## Adopting the estimates as zones

Below the estimates, **Use as heart rate zones** shows the present and the new zones of the sport side by side. Confirming
stores a new zone set valid from today, with the recording's date as its source. Zone 2 ends at the estimate for 0.75
and zone 4 at the one for 0.50. The rule is in [heart-rate zones](hr-zones.md#zones-around-measured-thresholds).
Live values never move zones: relating α1 to a heart rate needs steadily rising effort and a clear crossing.

## Independent numerical examples

Run [dfa-reference.py](../research/dfa-reference.py) with Python 3.10 or later. It builds the dense matrix
from individual second differences, performs pivoted Gaussian elimination and uses standard-library linear
regression on forward and reversed boxes. The two synthetic fixtures in
[DfaTest.kt](../../core/hrv/src/test/kotlin/malteish/athlete/hrv/DfaTest.kt) yield α1 **0.7081589905**
for 240 RR ticks at a mean 120.18094 bpm, and **0.8172043852** for 251 intervals with a linear drift and
two sinusoids. A separate synthetic series with HR increasing from 120 to 170 bpm and α1 decreasing by
0.0125 per bpm from 1.0 gives 140 and 160 bpm. These examples verify calculations, not physiological validity.

## Evidence

- [Rogers et al., 2021, first threshold](https://pmc.ncbi.nlm.nih.gov/articles/PMC7845545/) and
  [second threshold](https://pmc.ncbi.nlm.nih.gov/articles/PMC8167649/) motivate the two proposed crossings.
- [Rogers and Gronwald, 2022](https://pmc.ncbi.nlm.nih.gov/articles/PMC9124938/) discuss measurement,
  artefacts and application in endurance exercise.
- The [2024 systematic review and meta-analysis](https://pubmed.ncbi.nlm.nih.gov/39379776/) covers
  multiple HRV methods. Group-level findings cannot establish an individual's lactate thresholds.
- A [2026 four-minute-stage cycling study](https://pubmed.ncbi.nlm.nih.gov/41699863/) in 21 trained
  men found poor agreement of HRVT1 with LT1 and VT1. Agreement was stronger for HRVT2 on some measures,
  with wide individual limits. Those results do not validate this two-minute-stage app protocol.
