package malteish.athlete.strength

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import malteish.athlete.plan.ErrorCode
import malteish.athlete.plan.MeasurementProfile
import malteish.athlete.strength.Fixtures.T0
import malteish.athlete.strength.Fixtures.workout1
import malteish.athlete.strength.Fixtures.workout2

class StrengthTest {
    private val catalogue = Catalogue(listOf(Fixtures.pullUp))

    @Test
    fun entriesKeepIndependentDraftsAndRestClocks() {
        val entries = workout1.effectiveEntries()
        val pair = listOf(entries[1], entries[0])
        assertEquals(260_000L, pair[0].restMs(T0 + 800_000))
        assertEquals(100_000L, pair[1].restMs(T0 + 800_000))
        assertEquals(41_250L, prefill(2, null, null, pair[0].sets)?.loadMilli)
        assertEquals(32_500L, prefill(4, null, null, pair[1].sets)?.loadMilli)
        assertNull(entries.first().copy(sets = emptyList()).restMs(T0))
    }

    @Test
    fun prescriptionsFollowTheirExerciseWhenItIsMovedOrANeighbourIsRemoved() {
        val template = Template("t", "T", createdUtcMs = 0, items = listOf(
            TemplateItem("a:bench", sets = 3), TemplateItem("a:row", sets = 3), TemplateItem("a:bench", sets = 1),
        ))
        var n = 0
        val started = workout1.copy(entries = entriesFrom(template) { "n${n++}" })
        val refs = template.items.map { it.exerciseRef }
        assertEquals(mapOf("n0" to 0, "n1" to 1, "n2" to 2), started.prescriptions(refs))
        val moved = started.copy(entries = started.entries.reversed() + WorkoutEntry("own", "a:bench"))
        assertEquals(mapOf("n0" to 0, "n1" to 1, "n2" to 2), moved.prescriptions(refs))
        assertEquals(mapOf("n2" to 2), started.copy(entries = started.entries.drop(2)).prescriptions(refs))
        val unmarked = started.copy(entries = listOf(WorkoutEntry("x", "a:row"), WorkoutEntry("y", "a:bench"), WorkoutEntry("z", "a:new")))
        assertEquals(mapOf("x" to 1, "y" to 0), unmarked.prescriptions(refs))
    }

    @Test
    fun decimalLoadsAreExact() {
        assertEquals(62_500, parseMilli("62,5"))
        assertEquals(1_250, parseMilli("1.25"))
        assertEquals(-5_000, parseMilli("-5"))
        assertNull(parseMilli("1.2345"))
        assertNull(parseMilli("abc"))
        assertNull(parseMilli(""))
        assertEquals("62.5", formatMilli(62_500))
        assertEquals("60", formatMilli(60_000))
        assertEquals("0.001", formatMilli(1))
        assertEquals("-2.5", formatMilli(-2_500))
        assertEquals(20_412, poundsToGrams(java.math.BigDecimal("45")))
    }

    @Test
    fun profileRulesDecideTheFields() {
        val bench = catalogue["athlete:bench-press"]!!.profile
        assertNull(problem(SetValues(loadMilli = 42_500, reps = 8), bench))
        assertEquals("missing:reps", problem(SetValues(loadMilli = 42_500), bench))
        assertEquals("not_allowed:durationSeconds", problem(SetValues(reps = 5, durationS = 3), bench))
        assertEquals("range:load", problem(SetValues(loadMilli = -1, reps = 5), bench))
        val pullUp = catalogue["local:weighted-pull-up"]!!.profile
        assertNull(problem(SetValues(loadMilli = -10_000, reps = 5), pullUp), "assistance is a negative load")
        assertEquals(listOf("durationSeconds"), requiredFields(catalogue["athlete:plank"]!!.profile))
        assertEquals(null, loadUnit(catalogue["athlete:plank"]!!.profile))
    }

    @Test
    fun builtinCatalogueIsConsistent() {
        val refs = BuiltinCatalogue.exercises.map { it.ref }
        assertEquals(refs.distinct(), refs)
        for (e in BuiltinCatalogue.exercises) {
            assertTrue(malteish.athlete.plan.REF_PATTERN.matches(e.ref), e.ref)
            assertEquals(setOf("en", "de"), e.names.keys, e.ref)
            assertEquals(setOf("en", "de"), e.instructions.keys, e.ref)
            assertTrue(e.instructions.values.all { it.licence == "MIT" && it.text.isNotBlank() }, e.ref)
            val muscleless = e.category == ExerciseCategory.ENDURANCE || e.category == ExerciseCategory.WELLNESS || e.ref == "athlete:ice-bath"
            assertEquals(muscleless, e.primaryMuscles.isEmpty(), e.ref)
            assertEquals(emptySet(), e.primaryMuscles.intersect(e.secondaryMuscles.toSet()), e.ref)
            e.variantOf?.let { base ->
                assertTrue(base in refs, "${e.ref} is a variant of an unknown exercise")
                assertNull(catalogue[base]!!.variantOf, "${e.ref} must belong to the head of its family")
            }
        }
        for (language in listOf("en", "de")) {
            val names = BuiltinCatalogue.exercises.map { it.name(language).lowercase() }
            assertEquals(names.distinct(), names, language)
        }
    }

