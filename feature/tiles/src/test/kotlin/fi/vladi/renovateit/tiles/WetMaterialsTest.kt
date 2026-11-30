package fi.vladi.renovateit.tiles
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal
class WetMaterialsTest{
    private fun b(s:String)=BigDecimal(s)
    private fun plan(brand:String):WetPlan{
        val g=GroutCatalogue.families.first{it.brand==brand}
        val choice=GroutCatalogue.choice(g.key,g.colours.first())
        val lines=WetCatalogue.products(brand,choice).map{p->WetLine(p.role,p.suggestedRate?:if(p.areaRate)b("1")else if(p.role==WetRole.SILICONE)b("10")else b("0"),p.sizes.firstOrNull()?:p.packageHint?:b("1"),b("10"))}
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
    @Test fun surfaceValidationAndTileCodec(){
        val p=plan("Weber")
        WetEngine.validateSurface(p,false)
        try{WetEngine.validateSurface(p,true);fail("Classic grout accepted for floor")}catch(_:IllegalArgumentException){}
        val spec=TileSpec(600000,600000,3000,3000,50000,4,b("10"),b("25"))
        val saved=SavedTile(spec,Placement(),"a".repeat(64),p.grout,p)
        assertEquals(saved,TileSavedCodec.decode(TileSavedCodec.encode(saved)))
        assertTrue(TileSavedCodec.encode(saved).startsWith("3|"))
        assertEquals(0,b("3.25").compareTo(WetEngine.areaM2(3.25e12)))
    }
    @Test(expected=IllegalArgumentException::class) fun mismatchedArdexComponentsRejected(){
        val p=plan("ARDEX");p.copy(lines=p.lines.map{if(it.role==WetRole.MEMBRANE_B)it.copy(value=b("1"))else it})
    }
    @Test fun multiplePipeSizesAndFormula(){
        val p=plan("Mapei")
        val lines=p.lines.map{if(it.role==WetRole.PIPE)it.copy(value=b("2"),variant="10-24 mm")else it}+
            WetLine(WetRole.PIPE,b("3"),b("1"),b("4"),"32-55 mm")
        val q=p.copy(lines=lines)
        assertEquals(q,WetCodec.decode(WetCodec.encode(q)))
        val pipes=WetEngine.calculate(q,b("10"),b("20")).filter{it.product.role==WetRole.PIPE}
        assertEquals(listOf(2L,3L),pipes.map{it.count})
        assertEquals(0,b("0.24").compareTo(WetEngine.groutRate(200000,200000,3000,b("5"),b("1.6"))))
        try{q.copy(lines=lines+lines.last());fail("Duplicate fitting accepted")}catch(_:IllegalArgumentException){}
    }
    @Test fun auditJointLimitsAndColourPacks(){
        for(f in GroutCatalogue.families){
            val g=GroutCatalogue.choice(f.key,f.colours.first());val r=WetAudit.jointRange(g)
            WetAudit.validateJoint(g,r.minMm*1000L);WetAudit.validateJoint(g,r.maxMm*1000L)
            try{WetAudit.validateJoint(g,r.maxMm*1000L+1);fail("Overwide joint")}catch(_:IllegalArgumentException){}
        }
        assertEquals(listOf(b("3"),b("10")),WetAudit.groutPacks(GroutCatalogue.choice("Kiilto","28 Sand")))
        assertEquals(listOf(b("1"),b("3"),b("10"),b("20")),WetAudit.groutPacks(GroutCatalogue.choice("Kiilto","40 Concrete")))
        assertEquals(listOf(b("5"),b("12.5")),WetAudit.groutPacks(GroutCatalogue.choice("ARDEX","basaltti")))
        assertEquals(listOf(b("5")),WetAudit.groutPacks(GroutCatalogue.choice("ARDEX","jasmin")))
        try{WetAudit.validateGroutDepth(GroutCatalogue.choice("Kiilto","40 Concrete"),b("2.99"));fail("Shallow grout")}catch(_:IllegalArgumentException){}
    }
    @Test fun legacyPurchaseRequiresReviewWithoutLosingData(){
        val p=plan("Kiilto")
        val invalid=p.copy(lines=p.lines.map{if(it.role==WetRole.DRAIN)it.copy(value=b("1"),variant="130 mm")else it})
        assertEquals(invalid,WetCodec.decode(WetCodec.encode(invalid)))
        try{WetAudit.validatePurchase(invalid,3000);fail("Unspecified drain")}catch(_:IllegalArgumentException){}
        val fixed=invalid.copy(lines=invalid.lines.map{if(it.role==WetRole.DRAIN)it.copy(variant="Kiilto Easy Kaivolaippa metal model A")else it})
        WetAudit.validatePurchase(fixed,3000)
    }
    @Test fun tapeWidthAndCartridgeVolumeChecked(){
        val p=plan("Kiilto")
        val t=p.copy(lines=p.lines.map{if(it.role==WetRole.TAPE)it.copy(value=b("10"),pack=b("100"),variant="200 mm")else it})
        assertEquals(t,WetCodec.decode(WetCodec.encode(t)))
        try{WetAudit.validatePurchase(t,3000);fail("Wrong width/roll combination")}catch(_:IllegalArgumentException){}
        WetAudit.validatePurchase(t.copy(lines=t.lines.map{if(it.role==WetRole.TAPE)it.copy(pack=b("25"))else it}),3000)
        val invalid=p.copy(lines=p.lines.map{if(it.role==WetRole.SILICONE)it.copy(pack=b("1"))else it})
        try{WetAudit.validatePurchase(invalid,3000);fail("Nonexistent cartridge")}catch(_:IllegalArgumentException){}
        val weber=plan("Weber")
        val tape=WetCatalogue.products(weber.brand,weber.grout).single{it.role==WetRole.TAPE}
        assertEquals(listOf(b("30")),WetAudit.purchasePacks(weber,tape))
    }
    @Test fun currentFinnishPacksPreserveLegacyDecode(){
        val s=plan("SCHÖNOX")
        val old=s.copy(lines=s.lines.map{when(it.role){WetRole.TAPE->it.copy(value=b("10"),pack=b("15"));WetRole.GROUT->it.copy(pack=b("5"));else->it}})
        assertEquals(old,WetCodec.decode(WetCodec.encode(old)))
        try{WetAudit.validatePurchase(old,3000);fail("Unlisted current tape roll")}catch(_:IllegalArgumentException){}
        WetAudit.validatePurchase(old.copy(lines=old.lines.map{if(it.role==WetRole.TAPE)it.copy(pack=b("30"))else it}),3000)
        val m=plan("Mapei")
        val products=WetCatalogue.products(m.brand,m.grout)
        assertEquals(listOf(b("1"),b("5"),b("10"),b("25")),WetAudit.purchasePacks(m,products.single{it.role==WetRole.PRIMER}))
        assertEquals(listOf(b("20")),WetAudit.purchasePacks(m,products.single{it.role==WetRole.ADHESIVE}))
        assertEquals(m,WetCodec.decode(WetCodec.encode(m)))
        try{WetAudit.validatePurchase(m,3000);fail("Unlisted adhesive bag")}catch(_:IllegalArgumentException){}
        WetAudit.validatePurchase(m.copy(lines=m.lines.map{if(it.role==WetRole.ADHESIVE)it.copy(pack=b("20"))else it}),3000)
    }
    @Test fun ardexSiliconeWidthRequiresReview(){
        val p=plan("ARDEX")
        val old=p.copy(siliconeWidth=b("30"),lines=p.lines.map{if(it.role==WetRole.GROUT)it.copy(pack=b("5"))else it})
        assertEquals(old,WetCodec.decode(WetCodec.encode(old)))
        try{WetAudit.validatePurchase(old,3000);fail("Silicone joint must be below 30 mm")}catch(_:IllegalArgumentException){}
        WetAudit.validatePurchase(old.copy(siliconeWidth=b("29.9")),3000)
    }
}
