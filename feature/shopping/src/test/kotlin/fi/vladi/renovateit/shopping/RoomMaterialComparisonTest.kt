package fi.vladi.renovateit.shopping
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.math.*
import fi.vladi.renovateit.tiles.*
import fi.vladi.renovateit.flooring.*
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal
class RoomMaterialComparisonTest{
    private val plan=RoomPlan.rectangle(4_000_000,3_000_000,2_500_000).copy(openings=listOf(Opening(0,0,1_000_000,0,2_000_000,OpeningKind.DOOR)))
    @Test fun ceilingUsesMeasuredRoomAndUnknownPriceIsNotFree(){
        val card=CatalogMaterial("p",CatalogKind.PAINT,"Paint",volume="3",rate="10")
        val r=RoomMaterialComparison.calculate(plan,listOf(-2),card,CompareSettings())
        assertEquals(0,BigDecimal("12").compareTo(r.area));assertEquals(1L,r.packages)
        assertEquals(0,BigDecimal("0.36").compareTo(r.unused));assertNull(r.cost)
        assertEquals(-2,r.layouts.single().surface)
    }
    @Test fun compareWallpaperAfterDoorDeduction(){
        val card=CatalogMaterial("w",CatalogKind.WALLPAPER,"Paper",width="500",length="10000",price="20")
        val r=RoomMaterialComparison.calculate(plan,listOf(0),card,CompareSettings(reserve=BigDecimal.ZERO))
        assertEquals(0,BigDecimal("8").compareTo(r.area));assertTrue(r.packages>=2)
        assertEquals(BigDecimal("20")*BigDecimal.valueOf(r.packages),r.cost)
        assertFalse(RoomMaterialComparison.supports(card,listOf(-1)))
    }
    @Test fun accessoriesExcludeConfiguredUnderlayAndDeductDoor(){
        val floor=FloorSpec(1_000_000,200_000,0,0,0,0,0,0,5,BigDecimal.ZERO,BigDecimal.ZERO,underlayPackM2=BigDecimal("6"))
        val record=SavedCalculation("r","Room","flooring",-1,FloorSavedCodec.encode(SavedFloor(floor,FloorSavedCodec.fingerprint(plan))))
        val items=AccessoryEngine.suggest(plan,listOf(record))
        assertTrue(items.none{it.kind==AccessoryKind.UNDERLAY})
        assertEquals(0,BigDecimal("13").compareTo(items.single{it.kind==AccessoryKind.SKIRTING}.basis))
        assertEquals(1L,AccessoryEngine.packages(BigDecimal("13"),BigDecimal.ONE,BigDecimal("15"),BigDecimal.TEN))
    }
}