    @Test
    fun skillPathsNameKnownExercisesAndTakeInOwnOnes() {
        val steps = SKILL_PATHS.flatMap { it.steps }
        assertEquals(steps.distinct(), steps)
        assertEquals(emptyList(), steps.filter { it !in BuiltinCatalogue.refs })
        val skills = BuiltinCatalogue.exercises.filter { it.category == ExerciseCategory.SKILL }.map { it.ref }
        assertEquals(emptyList(), skills - steps.toSet(), "every skill has its place in a path")

        val variant = Exercise("local:edge", mapOf("und" to "Edge"), MeasurementProfile.REPS, LoadConvention.TOTAL, variantOf = "athlete:muscle-up", custom = true)
        val loose = variant.copy(ref = "local:juggling", variantOf = null, category = ExerciseCategory.SKILL)
        val hidden = variant.copy(ref = "local:old", archived = true)
        val paths = skillPaths(Catalogue(listOf(variant, loose, hidden))).associateBy { it.id }
        val muscleUp = paths.getValue("muscle-up").steps
        assertEquals("local:edge", muscleUp[muscleUp.indexOf("athlete:muscle-up") + 1])
        assertEquals("local:juggling", paths.getValue(SINGLE_SKILLS).steps.last())
        assertFalse(paths.values.any { "local:old" in it.steps })
    }

    @Test
    fun coarseMusclesOfOlderFilesAreRead() {
        assertEquals(listOf(Muscle.LATS, Muscle.UPPER_BACK), Muscle.read("back"))
        assertEquals(listOf(Muscle.CHEST), Muscle.read("chest"))
        assertEquals(emptyList(), Muscle.read("wing"))
        val text = """{"format": "athlete-strength", "schemaVersion": 1, "exercises": [
            {"ref": "local:x", "name": "X", "profile": "attempts_time", "category": "skill", "primaryMuscles": ["back", "lats"], "secondaryMuscles": ["core"]}]}"""
        val read = importStrength(text, StrengthData(), T0) as StrengthImport.Ready
        val exercise = read.toAdd.exercises.single()
        assertEquals(listOf(Muscle.LATS, Muscle.UPPER_BACK), exercise.primaryMuscles)
        assertEquals(listOf(Muscle.ABS), exercise.secondaryMuscles)
        assertEquals(ExerciseCategory.SKILL, exercise.category)
        assertNull(problem(SetValues(reps = 5, durationS = 12), exercise.profile), "attempts with the best hold")
        assertNull(problem(SetValues(reps = 5), exercise.profile), "attempts alone")
        assertEquals("missing:reps", problem(SetValues(durationS = 12), exercise.profile))
    }

    @Test
    fun familyFollowsVariantsAndStopsInACircle() {
        fun own(id: String, base: String?) = Exercise("local:$id", mapOf("und" to id), MeasurementProfile.REPS, LoadConvention.TOTAL, variantOf = base, custom = true)
        val c = Catalogue(listOf(own("a", "athlete:front-squat"), own("b", "local:c"), own("c", "local:b")))
        assertEquals("athlete:squat", c.family("local:a"))
        assertEquals("athlete:squat", c.family("athlete:squat"))
        assertEquals("local:c", c.family("local:b"))
    }

    @Test
    fun localRefsAreReadableAndUnique() {
        assertEquals("local:schragbankdrucken-kurzhantel", newLocalRef("Schrägbankdrücken (Kurzhantel)", emptySet()))
        assertEquals("local:dip-2", newLocalRef("Dip!", setOf("local:dip")))
        assertEquals("local:exercise", newLocalRef("???", emptySet()))
    }

    @Test
    fun correctionsLieOverTheRecordedSets() {
        val entries = workout1.effectiveEntries()
        val bench = entries[0].sets
        assertTrue(bench[3].withdrawn, "the mis-confirmed set is withdrawn")
        assertEquals(42_500, bench[3].values.loadMilli, "and keeps its values")
        assertEquals(42_500, bench[2].values.loadMilli, "a revoked correction no longer applies")
        assertEquals(7, entries[1].sets[1].values.reps)
        assertEquals(setOf(StrengthField.REPS), entries[1].sets[1].corrected)
        assertEquals(listOf(false, true, true, false, false), bench.map { it.isWorkingSet })
        assertEquals("athlete:incline-dumbbell-press", workout2.effectiveEntries()[0].exerciseRef)

        // Undoing the withdrawal restores the set.
        val restored = workout1.copy(corrections = workout1.corrections.map { if (it.id == "c1") it.copy(revokedUtcMs = T0 + 600_000) else it })
        assertFalse(restored.effectiveEntries()[0].sets[3].withdrawn)
    }

