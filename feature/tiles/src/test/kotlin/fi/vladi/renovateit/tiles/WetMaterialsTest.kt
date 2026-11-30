package fi.vladi.renovateit.tiles
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal
class WetMaterialsTest{
    private fun b(s:String)=BigDecimal(s)
    private fun plan(brand:String):WetPlan{
        val g=GroutCatalogue.families.first{it.brand==brand}
        val choice=GroutCatalogue.choice(g.key,g.colours.first())
        val lines=WetCatalogue.products(brand,choice).map{p->WetLine(p.role,p.suggestedRate?:if(p.areaRate)b("1")else if(p.role==WetRole.SILICONE)b("10")else b("0"),p.sizes.firstOrNull()?:if(p.role==WetRole.SILICONE)b("0.3")else b("1"),b("10"))}
        return WetPlan(brand,choice,lines,b("5"),b("5"))
    }
    @Test fun allFamiliesRoundTripAndPurchase(){
        for(f in WetCatalogue.families){
            val p=plan(f.brand);assertEquals(p,WetCodec.decode(WetCodec.encode(p)))
            val needs=WetEngine.calculate(p,b("10"),b("10"))
            assertTrue(needs.all{it.count>=0 && it.cost.signum()>=0})
            assertEquals(0,b("0.275").compareTo(needs.single{it.product.role==WetRole.SILICONE}.required))
        }
    }
    @Test fun ardexComponentsRemainSeparate(){
        val r=WetEngine.calculate(plan("ARDEX"),b("10"),b("0")).filter{it.product.role in listOf(WetRole.MEMBRANE,WetRole.MEMBRANE_B)}
        assertEquals(2,r.size);assertTrue(r.all{it.count==2L && it.required.compareTo(b("7.5"))==0})
    }
    @Test(expected=IllegalArgumentException::class) fun crossBrandRejected(){val p=plan("Kiilto");p.copy(grout=GroutCatalogue.choice("Mapei","100 White"))}
    @Test(expected=IllegalArgumentException::class) fun minimumCannotBeLowered(){val p=plan("Kiilto");p.copy(lines=p.lines.map{if(it.role==WetRole.MEMBRANE)it.copy(value=b("0.1"))else it})}
    @Test(expected=IllegalArgumentException::class) fun malformedExponentRejected(){WetLine(WetRole.PRIMER,b("1E+1000000000"),b("1"),b("1"))}
}
