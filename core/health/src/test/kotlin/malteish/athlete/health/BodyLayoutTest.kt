package malteish.athlete.health

import kotlin.test.*

class BodyLayoutTest {
    @Test fun orderIsStableWithinEachGroupAndHidingRetainsTheChoice() {
        val base = BodyLayout().pin(Area.BONE).pin(Area.CUSTOM)
        val sorted = base.move(Area.CUSTOM, -1).move(Area.FAT, -1)
        assertEquals(listOf(Area.CUSTOM, Area.BONE, Area.FAT, Area.WEIGHT), sorted.visible.take(4))
        assertEquals(sorted, sorted.move(Area.FAT, -1))
        val hidden = sorted.show(Area.BONE, false)
        assertFalse(Area.BONE in hidden.visible)
        assertFalse(Area.BONE in hidden.pinned)
        assertEquals(sorted.visible, hidden.pin(Area.BONE).visible)
        assertEquals(hidden, BodyLayout.decode(hidden.encode()))
        assertEquals(BodyLayout(), BodyLayout.decode(null))
    }

    @Test fun invalidSettingsCannotShowOtherAreasOrDuplicateValues() {
        assertFails { BodyLayout(order = Area.entries) }
        assertFails { BodyLayout(order = Area.scale + Area.WEIGHT) }
        assertFails { BodyLayout(pinned = setOf(Area.NUTRITION)) }
        assertFails { BodyLayout(hidden = setOf(Area.WATER), pinned = setOf(Area.WATER)) }
    }
}