    @Test
    fun editingASetAddsOneCorrectionPerChangedField() {
        val current = workout1.effectiveEntries()[0].sets[1]
        var n = 0
        val rows = correctionsFor(current, current.values.copy(loadMilli = 43_750), null, current.flags, { "n${n++}" }, T0)
        assertEquals(listOf(StrengthField.LOAD to "43.75", StrengthField.RIR to null), rows.map { it.field to it.value })
        assertTrue(correctionsFor(current, current.values, current.rir, current.flags, { "x" }, T0).isEmpty())
    }

    @Test
    fun nextSetKeepsTheLatestConfirmedLoadAndRepsEvenWhenHistoryOrTemplateDiffers() {
        val last = lastTime("athlete:bench-press", listOf(workout1), null)!!
        val first = last.sets.first().copy(values = SetValues(31_250, 10))
        val second = first.copy(values = SetValues(27_500, 7))
        val template = Fixtures.template.items.first()
        assertEquals(first.values, prefill(1, last, template, listOf(first)))
        val current = listOf(first, second, first.copy(withdrawn = true))
        assertEquals(second.values, prefill(2, last, template, current))
        assertEquals(second.values, prefill(2, null, template, current))
        assertEquals(second.values, prefill(2, null, null, current))
        assertEquals(last.sets.first().values, prefill(0, last, template, listOf(first.copy(withdrawn = true))))
    }

    @Test
    fun clearedAddedWeightStaysEmpty() {
        val last = lastTime("athlete:bench-press", listOf(workout1), null)!!
        val unloaded = last.sets.first().copy(values = SetValues(reps = 10))
        assertEquals(unloaded.values, prefill(1, last, null, listOf(unloaded)))
    }

    @Test
    fun nextBodyweightSetUsesTodaysRepsEvenAfterSwitchingExercises() {
        val source = workout1.effectiveEntries().first().sets.first()
        val old = source.copy(values = SetValues(reps = 6))
        val history = LastTime("old", "2026-01-01", listOf(old, old), null)
        val today = old.copy(values = SetValues(reps = 3))
        val other = old.copy(values = SetValues(reps = 9))
        assertEquals(old.values, prefill(0, history, null, emptyList()))
        assertEquals(today.values, prefill(1, history, null, listOf(today)))
        assertEquals(other.values, prefill(1, history, null, listOf(other)))
        assertEquals(today.values, prefill(2, history.copy(selected = true), null, listOf(today, other.copy(withdrawn = true))))
        assertEquals(6, history.sets[1].values.reps)
    }

    @Test
    fun copyUsesMostRecentCompletedExerciseWithActualSets() {
        val ref = "athlete:bench-press"
        val current = workout1.copy(id = "current", startUtcMs = T0 + 500, state = WorkoutState.ACTIVE)
        val old = workout1.copy(id = "old", startUtcMs = T0 - 100)
        val notes = workout1.copy(id = "notes", startUtcMs = T0 + 100,
            entries = listOf(workout1.entries.first().copy(sets = emptyList())), corrections = emptyList())
        val future = workout1.copy(id = "future", startUtcMs = T0 + 600)
        val active = current.copy(id = "active", startUtcMs = T0 + 300)
        val skipped = listOf(notes, future, active, current)
        assertNull(latestPerformed(ref, skipped, current))
        val source = latestPerformed(ref, skipped + old + workout1, current)!!
        assertEquals(workout1.id, source.workoutId)
        assertEquals(listOf("s1", "s2", "s3", "s5"), source.sets.map { it.set.id })
        assertEquals(listOf(20_000L, 42_500L, 42_500L, 32_500L), source.sets.map { it.values.loadMilli })
    }

    @Test
    fun lastTimeAndPrefill() {
        val all = listOf(workout1, workout2)
        val last = lastTime("athlete:bench-press", all, currentWorkoutId = null)!!
        assertEquals(workout1.id, last.workoutId, "workout 2's entry was corrected to another exercise")
        assertEquals("Grip one finger wider.", last.note)
        assertEquals(4, last.sets.size, "the withdrawn set is not shown as last time")
        assertEquals(SetValues(loadMilli = 42_500, reps = 8), prefill(1, last, null, emptyList()))
        assertEquals(SetValues(loadMilli = 32_500, reps = 6), prefill(9, last, null, emptyList()))
        assertEquals(Fixtures.template.items[0].values, prefill(0, null, Fixtures.template.items[0], emptyList()))
        assertNull(prefill(0, null, null, emptyList()))
        assertNull(lastTime("athlete:deadlift", all, null))
    }

