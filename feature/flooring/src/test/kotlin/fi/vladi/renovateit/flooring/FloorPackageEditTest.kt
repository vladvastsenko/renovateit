package fi.vladi.renovateit.flooring

import org.junit.Assert.*
import org.junit.Test

class FloorPackageEditTest {
    @Test fun formattingDoesNotChangeTheSelectedProductFact() {
        assertTrue(sameFloorPackageFact("180", "180,00"))
        assertTrue(sameFloorPackageFact("18.25", "18,25"))
        assertTrue(sameFloorPackageFact("6", "06"))
        assertTrue(sameFloorPackageFact("", " "))
    }

    @Test fun changingDimensionsOrPackCountInvalidatesPublishedCoverage() {
        assertFalse(sameFloorPackageFact("180", "182"))
        assertFalse(sameFloorPackageFact("6", "8"))
        assertFalse(sameFloorPackageFact("6", ""))
        assertFalse(sameFloorPackageFact("", "6"))
        assertFalse(sameFloorPackageFact("180", "180.2.3"))
    }
}
