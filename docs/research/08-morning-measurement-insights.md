# 08 – What the morning measurement can tell

Follow-up to [report 02](02-hrv-sleep-recovery.md). Report 02 covers how to measure. This one asks which statements
the stored data (resting heart rate, RMSSD, note, feeling, training log) can support, and how to compute them.

Status: research, 2026-12-23. Of the proposals in section 3, the wider range (1), the usual resting heart rate of a
morning (2, without RMSSD) and the long view of resting heart rate (3) were adopted; the
[method sheet](../methods/morning-measurement.md) is authoritative for them. Comparing mornings by a word in the notes
(4) was dropped: it would take years to collect enough cases. Items 5 and 6 are not planned. Studies marked (A) were
read as abstract only, (F) in the relevant full-text passages. "Simulated" and "calculated" are our own figures.

## Summary

| Question | Answerable? | Computed from | Earliest |
|---|---|---|---|
| Is my endurance base changing over months? | **Yes, best use** | Resting HR first, ln RMSSD second: 4-week mean against an earlier 4-week mean | 8 weeks |
| Is something unusual today? | **Partly**: large disturbances only, never the cause | Today's resting HR and ln RMSSD against the personal range | 4 weeks |
| Have the last days been unusual? | **Partly**: direction has no fixed meaning | 7-day mean against the personal range, shown with training load | 4 weeks |
| How do I react to alcohol, short nights, hard sessions? | **Yes, in retrospect**, if the effect is large or repeated often | Mornings with against mornings without the factor | 5–40 mornings with the factor |
| Am I back to normal after an infection? | **Partly**: "not back yet" is meaningful, "back to normal" is no clearance | Resting HR first, then ln RMSSD, against the time before the infection | 4 weeks of data before it |
| Should I train hard today? | **Weakly**: similar results with fewer hard days | 7-day mean inside the range | 4 weeks |
| Are my muscles recovered from strength training? | **No** | – | – |
| Will I get ill or injured? | **No** | – | – |

## 1. Evidence

**Size of typical effects.** Altini & Plews 2021 (F; 28,175 app users, 9 million morning measurements):

| Factor | Resting HR | RMSSD | Effect size HR / RMSSD |
|---|---|---|---|
| Hard against easy day before | +1.3 % | −4.6 % | 0.38 / 0.36 |
| High alcohol intake | +6 % | −12 % | 0.97 / 0.55 |
| Sick | +6 % | −10 % | 0.97 / 0.47 |

RMSSD moves more in percent but also fluctuates more. For illness and alcohol, **resting HR is the clearer signal**.
The authors call HRV sensitive but not specific: the value does not reveal the cause.

**Long-term adaptation.** Endurance training lowers resting HR by 2.7–5.8 bpm on average; strength training had no
significant overall effect (Reimers 2018, F). In 10 runners who responded to training, weekly means tracked
performance changes (|r| about 0.6–0.8); isolated days did not reliably (Plews 2013, A). At least 3 valid days per
week are needed (Plews 2014, A). Training that improves performance raises RMSSD slightly (Bellenger 2016, A).

**Overload is ambiguous.** In functionally overreached athletes the weekly mean HRV *rose* (SMD 0.81, 95 % CI
0.35–1.26), while isolated values showed no significant change (Manresa-Rocamora 2021, A). In one athlete with
non-functional overreaching it fell (Plews 2012, A, n = 2). "High is good, low is bad" is therefore wrong.

**HRV-guided training.** Against fixed plans, the difference in endurance performance was small and not significant
(SMD 0.20, 95 % CI −0.09 to 0.48; Manresa-Rocamora 2021b, F). In functional training, results were similar with
about 14 fewer high-intensity days (DeBlauw 2021, A). An approach combining nocturnal HRV, perceived recovery and
running data did better than a fixed plan (Nuuttila 2022, A), which does not isolate HRV.

**Strength training.** After six sets to failure, ln RMSSD was back at baseline by 24 h; jump and bar speed took up
to 48 h, and soreness and perceived recovery were still impaired then. Changes did not correlate significantly
(Flatt 2019, F, n = 10). Timing sessions by RMSSD gave no better strength or muscle gain (PMC11685108, F, n = 21).

**After hard endurance work.** Cardiac vagal recovery takes up to 24 h after low, 24–48 h after threshold and at
least 48 h after high intensity (Stanley 2013, A).

**Injury.** Positive findings exist (Williams 2017, A, n = 6; one youth football season, Li 2026, A, n = 64). That is
far from an individual forecast.

**After an infection.** No trial was found that tests waiting for HRV or resting HR to normalise, so there is no
validated threshold. What exists:

- Resting HR can stay raised for a long time: on average until day 79 after symptom onset with COVID-19, against day
  24 for sleep and day 32 for steps. People with other symptomatic illness recovered sooner (Radin 2021, F, n = 234
  and 641). Whether training during that time does harm was not studied.