    @Test
    fun storedSetsIncludeWithdrawnOnes() {
        val all = listOf(workout1, workout2)
        assertTrue(hasStoredSets("local:weighted-pull-up", all))
        assertFalse(hasStoredSets("athlete:deadlift", all))
        val onlyWithdrawn = workout1.copy(
            entries = listOf(workout1.entries[3]),
            corrections = listOf(StrengthCorrection("c9", "s10", StrengthField.WITHDRAWN, "true", T0 + 1_400_000)),
        )
        assertTrue(hasStoredSets("athlete:plank", listOf(onlyWithdrawn)))
    }

    @Test
    fun storedSetsIncludeExercisesThatCanBeRestoredByUndoingACorrection() {
        val entry = workout2.entries.first()
        val corrected = workout2.copy(corrections = workout2.corrections + listOf(
            StrengthCorrection("c10", entry.id, StrengthField.EXERCISE, "local:newest", T0),
            StrengthCorrection("c11", entry.id, StrengthField.EXERCISE, "local:revoked", T0, revokedUtcMs = T0),
        ))
        assertTrue(hasStoredSets(entry.exerciseRef, listOf(corrected)))
        assertTrue(hasStoredSets("athlete:incline-dumbbell-press", listOf(corrected)))
        assertTrue(hasStoredSets("local:newest", listOf(corrected)))
        assertFalse(hasStoredSets("local:revoked", listOf(corrected)))
    }

    @Test
    fun lastTimeOfAPastWorkoutComesOnlyFromEarlierOnes() {
        // A workout entered for a day before workout 1: workout 1 is newer and must not pre-fill it.
        val past = workout1.copy(id = "past", startUtcMs = T0 - 86_400_000L, entries = emptyList(), corrections = emptyList())
        val all = listOf(workout1, workout2, past)
        assertNull(lastTime("athlete:bench-press", all, past.id, past.startUtcMs))
        assertEquals(workout1.id, lastTime("athlete:bench-press", all, workout2.id, workout2.startUtcMs)?.workoutId)
    }

    @Test
    fun lastTimeExcludesTheCurrentWorkoutAndOtherWorkoutsAtTheCutoff() {
        val current = workout1
        val sameStart = current.copy(id = "same-start")
        val older = current.copy(id = "older", startUtcMs = current.startUtcMs - 1)
        val ref = "athlete:bench-press"
        assertEquals(older.id, lastTime(ref, listOf(older, current, sameStart), current.id, current.startUtcMs)?.workoutId)
        assertNull(lastTime(ref, listOf(current), current.id, current.startUtcMs + 1))
    }

    @Test
    fun aWeightRecordTakesPrecedenceAndTheFirstLiftSetsTheBaseline() {
        val history = setsOf("athlete:bench-press", listOf(workout1))
        val next = SetValues(42_750, 1)
        val normal = SetFlags()
        assertNull(liveRecord(emptyList(), "today", next, normal))
        assertEquals(LiftRecord.MaxWeight(42_750), liveRecord(history, "today", next, normal))
        assertNull(liveRecord(history, "today", next.copy(loadMilli = 42_500), normal))
        assertNull(liveRecord(history, "today", next.copy(reps = 0), normal))
        assertNull(liveRecord(history, "today", next, SetFlags(warmup = true)))
        assertNull(liveRecord(history, "today", next, SetFlags(drop = true)))
        assertNull(liveRecord(history, "today", SetValues(reps = 15), normal))
        assertNull(liveRecord(history, "today", SetValues(-5_000, 15), normal))
        assertNull(liveRecord(history, "today", SetValues(42_500, durationS = 15), normal))
        val today = workout1.copy(id = "today", state = WorkoutState.ACTIVE, endUtcMs = null,
            entries = listOf(workout1.entries.first().copy(sets = listOf(
                LoggedSet("new", next, confirmedUtcMs = T0 + 1),
                LoggedSet("warm", SetValues(50_000, 1), flags = SetFlags(warmup = true), confirmedUtcMs = T0 + 2),
            ))), corrections = emptyList())
        val updated = setsOf("athlete:bench-press", listOf(workout1, today))
        assertEquals(LiftRecord.SetCount(42_750, 1, 2), liveRecord(updated, "today", next, normal))
        assertEquals(LiftRecord.MaxWeight(43_000), liveRecord(updated, "today", next.copy(loadMilli = 43_000), normal))
    }

