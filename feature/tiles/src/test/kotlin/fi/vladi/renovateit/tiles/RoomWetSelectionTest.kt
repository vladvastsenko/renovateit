package fi.vladi.renovateit.tiles
import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test
class RoomWetSelectionTest{
    private fun tile(brand:String)=TileSavedCodec.encode(SavedTile(
        TileSpec(600000,600000,3000,3000,50000,4,BigDecimal.TEN,BigDecimal.ZERO),Placement(),"a".repeat(64),
        GroutCatalogue.families.first{it.brand==brand}.let{GroutCatalogue.choice(it.key,it.colours.first())}))
    private fun waterproof(brand:String):String=WaterproofCodec.encode(WaterproofPlan(brand,listOf(-1),WaterproofEngine.products(brand).map{p->
        val variant=if(brand=="Kiilto"&&p.role==WetRole.TAPE)"100 mm" else ""
        WetLine(p.role,p.suggestedRate?:if(p.areaRate)BigDecimal.ONE else BigDecimal.ZERO,WetAudit.waterproofPacks(brand,p,variant).firstOrNull()?:BigDecimal.ONE,BigDecimal.ZERO,variant)
    },BigDecimal.TEN,"a".repeat(64)))
    @Test fun roomLocksToOneManufacturerAcrossSurfaces(){
        assertEquals(5,RoomWetSelection.EMPTY.allowedBrands.size)
        val locked=RoomWetSelection.from(listOf(tile("Kiilto")),listOf(waterproof("Kiilto")))
        assertEquals(setOf("Kiilto"),locked.allowedBrands);assertTrue(locked.canOpenStandalone)
        assertFalse(locked.canUseEmbedded);assertFalse(locked.allows("Mapei"))
        assertTrue(RoomWetSelection.from(listOf(tile("Kiilto"),tile("Weber")),emptyList()).allowedBrands.isEmpty())
        assertTrue(RoomWetSelection.from(listOf(tile("Mapei")),listOf(waterproof("Kiilto"))).allowedBrands.isEmpty())
        assertTrue(RoomWetSelection.from(emptyList(),emptyList()).allows("ARDEX"))
    }
    @Test fun unreadableRecordsFailClosedAndSeparateRoomsAreIndependent(){
        assertTrue(RoomWetSelection.from(listOf("bad"),emptyList()).allowedBrands.isEmpty())
        assertEquals(setOf("Weber"),RoomWetSelection.from(emptyList(),listOf(waterproof("Weber"))).allowedBrands)
        assertEquals(setOf("Kiilto"),RoomWetSelection.from(emptyList(),listOf(waterproof("Kiilto"))).allowedBrands)
    }
}
