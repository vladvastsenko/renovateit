package fi.vladi.renovateit.shopping
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.tiles.*
import fi.vladi.renovateit.flooring.*
import fi.vladi.renovateit.wallpaper.*
import fi.vladi.renovateit.painting.*
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal
class ShoppingTest {
    private fun b(v:String)=BigDecimal(v)
    private fun demand(id:String,n:String,signature:String="600/600",revision:String="r")=Demand(id,revision,id,Material.TILE,"",Measure.PIECE,b(n),listOf(Pack(b("5"),b("20"))),signature)
    private val source=SourceResult(listOf(demand("a","3"),demand("b","2")),emptyList())
    @Test fun differentWallpapersHaveIndependentShoppingRows(){
        val p=RoomPlan.rectangle(2_000_000,3_000_000,2_500_000)
        val spec=PaperSpec(500_000,10_000_000,0,0,Match.FREE,false,0,0,0,0,0,b("0"),b("20"),b("0"),b("0"),b("0"))
        val hash=PaperSavedCodec.fingerprint(p)
        val a=SavedPaper(spec,listOf(0,2),hash)
        val z=SavedPaper(spec.copy(width=530_000,rollPrice=b("35")),listOf(1,3),hash)
        val raw=PaperSavedCodec.encodeAll(listOf(a,z))
        val r=DemandEngine.collect(listOf(SourceRoom("r","Room",PlanCodec.encode(p),listOf(SavedCalculation("r","Room","wallpaper",-1,raw)))))
        assertTrue(r.warnings.isEmpty())
        assertEquals(2,r.demands.size)
        assertEquals(2,r.demands.map{it.id}.distinct().size)
        assertEquals(setOf(b("20"),b("35")),r.demands.map{it.packs.single().price}.toSet())
    }
    @Test fun catalogueIdentitySurvivesSavedTileAndShopping(){
        val p=RoomPlan.rectangle(2_000_000,2_000_000,2_500_000)
        val identity=fi.vladi.renovateit.math.CatalogIdentity("p1","Brand · Product A","0012345678905")
        val spec=TileSpec(500_000,500_000,0,0,0,5,b("0"),b("20"))
        val tile=SavedTile(spec,Placement(),TileSavedCodec.fingerprint(p),product=identity)
        val raw=TileSavedCodec.encode(tile)
        assertEquals(tile,TileSavedCodec.decode(raw))
        val r=DemandEngine.collect(listOf(SourceRoom("r","Kitchen",PlanCodec.encode(p),listOf(SavedCalculation("r","Kitchen","tiles",-1,raw)))))
        assertEquals(identity.name,r.demands.single().name)
        val row=ShoppingEngine.calculate(r,ShoppingState()).rows.single()
        assertEquals(identity.name,row.name);assertEquals(identity.barcode,row.sku)
    }
    @Test fun paintBarcodeAndColourRemainIndependent(){
        val plan=RoomPlan.rectangle(2_000_000,2_000_000,2_500_000)
        val product=fi.vladi.renovateit.math.CatalogIdentity("paint-1","Brand · Paint","0012345678905")
        val c=Coating("Brand · Paint",0xffffff,ProductKind.PAINT,listOf(0),2,b("10"),RateUnit.M2_PER_L,b("0"),listOf(Can(9000,b("45"))),Goal.COST,product=product)
        val saved=SavedPaint(listOf(c,c.copy(rgb=0x0000ff,surfaces=listOf(1))),false,PaintSavedCodec.fingerprint(plan))
        val r=DemandEngine.collect(listOf(SourceRoom("r","Room",PlanCodec.encode(plan),listOf(SavedCalculation("r","Room","painting",-1,PaintSavedCodec.encode(saved))))))
        assertEquals(2,r.demands.size)
        assertTrue(r.demands.all{it.sku==product.barcode})
        assertEquals(2,r.demands.map{it.compatibility}.distinct().size)
        val rows=ShoppingEngine.calculate(r,ShoppingState()).rows
        assertEquals(2,rows.size);assertTrue(rows.all{it.sku==product.barcode})
    }
    @Test fun marketMetadataSurvivesPruneAndCodec(){
        val market=fi.vladi.renovateit.math.ProjectMarket("GB","GBP")
        val s=ShoppingState(market=market)
        val raw=ShoppingCodec.encode(s)
        assertEquals(s,ShoppingCodec.decode(raw))
        assertEquals(market,ShoppingEngine.prune(source,ShoppingEngine.calculate(source,s),s).market)
        assertEquals("EUR",ShoppingCodec.decode("1").market.currency)
        assertTrue(runCatching{ShoppingCodec.decode("1\nM|GB|GBP\nM|DE|EUR")}.isFailure)
        assertTrue(runCatching{ShoppingCodec.decode("1\nM|GB|XYZ")}.isFailure)
    }
    @Test fun noImplicitMerge(){assertEquals(b("40"),ShoppingEngine.calculate(source,ShoppingState()).total)}
    @Test fun confirmedMergeBeforeRounding(){
        val s=ShoppingState(edits=mapOf("a" to ItemEdit("","sku"),"b" to ItemEdit("","sku")))
        val r=ShoppingEngine.calculate(source,s)
        assertEquals(1,r.rows.size);assertEquals(b("20"),r.total)
    }
    @Test fun incompatibleSkuRemainsSeparate(){
        val s=ShoppingState(edits=mapOf("a" to ItemEdit("","sku"),"b" to ItemEdit("","sku")))
        val r=ShoppingEngine.calculate(SourceResult(listOf(demand("a","3"),demand("b","2","300/300")),emptyList()),s)
        assertEquals(2,r.rows.size);assertEquals(Issue.INCOMPATIBLE,r.warnings.single().issue)
    }
    @Test fun inventoryAndRevisionSafety(){
        val row=ShoppingEngine.calculate(source,ShoppingState()).rows.first()
        val s=ShoppingState(rows=mapOf(row.id to RowEdit(b("3"),true)))
        val r=ShoppingEngine.calculate(source,s).rows.first()
        assertTrue(r.acquired);assertTrue(r.orders.isEmpty())
        val changed=ShoppingEngine.calculate(SourceResult(listOf(demand("a","3",revision="changed")),emptyList()),s).rows.single()
        assertFalse(changed.acquired);assertEquals(b("0"),changed.inventory)
    }
    @Test fun staleExcluded(){
        val p=RoomPlan.rectangle(2_000_000,2_000_000,2_500_000)
        val spec=TileSpec(500_000,500_000,0,0,0,5,b("0"),b("20"))
        val raw=TileSavedCodec.encode(SavedTile(spec,Placement(),TileSavedCodec.fingerprint(p)))
        val c=SavedCalculation("r","Kitchen","tiles",-1,raw)
        val r=DemandEngine.collect(listOf(SourceRoom("r","Kitchen",PlanCodec.encode(p.copy(wallHeight=3_000_000)),listOf(c))))
        assertTrue(r.demands.isEmpty());assertEquals(Issue.STALE,r.warnings.single().issue)
        val fresh=DemandEngine.collect(listOf(SourceRoom("r","Kitchen",PlanCodec.encode(p),listOf(c))))
        assertEquals(0,b("16").compareTo(fresh.demands.single().need))
    }
    @Test fun csvMoneyColumnsAndSummariesDeclareProjectCurrency(){
        val result=ShoppingEngine.calculate(source,ShoppingState())
        val names=result.rows.associate{it.id to "Material"}
        val rows=ShoppingCsv.reportInCurrency(result,names,List(10){"Header"},"Total","Remaining","Warning",emptyList(),fi.vladi.renovateit.math.ProjectMarket("SE","PLN"))
        assertEquals("Header (PLN)",rows.first()[6]);assertEquals("Header (PLN)",rows.first()[7])
        assertEquals("Total (PLN)",rows[rows.size-2][0]);assertEquals("Remaining (PLN)",rows.last()[0])
        assertEquals("40",rows[rows.size-2][7]);assertTrue(rows.all{it.size==10})
    }
    @Test fun csvEscapes(){assertEquals("\"'=2+2\";\"a\"\"b\"\r\n",ShoppingCsv.encode(listOf(listOf("=2+2","a\"b"))))}
    @Test fun stateRoundTrip(){
        val s=ShoppingState(mapOf("a" to ItemEdit("Плитка | 1","ABC")),mapOf("id" to RowEdit(b("1.25"),true)),listOf(Extra("x","Кисть",2,b("5.5"),true)))
        assertEquals(s,ShoppingCodec.decode(ShoppingCodec.encode(s)))
    }
    @Test fun oneMeasuredRoomSuppliesCeilingWallpaperAndParquetWithoutReenteringGeometry(){
        // Independently check a 4 x 3 x 2.5 m room, with a 1 x 2 m door on wall 0.
        // Exact idealized pack dimensions and zero flooring gap are deliberate test inputs.
        val p=RoomPlan.rectangle(4_000_000,3_000_000,2_500_000).copy(
            openings=listOf(Opening(0,0,1_000_000,0,2_000_000,OpeningKind.DOOR)))
        val hash=TileSavedCodec.fingerprint(p)
        val floor=FloorSpec(1_000_000,200_000,0,0,0,0,0,0,5,b("0"),b("20"),
            material=FloorMaterial.PARQUET,underlayPackM2=b("6"),skirtingLength=2_000_000)
        val paper=PaperSpec(500_000,10_000_000,0,0,Match.FREE,false,0,0,0,0,0,
            b("0"),b("20"),b("200"),b("1"),b("5"))
        val paint=Coating("Ceiling white",0xffffff,ProductKind.PAINT,listOf(-1),2,
            b("10"),RateUnit.M2_PER_L,b("10"),listOf(Can(3000,b("20"))),Goal.REMAINDER)
        val f=FloorEngine.layout(p,floor)
        assertEquals(12.0,f.netM2,1e-8)
        assertEquals(60,f.stock);assertEquals(12L,f.packs)
        assertEquals(13.0,f.skirtingM,1e-8)
        val w=WallpaperEngine.calculate(p,paper,listOf(0))
        assertEquals(8.0,w.netM2,1e-8)
        assertEquals(2L,w.purchasedRolls)
        assertEquals(0,b("1.6").compareTo(w.glueKg))
        val c=PaintEngine.calculate(p,listOf(paint)).materials.single()
        assertEquals(0,b("12").compareTo(c.areaM2))
        assertEquals(0,b("2.64").compareTo(c.requiredL))
        assertEquals(3000L,c.purchase.purchasedMl)
        val records=listOf(
            SavedCalculation("r","Room","flooring",-1,FloorSavedCodec.encode(SavedFloor(floor,hash))),
            SavedCalculation("r","Room","wallpaper",-1,PaperSavedCodec.encode(SavedPaper(paper,listOf(0),hash))),
            SavedCalculation("r","Room","painting",-1,PaintSavedCodec.encode(SavedPaint(listOf(paint),false,hash))))
        val source=DemandEngine.collect(listOf(SourceRoom("r","Room",PlanCodec.encode(p),records)))
        assertTrue(source.warnings.toString(),source.warnings.isEmpty())
        val result=ShoppingEngine.calculate(source,ShoppingState())
        assertTrue(result.warnings.toString(),result.warnings.isEmpty())
        fun row(m:Material)=result.rows.single{it.material==m}
        assertEquals(12L,row(Material.BOARD).orders.single().count)
        assertEquals(2L,row(Material.PAPER).orders.single().count)
        assertEquals(2L,row(Material.GLUE).orders.single().count)
        assertEquals(1L,row(Material.PAINT).orders.single().count)
        assertEquals(2L,row(Material.UNDERLAY).orders.single().count)
    }
    @Test fun allFourModulesAndAncillaryMaterials(){
        val p=RoomPlan.rectangle(2_000_000,2_000_000,2_500_000);val raw=PlanCodec.encode(p)
        val ts=TileSpec(500_000,500_000,0,0,0,5,b("0"),b("20"))
        val fs=FloorSpec(1_000_000,200_000,0,0,0,0,0,0,5,b("0"),b("20"),underlayPackM2=b("2"),underlayPrice=b("5"),skirtingLength=2_000_000,skirtingPrice=b("3"))
        val ps=PaperSpec(500_000,10_000_000,0,0,Match.FREE,false,0,0,0,0,0,b("0"),b("20"),b("200"),b("1"),b("5"),listOf(ExistingRoll(2_500_000,0)))
        val cs=Coating("White",0xffffff,ProductKind.PAINT,listOf(1),2,b("10"),RateUnit.M2_PER_L,b("0"),listOf(Can(1000,b("10")),Can(3000,b("20"))),Goal.COST)
        val records=listOf(
            SavedCalculation("r","Kitchen","tiles",-1,TileSavedCodec.encode(SavedTile(ts,Placement(),TileSavedCodec.fingerprint(p)))),
            SavedCalculation("r","Kitchen","flooring",-1,FloorSavedCodec.encode(SavedFloor(fs,FloorSavedCodec.fingerprint(p)))),
            SavedCalculation("r","Kitchen","wallpaper",-1,PaperSavedCodec.encode(SavedPaper(ps,listOf(0),PaperSavedCodec.fingerprint(p)))),
            SavedCalculation("r","Kitchen","painting",-1,PaintSavedCodec.encode(SavedPaint(listOf(cs,cs.copy(kind=ProductKind.PRIMER)),false,PaintSavedCodec.fingerprint(p)))))
        val result=DemandEngine.collect(listOf(SourceRoom("r","Kitchen",raw,records)))
        assertEquals(8,result.demands.size)
        assertEquals(setOf(Material.TILE,Material.BOARD,Material.UNDERLAY,Material.SKIRTING,Material.PAPER,Material.GLUE,Material.PAINT,Material.PRIMER),result.demands.map{it.material}.toSet())
        assertEquals(setOf(Issue.LOCAL_REMNANTS,Issue.OVERLAP),result.warnings.map{it.issue}.toSet())
        assertEquals(0,b("1").compareTo(result.demands.first{it.material==Material.PAPER}.need))
        assertTrue(ShoppingEngine.calculate(result,ShoppingState()).total.signum()>0)
    }
    @Test fun paintReoptimizesAfterCombining(){
        fun d(id:String)=Demand(id,"r",id,Material.PAINT,"White",Measure.L,b("1.2"),
            listOf(Pack(b("1"),b("10")),Pack(b("3"),b("15"))),"white")
        val src=SourceResult(listOf(d("a"),d("b")),emptyList())
        val s=ShoppingState(edits=mapOf("a" to ItemEdit("","sku"),"b" to ItemEdit("","sku")))
        val r=ShoppingEngine.calculate(src,s)
        assertEquals(b("15"),r.total);assertEquals(0,b("3").compareTo(r.rows.single().purchased))
    }
    @Test fun pruningRemovesObsoleteInventoryAndSourceEdits(){
        val r=ShoppingEngine.calculate(source,ShoppingState())
        val s=ShoppingState(edits=mapOf("old" to ItemEdit("","old"),"a" to ItemEdit("","")),rows=mapOf("old" to RowEdit(b("9"),true),r.rows.first().id to RowEdit(b("1"),false)))
        val clean=ShoppingEngine.prune(source,r,s)
        assertEquals(setOf("a"),clean.edits.keys);assertEquals(setOf(r.rows.first().id),clean.rows.keys)
    }
    @Test fun uncalculatedRoomWarningAndRemainingCost(){
        assertEquals(Issue.NO_CALCULATIONS,DemandEngine.collect(listOf(SourceRoom("r","Kitchen",null,emptyList()))).warnings.single().issue)
        val row=ShoppingEngine.calculate(source,ShoppingState()).rows.first()
        val r=ShoppingEngine.calculate(source,ShoppingState(rows=mapOf(row.id to RowEdit(acquired=true))))
        assertEquals(b("40"),r.total);assertEquals(b("20"),r.remainingCost)
    }
    @Test fun csvMultiplePackageSizesDoNotRepeatDemand(){
        val d=Demand("a","r","Room",Material.PAINT,"White",Measure.L,b("4"),
            listOf(Pack(b("1"),b("10")),Pack(b("3"),b("15"))),"white",Goal.REMAINDER)
        val r=ShoppingEngine.calculate(SourceResult(listOf(d),emptyList()),ShoppingState())
        val row=r.rows.single();assertEquals(2,row.orders.size)
        val lines=ShoppingCsv.report(r,mapOf(row.id to "White"),List(10){"H"},"Total","Remaining","Warning",listOf("Review"))
        assertTrue(lines.all{it.size==10});assertEquals("4 L",lines[1][2]);assertEquals("",lines[2][2]);assertEquals("",lines[2][3])
        assertEquals("25",lines[3][7]);assertEquals("25",lines[4][7]);assertEquals("Review",lines[5][1])
    }
    @Test fun differentNamedShadesCannotMergeEvenWithSameRgb(){
        val p=RoomPlan.rectangle(2_000_000,2_000_000,2_500_000)
        val a=ShadeRef("Tikkurila","A","A",0xffffff)
        val coating=Coating("Paint",0xffffff,ProductKind.PAINT,listOf(0),1,b("10"),RateUnit.M2_PER_L,b("0"),listOf(Can(1000,b("10"))),Goal.COST,a)
        fun source(id:String,c:Coating)=SourceRoom(id,id,PlanCodec.encode(p),listOf(SavedCalculation(id,id,"painting",-1,PaintSavedCodec.encode(SavedPaint(listOf(c),false,PaintSavedCodec.fingerprint(p))))))
        val src=DemandEngine.collect(listOf(source("a",coating),source("b",coating.copy(shade=a.copy(code="B")))))
        assertEquals(2,src.demands.size)
        val state=ShoppingState(edits=src.demands.associate{it.id to ItemEdit("","same")})
        assertEquals(2,ShoppingEngine.calculate(src,state).rows.size)
        val old=DemandEngine.collect(listOf(source("c",coating.copy(shade=null))))
        assertEquals("16777215",old.demands.single().compatibility)
    }
    @Test fun legacyWetMaterialsDoNotEnterProjectPurchases(){
        val p=RoomPlan.rectangle(2_000_000,2_000_000,2_500_000).copy(openings=listOf(Opening(0,0,1_000_000,0,2_000_000,OpeningKind.DOOR)))
        val g=GroutCatalogue.choice("Kiilto","40 Concrete")
        val wet=WetPlan("Kiilto",g,WetCatalogue.products("Kiilto",g).map{v->
            WetLine(v.role,v.suggestedRate?:if(v.areaRate)b("1")else if(v.role==WetRole.TAPE)b("4")else b("0"),
                WetAudit.purchasePacks(g,v).firstOrNull()?:b("1"),b("10"),if(v.role==WetRole.TAPE)"100 mm" else "")
        },b("5"),b("5"))
        val spec=TileSpec(500_000,500_000,3000,0,0,5,b("0"),b("20"))
        val raw=TileSavedCodec.encode(SavedTile(spec,Placement(),TileSavedCodec.fingerprint(p),g,wet))
        val r=DemandEngine.collect(listOf(SourceRoom("r","Bath",PlanCodec.encode(p),listOf(SavedCalculation("r","Bath","tiles",0,raw)))))
        assertTrue(r.warnings.isEmpty())
        assertEquals(listOf(Material.TILE),r.demands.map{it.material})
        assertTrue(ShoppingEngine.calculate(r,ShoppingState()).rows.all{it.material==Material.TILE})
    }
    @Test fun oldWetSystemsDoNotBlockTilePurchases(){
        val p=RoomPlan.rectangle(2_000_000,2_000_000,2_500_000)
        fun saved(brand:String,surface:Int,joint:Long):SavedCalculation{
            val f=GroutCatalogue.families.first{it.brand==brand}
            val g=GroutCatalogue.choice(f.key,f.colours.first())
            val wet=WetPlan(brand,g,WetCatalogue.products(brand,g).map{v->
                WetLine(v.role,v.suggestedRate?:if(v.areaRate)b("1")else b("0"),
                    WetAudit.purchasePacks(g,v).firstOrNull()?:b("1"),b("10"))
            },b("5"),b("5"))
            val spec=TileSpec(500_000,500_000,joint,0,0,5,b("0"),b("20"))
            return SavedCalculation("r","Bath","tiles",surface,TileSavedCodec.encode(SavedTile(spec,Placement(),TileSavedCodec.fingerprint(p),g,wet)))
        }
        fun collect(vararg c:SavedCalculation)=DemandEngine.collect(listOf(SourceRoom("r","Bath",PlanCodec.encode(p),c.toList())))
        val invalid=collect(saved("Kiilto",0,0))
        assertEquals(listOf(Material.TILE),invalid.demands.map{it.material})
        assertTrue(invalid.warnings.isEmpty())
        val mixed=collect(saved("Kiilto",0,3000),saved("ARDEX",1,3000))
        assertEquals(listOf(Material.TILE,Material.TILE),mixed.demands.map{it.material})
        assertTrue(mixed.warnings.isEmpty())
    }
    @Test fun standaloneWaterproofingIsIgnoredEvenWhenStale(){
        val plan=RoomPlan.rectangle(2_000_000,3_000_000,2_500_000)
        val v=WaterproofPlan("Kiilto",listOf(-1),WaterproofEngine.products("Kiilto").map{p->
            val variant=if(p.role==WetRole.TAPE)"100 mm" else ""
            WetLine(p.role,p.suggestedRate?:if(p.areaRate)BigDecimal("0.1")else BigDecimal.ZERO,
                WetAudit.waterproofPacks("Kiilto",p,variant).firstOrNull()?:BigDecimal.ONE,BigDecimal.ZERO,variant)
        },BigDecimal.ZERO,TileSavedCodec.fingerprint(plan))
        val records=listOf(SavedCalculation("r","Bath","room_type",-1,"BATHROOM"),SavedCalculation("r","Bath","waterproofing",-1,WaterproofCodec.encode(v)))
        val result=DemandEngine.collect(listOf(SourceRoom("r","Bath",PlanCodec.encode(plan),records)))
        assertTrue(result.demands.isEmpty());assertEquals(listOf(Issue.NO_CALCULATIONS),result.warnings.map{it.issue})
        val stale=DemandEngine.collect(listOf(SourceRoom("r","Bath",PlanCodec.encode(plan.copy(wallHeight=3_000_000)),records)))
        assertTrue(stale.demands.isEmpty());assertEquals(Issue.NO_CALCULATIONS,stale.warnings.single().issue)
    }
}
