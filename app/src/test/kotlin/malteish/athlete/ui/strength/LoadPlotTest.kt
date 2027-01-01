package malteish.athlete.ui.strength

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import malteish.athlete.strength.DatedSet
import malteish.athlete.strength.EffectiveSet
import malteish.athlete.strength.LoggedSet
import malteish.athlete.strength.SetFlags
import malteish.athlete.strength.SetValues
import malteish.athlete.strength.progress
import malteish.athlete.ui.chart.ChartPoint
import malteish.athlete.ui.chart.nearestSymbol
import org.junit.Test

class LoadPlotTest {
    @Test
    fun brzyckiUsesReserveOnlyWithinBounds() {
        assertEquals(100.0, estimatedMax(100.0, 1, null, false))
        assertEquals(103.6, estimatedMax(95.0, 4, 0.0, false))
        assertEquals(103.6, estimatedMax(95.0, 3, 1.0, false))
        assertEquals(103.6, estimatedMax(95.0, 4, 2.0, true))
        assertNull(estimatedMax(95.0, 10, 1.0, false))
        assertNull(estimatedMax(10.0, 50, null, false))
        assertNull(estimatedMax(100.0, 0, null, false))
        assertNull(estimatedMax(50.0, 4, 4.0, false))
    }

    @Test
    fun loadAndRepsAlwaysComeFromTheSameWorkingSet() {
        fun set(id: String, load: Long, reps: Int, flags: SetFlags = SetFlags()): DatedSet {
            val logged = LoggedSet(id, SetValues(load, reps), flags = flags, confirmedUtcMs = 1L)
            val actual = EffectiveSet(logged, 0, logged.values, null, flags, false, emptySet())
            return DatedSet("a", "2026-03-01", 1L, null, actual)
        }
        val sets = listOf(set("1", 100000, 1), set("2", 95000, 4), set("3", 10000, 50),
            set("4", 99000, 6, SetFlags(warmup = true)), set("5", 98000, 7, SetFlags(drop = true)))
        fun points(mode: LoadView) = loadPoints(progress(sets), mapOf("a" to sets), ProgressMetric.TOP_LOAD, mode, 4)
        assertEquals(listOf(100.0, 95.0, 10.0), points(LoadView.SETS).map { it.point.y })
        assertEquals(95.0, points(LoadView.MINIMUM).single().point.y)
        assertEquals(103.6, points(LoadView.ESTIMATE).single().point.y)
        assertTrue(repSymbol(4).radiusDp > repSymbol(1).radiusDp)
        assertEquals(repSymbol(25), repSymbol(50))
    }

    @Test
    fun tapDistinguishesDifferentLoadsAtOneTime() {
        val points = listOf(ChartPoint(1, 20.0), ChartPoint(1, 80.0))
        assertEquals(1, nearestSymbol(points, 1f, 79f, 5f, 0L..2L, Long::toFloat, Double::toFloat))
        assertNull(nearestSymbol(points, 1f, 40f, 5f, 0L..2L, Long::toFloat, Double::toFloat))
    }
}