    @Test
    fun fourthTripleBeatsFiveEarlierWorkoutsOfThreeTriplesAndEachNewTopSetCounts() {
        val triple = SetValues(90_000, 3)
        val top = SetValues(95_000, 3)
        val history = mutableListOf<DatedSet>()
        fun log(id: String, values: SetValues): LiftRecord? {
            val result = liveRecord(history, id, values, SetFlags())
            val set = LoggedSet("s${history.size}", values, confirmedUtcMs = T0 + history.size)
            history += DatedSet(id, workout1.localDate, T0, null, StrengthCorrections(emptyList()).effective(set, history.size))
            return result
        }
        repeat(5) { previous -> repeat(3) { log("workout$previous", triple) } }
        repeat(3) { assertNull(log("today", triple)) }
        assertEquals(LiftRecord.SetCount(90_000, 3, 4), log("today", triple))
        assertEquals(LiftRecord.SetCount(90_000, 3, 5), log("today", triple))
        assertEquals(LiftRecord.MaxWeight(95_000), log("today", top))
        assertEquals(LiftRecord.SetCount(95_000, 3, 2), log("today", top))
        assertEquals(LiftRecord.SetCount(95_000, 3, 3), log("today", top))
        assertEquals(LiftRecord.SetCount(95_000, 2, 4), log("today", top.copy(reps = 2)))
        repeat(3) { assertNull(log("next", top)) }
        assertEquals(LiftRecord.SetCount(95_000, 3, 4), log("next", top))
    }

    @Test
    fun aSetMustMeetBothThresholdsAndOnlyTheBestSingleWorkoutIsCompared() {
        val ref = "athlete:bench-press"
        val target = SetValues(40_000, 8)
        val previous = setsOf(ref, listOf(workout1)) // Two 42.5 × 8, one withdrawal, a warm-up and a drop part.
        val valid = previous.first { it.set.isWorkingSet }.copy(workoutId = "today")
        val other = valid.copy(workoutId = "another")
        fun check(vararg current: DatedSet, values: SetValues = target) =
            liveRecord(previous + other + current, "today", values, SetFlags())
        val skip = listOf(
            valid.set.copy(values = target.copy(loadMilli = 39_999)),
            valid.set.copy(values = target.copy(reps = 7)),
            valid.set.copy(flags = SetFlags(warmup = true)),
            valid.set.copy(flags = SetFlags(drop = true)),
            valid.set.copy(withdrawn = true),
        ).map { valid.copy(set = it) }
        assertNull(check(valid, *skip.toTypedArray()))
        assertEquals(LiftRecord.SetCount(40_000, 8, 3), check(valid, valid.copy(set = valid.set.copy(values = target))))
        assertEquals(LiftRecord.SetCount(40_000, 9, 1), check(values = target.copy(reps = 9)))
        assertNull(check(values = target.copy(reps = 5)))
    }

    @Test
    fun setRecordsFollowCorrectionsAndWithdrawalsAcrossCardsOfTheSameExercise() {
        val ref = "athlete:bench-press"
        val values = SetValues(42_500, 8)
        val entry = workout1.entries.first()
        val today = workout1.copy(id = "today", entries = listOf(
            WorkoutEntry("first", ref, sets = listOf(entry.sets[1].copy(id = "a"))),
            WorkoutEntry("second", ref, sets = listOf(entry.sets[2].copy(id = "b"))),
            WorkoutEntry("third", "athlete:barbell-row", sets = listOf(entry.sets[2].copy(id = "c"))),
        ), corrections = emptyList())
        fun record(vararg changes: StrengthCorrection) =
            liveRecord(setsOf(ref, listOf(workout1, today.copy(corrections = changes.toList()))), today.id, values, SetFlags())
        val remove = StrengthCorrection("delete", "a", StrengthField.WITHDRAWN, "true", T0)
        assertEquals(LiftRecord.SetCount(42_500, 8, 3), record())
        assertNull(record(remove))
        assertNull(record(StrengthCorrection("edit", "b", StrengthField.REPS, "7", T0)))
        assertEquals(LiftRecord.SetCount(42_500, 8, 3), record(remove.copy(revokedUtcMs = T0 + 1)))
    }

    @Test
    fun personalBestsPerRepCount() {
        val sets = setsOf("athlete:bench-press", listOf(workout1, workout2))
        val pb = personalBests(sets)
        assertEquals(42_500, pb.loadByReps[8]!!.value)
        assertEquals(32_500, pb.loadByReps[6]!!.value)
        assertEquals(8, pb.repsByLoad[42_500]!!.value)
        assertEquals(42_500, pb.maxLoad!!.value, "the warm-up and the withdrawn set do not count")
        assertNull(pb.maxDuration)
        val incline = personalBests(setsOf("athlete:incline-dumbbell-press", listOf(workout1, workout2)))
        assertEquals(45_000, incline.maxLoad!!.value)
        assertEquals(6, incline.repsByLoad[45_000]!!.value)
    }