- One elite runner restarted when standing RMSSD was back at its earlier level, without problems reported. RMSSD rose
  as soon as symptoms eased, so it did not contradict how the runner felt; lying RMSSD changed little
  (Hottenrott 2021, F, n = 1).
- Elite athletes after COVID-19 had higher heart rate and lower RMSSD than controls (Zacher 2023, A, 30 against 30).
- In athletes with a confirmed respiratory infection, the median was 3.5 days to training, 8 to full training and 11
  to full performance (Jooste 2026, A). Pathogen and severity mattered; HRV is not named as a factor.

The false-alarm argument in section 2 does not apply here: the illness is already known, and the question is only
whether the values have returned.

**Breathing.** Six breaths per minute raised RMSSD from 15.6 to 21.9 ms in people who normally breathe fast
(Maqsood 2026, A). Slow breathing during the measurement can thus look like a change in condition.

**The displayed value itself acts.** False negative sleep feedback made people with insomnia feel more tired that
day (Gavriloff 2018, A). This supports rating the feeling before looking at the values.

## 2. What our numbers can resolve

Script: [08-baseline-simulation.py](08-baseline-simulation.py). It mirrors the rule in `Baseline.kt` with artificial
values in units of the person's day-to-day standard deviation (SD). Real data may be more strongly correlated or
drift, which makes false deviations more frequent.

### The range of baseline version 1 was too narrow

Simulated share of days with a 7-day mean on which the 7-day mean lies outside the range **although nothing has changed**:

| Lag-1 correlation, days measured | ±0.5 SD (version 1) | ±0.75 SD | ±1.0 SD |
|---|---|---|---|
| 0, all | 24 % | 8 % | 2 % |
| 0.2, all | 32 % | 14 % | 5 % |
| 0.2, 70 % | 37 % | 19 % | 9 % |
| 0.4, 85 % | 42 % | 23 % | 12 % |

Reason: a 7-day mean of independent values already has a standard error of 0.38 SD. Half an SD serves as a cautious
training trigger in studies; as a "normal range" it misleads. The wider range costs sensitivity. For a real, lasting
drop of 1 SD, the mean is below the range on day 7 in 83 % (±0.5), 69 % (±0.75) and 51 % (±1.0) of cases.

### The rolling range hides slow change

The reference period moves along. For the same lasting drop of 1 SD, detection at ±0.5 falls from 83 % on day 7 to
69 % on day 21. Fitness changes over months need a **fixed comparison of two periods**, not the rolling range.

### Smallest clear difference between two periods

Calculated for 6 values per week, correlation 0.2, 80 % power, 5 % two-sided:

| Periods | In SD | RMSSD, if ln SD = 0.20 | Resting HR, if SD = 2–3 bpm |
|---|---|---|---|
| 4 against 4 weeks | 1.0 | about 22 % | about 2–3 bpm |
| 12 against 12 weeks | 0.6 | about 12 % | about 1–2 bpm |

The average training effect on resting HR (2.7–5.8 bpm) is within reach after a few months.

### Mornings needed to see a personal reaction

A hypothetical example, calculated for the average effects above, three comparison mornings per affected one, ln RMSSD SD 0.20 and resting
HR SD 6 %. Both SDs are assumptions guided by
effect sizes across people; the spread of one person can differ, and the numbers change with it.

| Factor | By RMSSD | By resting HR |
|---|---|---|
| Hard training | about 190 | about 220 |
| Illness | about 38 | about 12 |
| High alcohol intake | about 26 | about 12 |

### Why there should be no illness alarm

A hypothetical example, assuming that illness shifts the values by the published effect sizes in units of the
person's own day-to-day SD and that values are normally distributed: resting HR above +1.5 SD flags about 30 % of sick days and 7 % of healthy days. With 10 sick days a year that is
about 3 correct and 24 false alarms: roughly one in nine is right. RMSSD alone does worse (about 6 %).

## 3. Proposal (see the status at the top)

In order of value per effort. All of it works with data already stored and leaves the protocol unchanged, because a
change restarts the baseline.

1. **Correct the range.** `bandWidth` 0.5 → 1.0, baseline version 2, and the same calculation for resting HR.
   Raw data stay as they are; the range is derived.
2. **Put today in words.** Compare today's values with the median ± 1.5 robust SD of the reference period (about one
   in six unchanged mornings still falls outside, counting both directions). Example: "Resting HR 58, usually 50–56:
   unusually high. RMSSD as usual." No cause, colour or advice.
3. **Long view.** Mean of the last 4 weeks against the 4 weeks before and against the same span 12 weeks ago, for
   resting HR and RMSSD, at least 12 valid days each. Say "clear difference" only if it exceeds the smallest clear
   difference computed from the person's own spread; otherwise "no clear difference".
