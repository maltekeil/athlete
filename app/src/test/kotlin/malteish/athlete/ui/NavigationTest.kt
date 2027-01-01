package malteish.athlete.ui

import androidx.compose.runtime.mutableStateListOf
import malteish.athlete.recording.Sport
import org.junit.Assert.assertEquals
import malteish.athlete.ui.strength.ProgressMetric
import org.junit.Test

class NavigationTest {
    @Test
    fun liveZoneSetupKeepsTheSessionSportAndStartDayOnRotation() {
        val setup = Route.ZoneSetup(Sport.OTHER, "2026-12-21")
        val routes = listOf(Route.Main(Tab.START), Route.Live, setup)
        val navigator = Navigator(mutableStateListOf<Route>().apply { addAll(restoreRoutes(routes.map(Route::encode))) })
        assertEquals(setup, navigator.current)
        navigator.back()
        assertEquals(Route.Live, navigator.current)
    }

    @Test
    fun healthScreensKeepDatesAndMetricSelectionWithoutSavingMeasurementNames() {
        val day = "2026-12-20"
        val routes = listOf(Route.HealthTrend(), Route.HealthDay(day), Route.HealthSources, Route.Steps, Route.HealthFiles,
            Route.BodyOverview(day), Route.BodyMeasurements, Route.HealthTrend("CUSTOM", day, "009a"))
        for (route in routes) assertEquals(route, Route.decode(route.encode()))
        assertEquals(Route.HealthTrend("WEIGHT", day), Route.decode("health-trend:WEIGHT|$day"))
    }

    @Test
    fun legacyTabNamesRestoreToStart() {
        val start = Route.Main(Tab.START)
        assertEquals(start, Route.decode("main:TODAY"))
        assertEquals(start, Route.decode("main:TRAINING"))
        assertEquals(listOf(start, Route.ManualEntry), restoreRoutes(listOf("main:TRAINING", "manual")))
        assertEquals(listOf(start), restoreRoutes(emptyList()))
    }

    @Test
    fun eachEntryScreenHasItsOwnRoute() {
        for (route in listOf(Route.RoutineEdit("id"), Route.RoutineEdit("", "2027-01-05"), Route.WholePlan, Route.GuidedMovement("gym", 2), Route.Movement("ROWING"), Route.Movement("RUNNING", treadmill = true), Route.Tests, Route.Skills, Route.NewTraining, Route.Summary("gym"), Route.StrengthStart, Route.ExerciseDetail("athlete:squat"),
            Route.ExerciseDetail("athlete:push-up", ProgressMetric.TOTAL_REPS), Route.ExerciseDetail("local:muscle-up", search = "muscle up"), Route.Sessions(), Route.Sessions(enduranceOnly = true))) {
            assertEquals(route, Route.decode(route.encode()))
        }
        assertEquals(Route.Movement("RUNNING"), Route.decode("endurance-start"))
        for (old in listOf("routines", "templates")) assertEquals(Route.StrengthStart, Route.decode(old))
        assertEquals(listOf(Tab.START, Tab.PLAN, Tab.INSIGHTS), Tab.entries.toList())
    }

    @Test
    fun endingASectionReturnsToTheExistingTrainingWithoutAnotherLiveScreen() {
        val owner = Route.Workout("gym")
        val navigator = Navigator(mutableStateListOf(Route.Main(Tab.START), owner, Route.GuidedMovement(owner.id, 2), Route.Live))
        navigator.training(owner.id)
        assertEquals(listOf(Route.Main(Tab.START), owner), navigator.stack.toList())
    }

    @Test
    fun theSummaryReplacesTheTrainingListAndLeadsBackIntoIt() {
        val owner = Route.Workout("gym")
        val navigator = Navigator(mutableStateListOf(Route.Main(Tab.START), owner))
        navigator.summary(owner.id)
        assertEquals(listOf(Route.Main(Tab.START), Route.Summary(owner.id)), navigator.stack.toList())
        navigator.training(owner.id)
        assertEquals(listOf(Route.Main(Tab.START), owner), navigator.stack.toList())
    }

    @Test
    fun theFirstExerciseLeavesThePickerBehind() {
        val navigator = Navigator(mutableStateListOf<Route>(Route.Main(Tab.START), Route.NewTraining))
        navigator.training("gym")
        assertEquals(listOf(Route.Main(Tab.START), Route.Workout("gym")), navigator.stack.toList())
    }

    @Test
    fun aMeasurementOpenedFromTrendReturnsThereAfterRestoration() {
        val legacy = restoreRoutes(listOf("main:INSIGHTS", "morning-trend", "morning-result:record"))
        val result = Route.MorningResult("record", fromTrend = true)
        assertEquals(result, legacy.last())
        assertEquals(result, Route.decode(result.encode()))
        val navigator = Navigator(mutableStateListOf<Route>().apply { addAll(legacy) })
        navigator.finishMorningResult(result)
        assertEquals(Route.MorningTrend, navigator.current)
        assertEquals(Route.Main(Tab.INSIGHTS), navigator.stack.first())
    }

    @Test
    fun completingFromNotificationClearsTheStackToStart() {
        val result = Route.MorningResult("record")
        val navigator = Navigator(mutableStateListOf<Route>(Route.Main(Tab.PLAN), Route.Profile, result))
        navigator.finishMorningResult(result)
        assertEquals(listOf(Route.Main(Tab.START)), navigator.stack.toList())
    }
}