    @Test
    fun aFailedAttemptIsNoHighestLoad() {
        fun of(vararg values: SetValues) = setsOf("athlete:bench-press", listOf(workout1.copy(
            corrections = emptyList(),
            entries = listOf(workout1.entries.first().copy(sets = values.mapIndexed { i, v -> LoggedSet("s$i", v, confirmedUtcMs = T0 + i) })),
        )))
        val failed = of(SetValues(60_000, 5), SetValues(70_000, 0))
        assertEquals(60_000, progress(failed).single().topLoadMilli)
        assertEquals(60_000, personalBests(failed).maxLoad!!.value)
        assertNull(progress(of(SetValues(70_000, 0))).single().topLoadMilli)
        val held = of(SetValues(20_000, durationS = 30))
        assertEquals(20_000, progress(held).single().topLoadMilli)
        assertEquals(20_000, personalBests(held).maxLoad!!.value)
    }

    @Test
    fun progressPerWorkout() {
        val days = progress(setsOf("athlete:bench-press", listOf(workout1)))
        assertEquals(1, days.size)
        assertEquals(2, days[0].workingSets, "warm-up, withdrawn set and drop part are not working sets")
        assertEquals(42_500, days[0].topLoadMilli)
        assertEquals(22, days[0].totalReps)
    }

    @Test
    fun weeklyWorkingSetsCountDirectAndIndirect() {
        val weeks = weeklyWorkingSets(listOf(workout1, workout2), catalogue)
        val week = weeks.getValue(java.time.LocalDate.parse("2026-11-30"))
        val chest = week.first { it.muscle == Muscle.CHEST }
        assertEquals(2 + 3, chest.direct, "bench 2 working sets, incline (corrected) 3")
        val back = week.first { it.muscle == Muscle.LATS }
        assertEquals(2 + 2, back.direct, "rows and pull-ups")
        val triceps = week.first { it.muscle == Muscle.TRICEPS }
        assertEquals(0, triceps.direct)
        assertEquals(2 + 3, triceps.indirect, "bench and incline press")
    }

    @Test
    fun restTimerRunsAcrossExercises() {
        assertEquals(1_000, sinceLastSetMs(workout1, T0 + 1_301_000))
        assertNull(sinceLastSetMs(workout1.copy(entries = emptyList()), T0))
    }

    @Test
    fun supersetGroupsAreRenumbered() {
        assertEquals(listOf(1, 1, null, 2, 2, null), normaliseSupersets(listOf(7, 7, 3, 9, 9, null)))
    }

    @Test
    fun templateFromWorkout() {
        val t = templateFrom(workout1, "t", "Copy", T0)
        assertEquals(listOf(2, 2, 2, 1), t.items.map { it.sets })
        assertEquals(SetValues(loadMilli = 41_250, reps = 7), t.items[1].values)
    }

    @Test
    fun exportImportRoundTripGivesTheSameData() {
        val text = exportStrength(Fixtures.data, catalogue, T0 + 10 * 86_400_000L)
        val result = importStrength(text, StrengthData(), T0)
        assertIs<StrengthImport.Ready>(result, (result as? StrengthImport.Invalid)?.errors?.let(::errorReport))
        assertEquals(Fixtures.data.canonical(), result.toAdd.canonical())
        assertEquals(0, result.unchanged)

        // Importing the same export again changes nothing.
        val again = importStrength(text, Fixtures.data, T0)
        assertIs<StrengthImport.Ready>(again)
        assertTrue(again.isEmpty)
        assertEquals(4, again.unchanged)

        // And the export of the imported data is the same document.
        assertEquals(text, exportStrength(result.toAdd, catalogue, T0 + 10 * 86_400_000L))
    }

    @Test
    fun sameIdWithOtherContentIsAConflict() {
        val changed = Fixtures.data.copy(workouts = listOf(workout1.copy(note = "different")))
        val text = exportStrength(changed, catalogue, T0)
        val result = importStrength(text, Fixtures.data, T0)
        assertIs<StrengthImport.Invalid>(result)
        assertEquals(listOf(CONFLICT), result.errors.map { it.code })
        assertEquals("/workouts/0", result.errors[0].path)
    }