4. **Compare mornings.** Search a word in the notes ("alcohol", "ill", "short night") and compare those mornings with
   the rest: both means, difference, uncertainty, number of days. No new input fields. Training the day before comes
   from the log. An association, not proof of a cause.
5. **Compare with the time before.** Pick a date, for example the start of a cold. Show the mean of the last 3 days
   against the range of the weeks before that date: "Resting HR still 5 above your level before 3 March." The
   reference must stay fixed, because the rolling one absorbs the ill days. It never says "ready": normal values do
   not rule out complications such as myocarditis.
6. **Training load beneath the curve.** Weekly minutes on the same time axis, without a combined score.

Reading the two values together (interpretation aid, not a diagnosis):

| Resting HR | RMSSD | Common context |
|---|---|---|
| higher | lower | Poor sleep, alcohol, illness, heat, stress, hard endurance work; the most consistent sign of strain |
| lower | higher | Often adaptation to endurance training; also possible in overreaching if performance falls |
| lower | lower | Possible saturation at very low resting HR; otherwise unclear |
| higher | higher | Unusual; first check breathing, movement and corrected beats |

**Leave out:** recovery score, traffic light, stress value, LF/HF, illness or injury forecast, clearance for strength
training, comparison with other people's HRV.

**Later, only if needed:** breathing rate from the RR intervals as a check on the measurement; a standing phase. In
one athlete, an infection raised heart rate by 11 bpm lying and 22 bpm standing (Hottenrott 2021, A), but standing
costs time every morning and is a different protocol.

### Conflicts with current decisions

- Spec 3.11 says the app does not relate the feeling rating to values. The proposal keeps this. Self-reports react
  to training load more consistently than heart measures (Saw 2016, report 02), so revisiting it could pay off.
- Item 2 describes a deviation; it stays within the ban on recovery traffic lights.

## 4. Open points

- The real day-to-day spread and correlation are unknown until about 8 weeks of data exist. Then rerun section 2
  with them and confirm or change ±1.0.
- How exactly the guided-training studies computed their ±0.5 SD is still unverified (report 02, section 9).
- No meta-analysis of HRV-guided training newer than 2021 was found; the search was not exhaustive.

## Sources

- Altini & Plews 2021, Sensors – https://pmc.ncbi.nlm.nih.gov/articles/PMC8659706/
- Bellenger et al. 2016, Sports Med – https://doi.org/10.1007/s40279-016-0484-2
- DeBlauw et al. 2021, J Funct Morphol Kinesiol – https://pmc.ncbi.nlm.nih.gov/articles/PMC8705715/
- Flatt et al. 2019, Sports – https://pmc.ncbi.nlm.nih.gov/articles/PMC6835520/
- Gavriloff et al. 2018, J Sleep Res – https://doi.org/10.1111/jsr.12726
- Hottenrott et al. 2021, Front Sports Act Living – https://pmc.ncbi.nlm.nih.gov/articles/PMC8446376/
- HRV-individualised resistance training in older women, 2024 – https://pmc.ncbi.nlm.nih.gov/articles/PMC11685108/
- Jooste et al. 2026, Br J Sports Med – https://doi.org/10.1136/bjsports-2025-111446
- Li 2026, Front Physiol – https://doi.org/10.3389/fphys.2026.2035007
- Manresa-Rocamora et al. 2021, overreaching, Scand J Med Sci Sports – https://doi.org/10.1111/sms.13932
- Manresa-Rocamora et al. 2021b, guided training, IJERPH – https://pmc.ncbi.nlm.nih.gov/articles/PMC8507742/
- Maqsood et al. 2026, Eur J Appl Physiol – https://doi.org/10.1007/s00421-026-06470-9
- Nuuttila et al. 2022, Med Sci Sports Exerc – https://pmc.ncbi.nlm.nih.gov/articles/PMC9473708/
- Plews et al. 2012, Eur J Appl Physiol – https://doi.org/10.1007/s00421-012-2354-4
- Plews et al. 2013, IJSPP – https://doi.org/10.1123/ijspp.8.6.688
- Plews et al. 2014, IJSPP – https://doi.org/10.1123/ijspp.2013-0455
- Radin et al. 2021, JAMA Netw Open – https://pmc.ncbi.nlm.nih.gov/articles/PMC8264646/
- Reimers et al. 2018, J Clin Med – https://pmc.ncbi.nlm.nih.gov/articles/PMC6306777/
- Stanley et al. 2013, Sports Med – https://doi.org/10.1007/s40279-013-0083-4
- Williams et al. 2017, J Sports Sci Med – https://pmc.ncbi.nlm.nih.gov/articles/PMC5721172/
- Zacher et al. 2023, Sport Sci Health – https://pmc.ncbi.nlm.nih.gov/articles/PMC10191822/
