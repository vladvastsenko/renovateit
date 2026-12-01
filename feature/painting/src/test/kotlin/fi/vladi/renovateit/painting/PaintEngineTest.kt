package fi.vladi.renovateit.painting
import fi.vladi.renovateit.geometry.*
import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test
class PaintEngineTest {
    private fun d(s:String)=BigDecimal(s)
    private val cans=listOf(Can(1000,d("10")),Can(3000,d("22")),Can(5000,d("30")))
    private val plan=RoomPlan.rectangle(4_000_000,3_000_000,2_500_000)
    private val c=Coating("White",0xffffff,ProductKind.PAINT,listOf(0),2,d("10"),RateUnit.M2_PER_L,d("10"),cans,Goal.COST)
    @Test fun coverageAndReserve(){
        val r=PaintEngine.calculate(plan,listOf(c)).materials.single()
        assertEquals(10.0,r.areaM2.toDouble(),1e-10)
        assertEquals(d("2.000000"),r.baseL);assertEquals(d("2.200000"),r.requiredL)
        assertEquals(3000L,r.purchase.purchasedMl);assertEquals(d("22"),r.purchase.cost)
    }
    @Test fun reciprocalRate(){
        val a=PaintEngine.calculate(plan,listOf(c)).materials.single()
        val b=PaintEngine.calculate(plan,listOf(c.copy(unit=RateUnit.L_PER_M2,rate=d("0.1")))).materials.single()
        assertEquals(a.requiredL,b.requiredL)
    }
    @Test fun doorWindowUnion(){
        val p=plan.copy(openings=listOf(Opening(0,0,1_000_000,0,2_000_000,OpeningKind.DOOR),
            Opening(0,500_000,1_000_000,0,2_000_000,OpeningKind.WINDOW)))
        assertEquals(7.0,PaintEngine.surfaces(p).first().areaM2.toDouble(),1e-9)
    }
    @Test fun guidedCeilingAssignmentWithDefaultNameAndVerifiedPack(){
        val walls=c.copy(surfaces=listOf(0,1,2,3))
        val oldCeiling=c.copy(name="Old ceiling",surfaces=listOf(-1))
        val primer=c.copy(name="Primer",kind=ProductKind.PRIMER,surfaces=listOf(-1),coats=1)
        val ceiling=Coating("Paint",0xffffff,ProductKind.PAINT,listOf(-1),2,d("5"),RateUnit.M2_PER_L,d("10"),listOf(Can(9000,d("0"))),Goal.REMAINDER)
        val groups=PaintAssignments.assign(listOf(walls,oldCeiling,primer),ceiling)
        assertEquals(listOf(walls,primer,ceiling),groups)
        val saved=PaintSavedCodec.decode(PaintSavedCodec.encode(SavedPaint(groups,false,PaintSavedCodec.fingerprint(plan))))
        val need=PaintEngine.calculate(plan,saved.coatings).materials.last()
        assertEquals(12.0,need.areaM2.toDouble(),1e-9)
        assertEquals(d("5.280000"),need.requiredL)
        assertEquals(9000L,need.purchase.purchasedMl)
        assertEquals(listOf(-1),need.coating.surfaces)
    }
    @Test fun ceilingObstaclePolicy(){
        val p=plan.copy(obstacles=listOf(Obstacle(1_000_000,1_000_000,1_000_000,1_000_000)))
        assertEquals(12.0,PaintEngine.surfaces(p).last().areaM2.toDouble(),1e-9)
        assertEquals(11.0,PaintEngine.surfaces(p,true).last().areaM2.toDouble(),1e-9)
    }
    @Test fun differentProductsAndColors(){
        val r=PaintEngine.calculate(plan,listOf(c,c.copy(name="Blue",rgb=0x0000ff,surfaces=listOf(1)),c.copy(name="Primer",kind=ProductKind.PRIMER,surfaces=listOf(0,1,-1),coats=1)))
        assertEquals(3,r.materials.size)
        assertEquals(29.5,r.materials.last().areaM2.toDouble(),1e-9)
    }
    @Test(expected=IllegalArgumentException::class) fun duplicatePaint(){PaintEngine.calculate(plan,listOf(c,c.copy(name="Other")))}
    @Test fun costVsRemainder(){
        val choices=listOf(Can(1000,d("10")),Can(5000,d("15")))
        val cost=CanOptimizer.optimize(d("2.0"),choices,Goal.COST)
        val waste=CanOptimizer.optimize(d("2.0"),choices,Goal.REMAINDER)
        assertEquals(5000L,cost.purchasedMl);assertEquals(d("15"),cost.cost)
        assertEquals(2000L,waste.purchasedMl);assertEquals(d("20"),waste.cost)
    }
    @Test fun exactCombination(){
        val r=CanOptimizer.optimize(d("7.01"),cans,Goal.COST)
        assertEquals(8000L,r.purchasedMl);assertEquals(d("52"),r.cost)
        assertEquals(listOf(3000L,5000L),r.counts.map{it.can.ml})
    }
    @Test fun zeroAndSubMl(){
        assertEquals(0L,CanOptimizer.optimize(d("0"),cans,Goal.COST).purchasedMl)
        assertEquals(1000L,CanOptimizer.optimize(d("0.000001"),cans,Goal.COST).purchasedMl)
    }
    @Test fun fractionalPricesAndZeroPrice(){
        val a=listOf(Can(750,d("4.99")),Can(2000,d("0")))
        val r=CanOptimizer.optimize(d("2.1"),a,Goal.COST)
        assertEquals(4000L,r.purchasedMl);assertEquals(0,r.cost.signum())
    }
    @Test fun exhaustiveSmallCases(){
        val random=java.util.Random(8)
        repeat(40){
            val a=listOf(Can(1000,d((1+random.nextInt(9)).toString())),Can(2000,d((1+random.nextInt(9)).toString())),Can(3000,d((1+random.nextInt(9)).toString())))
            val need=1+random.nextInt(7)
            val candidates=mutableListOf<Pair<Int,BigDecimal>>()
            for(i in 0..9)for(j in 0..9)for(k in 0..9){
                val v=i+2*j+3*k
                if(v>=need)candidates.add(v to (a[0].price*BigDecimal(i)+a[1].price*BigDecimal(j)+a[2].price*BigDecimal(k)))
            }
            for(goal in Goal.entries){
                val expected=candidates.minWith(if(goal==Goal.COST)compareBy<Pair<Int,BigDecimal>>{it.second}.thenBy{it.first}else compareBy<Pair<Int,BigDecimal>>{it.first}.thenBy{it.second})
                val r=CanOptimizer.optimize(BigDecimal(need),a,goal)
                assertEquals(expected.first*1000L,r.purchasedMl);assertEquals(expected.second,r.cost)
            }
        }
    }
    @Test(expected=IllegalArgumentException::class) fun limit(){CanOptimizer.optimize(d("100000"),listOf(Can(1,d("1"))),Goal.COST)}
    @Test fun assignTwoWallsPreservesOtherPaintAndPrimer(){
        val old=c.copy(surfaces=listOf(0,1,2,3))
        val primer=c.copy(kind=ProductKind.PRIMER,surfaces=listOf(0,1,2,3))
        val next=c.copy(name="New paint",rgb=0x0000ff,surfaces=listOf(1,3))
        val groups=PaintAssignments.assign(listOf(old,primer),next)
        assertEquals(listOf(old.copy(surfaces=listOf(0,2)),primer,next),groups)
        val saved=SavedPaint(groups,false,PaintSavedCodec.fingerprint(plan))
        assertEquals(saved,PaintSavedCodec.decode(PaintSavedCodec.encode(saved)))
        assertEquals(3,PaintEngine.calculate(plan,groups).materials.size)
    }
    @Test fun replaceOneWallOfSharedPaintGroup(){
        val old=c.copy(surfaces=listOf(0,1,2))
        val other=c.copy(name="Ceiling",surfaces=listOf(-1))
        val replacement=c.copy(name="Blue",rgb=0x0000ff,surfaces=listOf(1))
        val groups=PaintAssignments.replaceSurface(listOf(old,other),0,1,replacement)
        assertEquals(listOf(old.copy(surfaces=listOf(0,2)),replacement,other),groups)
        val saved=SavedPaint(groups,false,PaintSavedCodec.fingerprint(plan))
        assertEquals(saved,PaintSavedCodec.decode(PaintSavedCodec.encode(saved)))
        assertEquals(3,PaintEngine.calculate(plan,groups).materials.size)
    }
    @Test fun paintProductIdentityRoundTrip(){
        val product=fi.vladi.renovateit.math.CatalogIdentity("paint-1","Brand · Interior paint","0012345678905")
        val item=c.copy(cans=listOf(Can(9000,d("45"))),product=product)
        val v=SavedPaint(listOf(item,c.copy(surfaces=listOf(1))),true,PaintSavedCodec.fingerprint(plan))
        assertEquals(v,PaintSavedCodec.decode(PaintSavedCodec.encode(v)))
        assertNull(PaintSavedCodec.decodeCoating(PaintSavedCodec.encodeCoating(c)).product)
    }
    @Test fun codecRoundTrip(){
        val v=SavedPaint(listOf(c.copy(name="Белая | maali")),true,PaintSavedCodec.fingerprint(plan))
        assertEquals(v,PaintSavedCodec.decode(PaintSavedCodec.encode(v)))
        assertNotEquals(v.hash,PaintSavedCodec.fingerprint(plan.copy(wallHeight=3_000_000)))
    }
    @Test fun noPoolingDistinctColors(){
        val r=PaintEngine.calculate(plan,listOf(c.copy(surfaces=listOf(0),coats=1,rate=d("20")),c.copy(name="Blue",surfaces=listOf(1),coats=1,rate=d("20"))))
        assertEquals(2,r.materials.size)
        assertEquals(d("20"),r.total)
    }
    @Test fun reserveBeforeRoundingAvoidsExtraPackage(){
        val p=RoomPlan.rectangle(1_000_000,1_000_000,1_000_000)
        val r=PaintEngine.calculate(p,listOf(c.copy(coats=1,rate=d("3"),reserve=d("200"),cans=listOf(Can(1000,d("10")))))).materials.single()
        assertEquals(d("1.000000"),r.requiredL)
        assertEquals(1000L,r.purchase.purchasedMl)
    }
    @Test fun optionsUseIdenticalRequirements(){
        val a=listOf(Can(1000,d("10")),Can(5000,d("15")))
        val r=CanOptimizer.options(d("2.0"),a)
        assertEquals(d("15"),r.cost.cost);assertEquals(d("20"),r.remainder.cost)
        assertEquals(r.cost.requiredL,r.remainder.requiredL)
    }
    @Test fun fullyCoveredWallNeedsNoMaterial(){
        val p=plan.copy(openings=listOf(Opening(0,0,4_000_000,0,2_500_000,OpeningKind.DOOR)))
        val r=PaintEngine.calculate(p,listOf(c)).materials.single()
        assertEquals(0,r.requiredL.signum());assertEquals(0L,r.purchase.purchasedMl)
    }
    @Test fun nonRectangularCeilingAndDiagonalWall(){
        val p=RoomPlan(listOf(Point(0,0),Point(3_000_000,0),Point(0,4_000_000)),2_000_000)
        val r=PaintEngine.surfaces(p)
        assertEquals(6.0,r.last().areaM2.toDouble(),1e-10)
        assertEquals(10.0,r[1].areaM2.toDouble(),1e-10)
    }
    @Test fun largeSavedConfigurationFitsStorageLimit(){
        val packages=(1..12).map{Can(it*1000L,d("123456.123456"))}
        val groups=(0..31).map{c.copy(name="Я".repeat(80),surfaces=listOf(it),cans=packages)}
        val v=SavedPaint(groups,false,PaintSavedCodec.fingerprint(plan))
        val encoded=PaintSavedCodec.encode(v)
        assertTrue(encoded.length>8192 && encoded.length<=64000)
        assertEquals(v,PaintSavedCodec.decode(encoded))
    }
    @Test fun paletteSearchAndUniqueCodes(){
        assertEquals(81,PaintPalette.entries.size)
        assertEquals(81,PaintPalette.entries.map{it.shade.identity}.distinct().size)
        assertEquals(0xF1F1EC,PaintPalette.search("Tikkurila","f497").single().shade.rgb)
        assertEquals(0xF6F4EC,PaintPalette.search("Teknos","puddersnø").single().shade.rgb)
        assertEquals(0xDCD4C3,PaintPalette.search("Flügger","FL0603").single().shade.rgb)
    }
    @Test fun shadeSurvivesSavingAndLegacyRemainsReadable(){
        val shade=PaintPalette.search("Tikkurila","F497").single().shade
        val withShade=c.copy(rgb=shade.rgb,shade=shade)
        val v=SavedPaint(listOf(withShade,c.copy(surfaces=listOf(1))),false,PaintSavedCodec.fingerprint(plan))
        assertEquals(v,PaintSavedCodec.decode(PaintSavedCodec.encode(v)))
        val legacy=SavedPaint(listOf(c),false,PaintSavedCodec.fingerprint(plan))
        assertTrue(PaintSavedCodec.encode(legacy).startsWith("1\n"))
        assertEquals(legacy,PaintSavedCodec.decode(PaintSavedCodec.encode(legacy)))
        assertTrue(withShade.displayName.contains("F497"))
    }
    @Test(expected=IllegalArgumentException::class) fun mismatchedShadeRejected(){
        c.copy(shade=PaintPalette.entries.first().shade)
    }
    @Test fun expandedManufacturerPalettes(){
        assertEquals(setOf("Tikkurila","Teknos","Flügger","Jotun","Caparol","Dulux","Beckers"),PaintPalette.manufacturers.toSet())
        assertEquals(0xBB7D69,PaintPalette.search("Jotun","20217").single().shade.rgb)
        assertEquals(0xD3CBBF,PaintPalette.search("Jotun","12182").single().shade.rgb)
        assertEquals(0xF0ECE1,PaintPalette.search("Beckers","Mjölk").single().shade.rgb)
        assertEquals(0xF1EAE7,PaintPalette.search("Caparol","3D Cameo 30").single().shade.rgb)
        assertEquals(0xCA7C74,PaintPalette.search("Dulux","DLX1057-5").single().shade.rgb)
        assertEquals(0xDDDDDF,PaintPalette.search("Beckers","s1002r50b").single().shade.rgb)
        assertTrue(PaintPalette.manufacturers.all{PaintPalette.catalogue(it).startsWith("https://")})
        for(brand in PaintPalette.manufacturers){
            val shade=PaintPalette.search(brand,"").first().shade
            val v=c.copy(rgb=shade.rgb,shade=shade)
            assertEquals(v,PaintSavedCodec.decodeCoating(PaintSavedCodec.encodeCoating(v)))
        }
    }
}