    @Test
    fun errorsUseThePlanExchangeForm() {
        val doc = """
            {"format": "athlete-strength", "schemaVersion": 1,
             "templates": [{"id": "Bad Id", "name": "x", "exercises": [
                {"exercise": "athlete:benchpress", "sets": 3},
                {"exercise": "athlete:plank", "sets": 2, "reps": 5},
                {"exercise": "athlete:squat", "sets": 2, "load": {"value": 60, "unit": "pounds"}}]}],
             "workouts": [{"id": "w", "start": "yesterday", "timeZone": "Europe/Berlin", "localDate": "2026-12-01", "colour": "red",
                "exercises": [{"id": "e", "exercise": "athlete:squat", "sets": [{"id": "s", "confirmed": "2026-12-01T17:00:00Z", "load": {"value": 60.0001, "unit": "kg"}}]}]}]}
        """.trimIndent()
        val result = importStrength(doc, StrengthData(), T0)
        assertIs<StrengthImport.Invalid>(result)
        val found = result.errors.map { it.path to it.code }.toSet()
        val expected = setOf(
            "/templates/0/id" to ErrorCode.INVALID_VALUE,
            "/templates/0/exercises/0/exercise" to ErrorCode.UNKNOWN_REFERENCE,
            "/templates/0/exercises/1/reps" to ErrorCode.INVALID_COMBINATION,
            "/templates/0/exercises/2/load/unit" to ErrorCode.WRONG_UNIT,
            "/workouts/0/colour" to ErrorCode.UNKNOWN_FIELD,
            "/workouts/0/start" to ErrorCode.INVALID_VALUE,
            "/workouts/0/exercises/0/sets/0/load/value" to ErrorCode.INVALID_VALUE,
            "/workouts/0/exercises/0/sets/0" to ErrorCode.MISSING_FIELD,
        )
        assertEquals(expected, found, errorReport(result.errors))
        assertTrue(result.errors.first { it.code == ErrorCode.UNKNOWN_REFERENCE }.allowed!!.contains("athlete:bench-press"))

        val v2 = importStrength("""{"format": "athlete-strength", "schemaVersion": 2}""", StrengthData(), T0)
        assertEquals(listOf(ErrorCode.UNSUPPORTED_SCHEMA_VERSION), (v2 as StrengthImport.Invalid).errors.map { it.code })
        val notJson = importStrength("{", StrengthData(), T0)
        assertEquals(listOf(ErrorCode.INVALID_JSON), (notJson as StrengthImport.Invalid).errors.map { it.code })
    }

    @Test
    fun poundsAreConvertedOnImport() {
        val doc = """{"format": "athlete-strength", "schemaVersion": 1, "templates": [{"id": "t", "name": "T", "exercises": [
            {"exercise": "athlete:squat", "sets": 1, "reps": 5, "load": {"value": 135, "unit": "lb"}}]}]}"""
        val result = importStrength(doc, StrengthData(), T0) as StrengthImport.Ready
        assertEquals(61_235, result.toAdd.templates[0].items[0].values.loadMilli)
    }

    @Test
    fun csvHasOneRowPerSetWithEffectiveValues() {
        val text = exportStrengthCsv(Fixtures.data, catalogue)
        val lines = text.trimEnd().split("\r\n")
        assertEquals(CSV_COLUMNS.joinToString(","), lines[0])
        assertEquals(1 + 10 + 3, lines.size)
        val row = lines.first { it.contains("athlete:barbell-row") && it.contains("41.25") }
        assertTrue(row.contains(",7,"), row)
        assertTrue(row.contains(",reps,"), row)
        assertTrue(lines.any { it.contains("\"Grip one finger wider.\"") || it.contains("Grip one finger wider.") })
    }

    @Test
    fun csvNotesCannotStartAFormula() {
        val entry = workout1.entries[0].copy(note = "=HYPERLINK(\"x\")")
        val data = Fixtures.data.copy(workouts = listOf(workout1.copy(entries = listOf(entry) + workout1.entries.drop(1)), workout2))
        val lines = exportStrengthCsv(data, catalogue).trimEnd().split("\r\n")
        val row = lines.first { it.contains("athlete:bench-press") && it.contains("HYPERLINK") }
        assertTrue(row.endsWith(",\"'=HYPERLINK(\"\"x\"\")\""), row)
        // Negative loads stay numbers.
        assertTrue(lines.any { it.contains(",-10,") }, lines.joinToString("\n"))
    }

    @Test
    fun theLaterStoredCorrectionWinsEvenIfTheClockWentBack() {
        // Withdrawn, then put back after the clock was set back by a minute: the restore was stored later and wins.
        val w = workout1.copy(
            corrections = workout1.corrections + StrengthCorrection("c9", "s4", StrengthField.WITHDRAWN, "false", T0 + 435_000),
        )
        assertFalse(w.effectiveEntries()[0].sets[3].withdrawn)
        // And the order survives an export and import.
        val data = Fixtures.data.copy(workouts = listOf(w, workout2))
        val text = exportStrength(data, catalogue, T0)
        val back = importStrength(text, StrengthData(), T0) as StrengthImport.Ready
        assertFalse(back.toAdd.workouts.first { it.id == w.id }.effectiveEntries()[0].sets[3].withdrawn)
        assertEquals(data.canonical(), back.toAdd.canonical())
    }

    @Test
    fun hugeNumbersAreRejectedWithoutExpandingThem() {
        val doc = """{"format": "athlete-strength", "schemaVersion": 1, "templates": [{"id": "t", "name": "T", "exercises": [
            {"exercise": "athlete:squat", "sets": 1, "reps": 5, "load": {"value": 1e999999999, "unit": "lb"}},
            {"exercise": "athlete:squat", "sets": 1, "reps": 5, "load": {"value": 1e999999999, "unit": "kg"}},
            {"exercise": "athlete:squat", "sets": 1, "reps": 5, "load": {"value": 1e-999999999, "unit": "kg"}}]}]}"""
        val started = System.nanoTime()
        val result = importStrength(doc, StrengthData(), T0)
        assertTrue(System.nanoTime() - started < 5_000_000_000L, "checked quickly")
        assertIs<StrengthImport.Invalid>(result)
        assertEquals(3, result.errors.count { it.code == ErrorCode.INVALID_VALUE })
    }

