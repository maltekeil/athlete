package malteish.athlete.ui

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class QuickFavoritesTest {
    @Test fun defaultsAndExplicitRemoval() {
        assertEquals(listOf("WALKING", "RUNNING", "local:bike"), favoriteKeys(null, "local:bike"))
        assertTrue(favoriteKeys(emptySet(), BIKE_PRESET).isEmpty())
    }

    @Test fun resolveBikeOnceAndKeepExerciseReferences() {
        val saved = setOf("local:press", BIKE_PRESET, "local:bike", "WALKING")
        assertEquals(listOf("WALKING", "local:bike", "local:press"), favoriteKeys(saved, "local:bike"))
        assertTrue(isEBike("E-Bike"))
        assertTrue(isEBike("e bike"))
        assertFalse(isEBike("Bike"))
    }
}
