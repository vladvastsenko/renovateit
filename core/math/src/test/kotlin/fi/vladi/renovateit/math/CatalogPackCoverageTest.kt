package fi.vladi.renovateit.math

import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal

class CatalogPackCoverageTest {
    private val card = CatalogMaterial("narvik", CatalogKind.LAMINATE, "Narvik",
        barcode = "4042456402379", width = "192", length = "1285",
        sourceUrl = "https://www.bauhaus.fi/laminaatti-logoclic-manty-narvik",
        packAreaM2 = "2.22", thicknessMm = "8")

    @Test fun publishedCoverageSurvivesCatalogRoundTripWithoutInferringPieces() {
        val restored = CatalogCodec.decode(CatalogCodec.encode(listOf(card))).single()
        assertEquals(card, restored)
        assertEquals("", restored.pack)
        assertEquals(5L, restored.packsForArea(BigDecimal("9.00")))
        assertEquals(4L, restored.packsForArea(BigDecimal("8.88")))
    }

    @Test fun historicalCatalogsLeaveNewFieldsUnknown() {
        val legacy = card.copy(packAreaM2 = "", thicknessMm = "")
        val encoded = CatalogCodec.encode(listOf(legacy))
        assertEquals(16, encoded.split('|').size)
        assertEquals(legacy, CatalogCodec.decode(encoded).single())
        assertTrue(runCatching { legacy.packsForArea(BigDecimal.ONE) }.isFailure)
    }

    @Test fun invalidOrConflictingCoverageCannotDriveAPurchase() {
        assertTrue(runCatching { card.copy(packAreaM2 = "0") }.isFailure)
        assertTrue(runCatching { card.packsForArea(BigDecimal.ZERO) }.isFailure)
        val merged = StoreSpecMerge.combine(card, card.copy(packAreaM2 = "2.47"))
        assertEquals("", merged.packAreaM2)
        assertEquals("8", merged.thicknessMm)
    }
}