    @Test
    fun onlyOneActiveWorkoutCanBeImported() {
        val active1 = workout1.copy(state = WorkoutState.ACTIVE, endUtcMs = null)
        val active2 = workout2.copy(state = WorkoutState.ACTIVE, endUtcMs = null)
        val text = exportStrength(Fixtures.data.copy(workouts = listOf(active1, active2)), catalogue, T0)
        val result = importStrength(text, StrengthData(), T0)
        assertIs<StrengthImport.Invalid>(result)
        assertEquals(listOf(CONFLICT), result.errors.map { it.code })
    }

    @Test
    fun workoutRatingIsACorrectionOnTheWorkoutAndSurvivesTheExchange() {
        val w = workout1.copy(
            corrections = workout1.corrections + listOf(
                StrengthCorrection("r1", workout1.id, StrengthField.RPE, "6", T0 + 3_100_000),
                StrengthCorrection("r2", workout1.id, StrengthField.RPE, "7", T0 + 90_000_000),
            ),
        )
        // The newest unrevoked rating applies; its row time is the time of rating.
        assertEquals(7, w.rpe())
        assertEquals(T0 + 90_000_000, w.rating()!!.createdUtcMs)
        assertEquals(6, w.copy(corrections = w.corrections.map { if (it.id == "r2") it.copy(revokedUtcMs = T0 + 90_100_000) else it }).rpe())
        // Duration for subjective load: start to end, rests between sets included (50 min here).
        assertEquals(3_000_000, w.loadDurationMs())
        assertNull(w.copy(state = WorkoutState.ACTIVE).loadDurationMs())
        assertNull(workout1.rpe())

        val data = Fixtures.data.copy(workouts = Fixtures.data.workouts.map { if (it.id == w.id) w else it })
        val text = exportStrength(data, catalogue, T0)
        assertTrue("\"field\":\"rpe\"" in text.replace(" ", ""))
        val back = importStrength(text, StrengthData(), T0)
        assertIs<StrengthImport.Ready>(back, (back as? StrengthImport.Invalid)?.let { errorReport(it.errors) })
        assertEquals(7, back.toAdd.workouts.single { it.id == w.id }.rpe())
        assertEquals(text, exportStrength(back.toAdd, catalogue, T0))
    }

    @Test
    fun ratingIsOnlyAllowedOnTheWorkoutAndOnlyAsAWholeNumber() {
        val w = workout1.copy(corrections = listOf(StrengthCorrection("r1", workout1.id, StrengthField.RPE, "6.5", T0)))
        val text = exportStrength(Fixtures.data.copy(workouts = listOf(w)), catalogue, T0)
        val bad = assertIs<StrengthImport.Invalid>(importStrength(text, StrengthData(), T0))
        assertTrue(bad.errors.any { it.code == ErrorCode.INVALID_VALUE && it.path.endsWith("/corrections/0/value") }, errorReport(bad.errors))
        // A set correction cannot carry "rpe": the field is not among those allowed there.
        val onSet = workout1.copy(corrections = listOf(StrengthCorrection("r2", "s2", StrengthField.RPE, "6", T0)))
        val setResult = assertIs<StrengthImport.Invalid>(importStrength(exportStrength(Fixtures.data.copy(workouts = listOf(onSet)), catalogue, T0), StrengthData(), T0))
        assertTrue(setResult.errors.any { it.path.endsWith("/corrections/0/field") }, errorReport(setResult.errors))
    }

    @Test fun everyEquipmentHasAGermanName() {
        assertEquals(emptyList(), Catalogue(emptyList()).all.mapNotNull { it.equipment }.filter { it !in EQUIPMENT_DE })
        val wall = Catalogue(emptyList())["athlete:wall-handstand"]!!
        assertEquals("Wand", equipmentName(wall, "de"))
        assertEquals("wall", equipmentName(wall, "en"))
        assertEquals("wall", equipmentName(wall.copy(custom = true), "de"), "own exercises keep what was typed")
    }

    @Test fun searchGoesWordByWord() {
        val catalogue = Catalogue(emptyList())
        fun find(query: String) = catalogue.search(query, "de").map { it.ref }
        assertTrue("athlete:muscle-up" in find("Muscle Up an Stange"))
        assertTrue("athlete:wall-handstand" in find("handstand an wand"))
        assertEquals(listOf("athlete:horn-grip-muscle-up"), find("muscle up hörnchen"))
        assertTrue(find("muscle xyz").isEmpty())
    }
}
