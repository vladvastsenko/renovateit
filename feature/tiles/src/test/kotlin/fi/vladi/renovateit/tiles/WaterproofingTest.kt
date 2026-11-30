package fi.vladi.renovateit.tiles
import fi.vladi.renovateit.geometry.*
import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test

class WaterproofingTest{
    private val plan=RoomPlan.rectangle(2_000_000,3_000_000,2_500_000).copy(openings=listOf(Opening(0,0,1_000_000,0,2_000_000,OpeningKind.DOOR)))
    private fun saved(brand:String,faces:List<Int> = listOf(-1,0))=WaterproofPlan(brand,faces,WaterproofEngine.products(brand).map{p->
        val variant=if(brand=="Kiilto"&&p.role==WetRole.TAPE)"100 mm" else ""
        WetLine(p.role,p.suggestedRate?:if(p.areaRate)BigDecimal("0.1")else BigDecimal.ZERO,
            WetAudit.waterproofPacks(brand,p,variant).firstOrNull()?:BigDecimal.ONE,BigDecimal.ZERO,variant)
    },BigDecimal.TEN,TileSavedCodec.fingerprint(plan))
    @Test fun netAreaDeductsDoor(){
        assertEquals(0,BigDecimal("9").compareTo(WaterproofEngine.area(plan,listOf(-1,0))))
    }
    @Test fun allFamiliesRoundTripAndPurchasePacks(){
        for(f in WetCatalogue.families){
            val p=saved(f.brand)
            assertEquals(p,WaterproofCodec.decode(WaterproofCodec.encode(p)))
            val needs=WaterproofEngine.calculate(plan,p)
            assertTrue(needs.none{it.product.role in setOf(WetRole.ADHESIVE,WetRole.GROUT,WetRole.SILICONE)})
            assertTrue(needs.filter{it.product.areaRate}.all{it.count>0})
            val membrane=needs.first{it.product.role==WetRole.MEMBRANE}
            assertEquals(0,(BigDecimal("9.9")*membrane.product.suggestedRate!!).compareTo(membrane.required))
        }
    }
    @Test fun ardexRequiresTwoEqualComponents(){
        val p=saved("ARDEX")
        try{p.copy(lines=p.lines.map{if(it.role==WetRole.MEMBRANE_B)it.copy(value=BigDecimal.ONE)else it});fail("Accepted unequal components")}catch(_:IllegalArgumentException){}
    }
    @Test(expected=IllegalArgumentException::class) fun staleGeometryRejected(){
        WaterproofEngine.calculate(plan.copy(wallHeight=3_000_000),saved("Kiilto"))
    }
}
