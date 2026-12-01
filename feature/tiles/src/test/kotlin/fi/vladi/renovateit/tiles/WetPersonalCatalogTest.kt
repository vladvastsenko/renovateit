package fi.vladi.renovateit.tiles

import fi.vladi.renovateit.math.CatalogCodec
import fi.vladi.renovateit.math.CatalogMaterial
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal

class WetPersonalCatalogTest {
    private fun b(s:String)=BigDecimal(s)
    @Test fun allFiveFamiliesAndColoursAreReadable(){
        val cards=WetPersonalCatalog.templates()
        assertEquals(WetCatalogue.families.map{it.brand}.toSet(),cards.map{it.brand}.toSet())
        assertEquals(cards,CatalogCodec.decode(CatalogCodec.encode(cards)))
        for(g in GroutCatalogue.families)for(colour in g.colours){
            val choice=GroutCatalogue.choice(g.key,colour)
            for(p in WetCatalogue.products(g.brand,choice).filter{it.role==WetRole.GROUT||it.role==WetRole.SILICONE}){
                assertTrue(cards.any{it.brand==g.brand&&it.name==p.name})
            }
        }
        assertTrue(cards.any{it.brand=="Kiilto"&&it.color=="200 mm"&&it.pack=="25"})
        assertFalse(cards.any{it.brand=="Kiilto"&&it.color=="200 mm"&&it.pack=="100"})
    }
    @Test fun matchingRejectsInvalidBrandUnitsPackRateAndColour(){
        val grout=GroutCatalogue.choice("Kiilto","40 Concrete")
        val membrane=WetCatalogue.products("Kiilto",grout).single{it.role==WetRole.MEMBRANE}
        val card=WetPersonalCatalog.templates().first{it.name==membrane.name&&it.pack=="15"}.copy(price="90")
        val wrong=listOf(card.copy(brand="Weber"),card.copy(wetUnit="KG"),card.copy(pack="7"),card.copy(rate="0.1"))
        assertEquals(listOf(card),WetPersonalCatalog.matches(listOf(card)+wrong,"Kiilto",membrane,grout))
        val groutProduct=WetCatalogue.products("Kiilto",grout).single{it.role==WetRole.GROUT}
        val other=WetPersonalCatalog.templates().first{it.brand=="Kiilto"&&it.name.contains("28 Sand")&&it.wetUnit=="KG"}
        assertTrue(WetPersonalCatalog.matches(listOf(other),"Kiilto",groutProduct,grout).isEmpty())
    }
    @Test fun standaloneSelectionPreservesMeasuredAccessoryQuantityAndUpdatesPack(){
        val tape=WaterproofEngine.products("Kiilto").single{it.role==WetRole.TAPE}
        val card=WetPersonalCatalog.templates().first{it.name==tape.name&&it.color=="200 mm"}.copy(price="27.5")
        val selected=WetPersonalCatalog.select(card,"Kiilto",tape,"12,5","100 mm")
        assertEquals("12,5",selected.value);assertEquals("25",selected.pack)
        assertEquals("200 mm",selected.variant);assertEquals("27.5",selected.price)
        assertTrue(WetPersonalCatalog.matches(listOf(card.copy(pack="100")),"Kiilto",tape).isEmpty())
        val membrane=WaterproofEngine.products("Kiilto").single{it.role==WetRole.MEMBRANE}
        val membraneCard=WetPersonalCatalog.templates().first{it.name==membrane.name&&it.pack=="15"}
        assertEquals("0.75",WetPersonalCatalog.select(membraneCard,"Kiilto",membrane,"","").value)
    }
    @Test fun selectedPriceAndPackBecomeIndependentCalculationSnapshot(){
        val grout=GroutCatalogue.choice("Kiilto","40 Concrete")
        val products=WetCatalogue.products("Kiilto",grout)
        val membrane=products.single{it.role==WetRole.MEMBRANE}
        val card=WetPersonalCatalog.templates().first{it.name==membrane.name&&it.pack=="15"}.copy(price="90")
        val line=WetPersonalCatalog.apply(card,"Kiilto",membrane,WetLine(WetRole.MEMBRANE,b("0.75"),b("5"),b("0")),grout)
        val lines=products.map{p->if(p.role==WetRole.MEMBRANE)line else WetLine(p.role,p.suggestedRate?:if(p.areaRate)b("1")else b("0"),WetAudit.purchasePacks(grout,p).firstOrNull()?:b("1"),b("0"))}
        val plan=WetPlan("Kiilto",grout,lines,b("5"),b("5"))
        WetAudit.validatePurchase(plan,3000)
        val restored=WetCodec.decode(WetCodec.encode(plan))
        val need=WetEngine.calculate(restored,b("20"),b("10")).single{it.product.role==WetRole.MEMBRANE}
        assertEquals(2L,need.count);assertEquals(0,b("180").compareTo(need.cost))
        assertEquals(0,b("16.5").compareTo(need.required))
        assertEquals(0,b("90").compareTo(restored.lines.single{it.role==WetRole.MEMBRANE}.price))
    }
}
