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
    @Test fun importedFloorAndPaperReachCalculationsAfterCatalogRoundTrip(){
        val wood=SelectedProductSpecs.read("https://shop.example/wood",CatalogKind.PARQUET,"<h1>Oak parquet</h1>","Board width: 182 mm\nBoard length: 2190 mm\nPieces per pack: 9","wood")
        val paper=SelectedProductSpecs.read("https://shop.example/paper",CatalogKind.WALLPAPER,"<h1>Wallpaper</h1>","Roll width: 53 cm\nRoll length: 10.05 m\nPattern match: 64/32 cm","paper")
        val restored=CatalogCodec.decode(CatalogCodec.encode(listOf(wood,paper)))
        assertEquals(listOf(wood,paper),restored)
        for(card in restored){
            val surfaces=if(card.kind==CatalogKind.WALLPAPER)listOf(0)else listOf(-1)
            val calculated=RoomMaterialComparison.calculate(plan,surfaces,card,CompareSettings())
            assertTrue(calculated.packages>0)
            val records=calculated.assignments.map{SavedCalculation("r","Room",it.kind,it.surface,it.payload!!)}
            assertTrue(DemandEngine.collect(listOf(SourceRoom("r","Room",PlanCodec.encode(plan),records))).demands.isNotEmpty())
        }
    }
    @Test fun realEuropeanProductSpecsSurviveCalculationAndSavedEditorPayload(){
        val wood=SelectedProductSpecs.read("https://www.hornbach.de/p/ter-huerne-parkett-lichtbeige-eiche-landhausdiele-gebuerstet-2390-x-200-x-13-mm/5743349/",CatalogKind.PARQUET,"<h1>Ter hürne Parkett</h1>","Breite: 200 mm\nLänge: 2390 mm\nDer Paketinhalt von 7 Stück entspricht 3,346 m².","wood-de")
        val paper=SelectedProductSpecs.read("https://www.bauhaus.info/vliestapeten/tadessi-vliestapete-m1-no11309/p/MP-000036285",CatalogKind.WALLPAPER,"<h1>Tadessi Vliestapete M1-No.11309</h1>","Breite: 0,53 m\nLänge: 10,05 m\nRapporthöhe: 64 cm\nVersatz: 32 cm","paper-de")
        val (floorCard,paperCard)=CatalogCodec.decode(CatalogCodec.encode(listOf(wood,paper)))
        val floor=RoomMaterialComparison.calculate(plan,listOf(-1),floorCard,CompareSettings())
        val f=FloorSavedCodec.decode(floor.assignments.single().payload!!).spec
        assertEquals(2_390_000L,f.length);assertEquals(200_000L,f.width);assertEquals(7,f.perPack)
        val wall=RoomMaterialComparison.calculate(plan,listOf(0),paperCard,CompareSettings())
        val w=fi.vladi.renovateit.wallpaper.PaperSavedCodec.decode(wall.assignments.single().payload!!).spec
        assertEquals(530_000L,w.width);assertEquals(10_050_000L,w.rollLength);assertEquals(640_000L,w.repeat);assertEquals(320_000L,w.offset)
        assertEquals(fi.vladi.renovateit.wallpaper.Match.OFFSET,w.match)
        assertTrue(floor.packages>0);assertTrue(wall.packages>0)
    }
    @Test fun foreignPriceNeverEntersAnyFinishCalculation(){
        val cards=listOf(
            CatalogMaterial("tile",CatalogKind.TILE,"Tile",width="500",length="500",pack="4",price="250",currency="SEK"),
            CatalogMaterial("parquet",CatalogKind.PARQUET,"Wood",width="200",length="1000",pack="5",price="250",currency="SEK"),
            CatalogMaterial("laminate",CatalogKind.LAMINATE,"Laminate",width="200",length="1000",pack="5",price="250",currency="SEK"),
            CatalogMaterial("vinyl",CatalogKind.VINYL,"Vinyl",width="200",length="1000",pack="5",price="250",currency="SEK"),
            CatalogMaterial("paper",CatalogKind.WALLPAPER,"Paper",width="500",length="10000",price="250",currency="SEK"),
            CatalogMaterial("paint",CatalogKind.PAINT,"Paint",volume="3",rate="10",price="250",currency="SEK"),
            CatalogMaterial("primer",CatalogKind.PRIMER,"Primer",volume="3",rate="10",price="250",currency="SEK")
        )
        for(card in cards){
            val surfaces=if(card.kind in setOf(CatalogKind.WALLPAPER,CatalogKind.PAINT,CatalogKind.PRIMER))listOf(0)else listOf(-1)
            val converted=card.copy(price=card.priceIn("EUR"),currency="EUR")
            val r=RoomMaterialComparison.calculate(plan,surfaces,converted,CompareSettings())
            val original=RoomMaterialComparison.calculate(plan,surfaces,card,CompareSettings())
            assertEquals(card.kind.name,original.packages,r.packages)
            assertNull(r.cost)
            val records=r.assignments.map{SavedCalculation("r","Room",it.kind,it.surface,it.payload!!)}
            val source=DemandEngine.collect(listOf(SourceRoom("r","Room",PlanCodec.encode(plan),records)))
            assertTrue(source.demands.isNotEmpty())
            assertTrue(source.demands.all{d->d.packs.all{it.price.signum()==0}})
            assertEquals(0,ShoppingEngine.calculate(source,ShoppingState()).total.signum())
        }
    }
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
    @Test fun replacingOneWallKeepsOtherWallpaperAndPrimer(){
        val hash=TileSavedCodec.fingerprint(plan)
        val wallpaper=CatalogMaterial("paper",CatalogKind.WALLPAPER,"Paper",width="500",length="10000")
        val paint=CatalogMaterial("paint",CatalogKind.PAINT,"Paint",volume="3",rate="10")
        val primer=CatalogMaterial("primer",CatalogKind.PRIMER,"Primer",volume="3",rate="10")
        fun saved(v:ComparedMaterial)=v.assignments.single().let{SavedCalculation("r","Room",it.kind,it.surface,it.payload!!)}
        val records=listOf(saved(RoomMaterialComparison.calculate(plan,listOf(0,1),wallpaper,CompareSettings())),saved(RoomMaterialComparison.calculate(plan,listOf(0,1),primer,CompareSettings())))
        val candidate=RoomMaterialComparison.calculate(plan,listOf(0),paint,CompareSettings())
        val changes=RoomMaterialComparison.assignmentChanges(plan,records,candidate)
        val remaining=fi.vladi.renovateit.wallpaper.PaperSavedCodec.decodeAll(changes.single{it.kind=="wallpaper"}.payload!!)
        assertEquals(listOf(1),remaining.single().walls)
        val coatings=fi.vladi.renovateit.painting.PaintSavedCodec.decode(changes.single{it.kind=="painting"}.payload!!).coatings
        assertEquals(listOf(0,1),coatings.single{it.kind==fi.vladi.renovateit.painting.ProductKind.PRIMER}.surfaces)
        assertEquals(listOf(0),coatings.single{it.kind==fi.vladi.renovateit.painting.ProductKind.PAINT}.surfaces)
        assertEquals(hash,fi.vladi.renovateit.painting.PaintSavedCodec.decode(changes.single{it.kind=="painting"}.payload!!).hash)
    }
    @Test fun replacingFloorArchivesOldTypeAndDoesNotTouchWall(){
        val tile=CatalogMaterial("tile",CatalogKind.TILE,"Tile",width="500",length="500",pack="4")
        val wood=CatalogMaterial("wood",CatalogKind.PARQUET,"Wood",width="200",length="1000",pack="5")
        val old=RoomMaterialComparison.calculate(plan,listOf(-1),tile,CompareSettings()).assignments.single()
        val wall=RoomMaterialComparison.calculate(plan,listOf(0),tile,CompareSettings()).assignments.single()
        val records=listOf(old,wall).map{SavedCalculation("r","Room",it.kind,it.surface,it.payload!!)}
        val next=RoomMaterialComparison.calculate(plan,listOf(-1),wood,CompareSettings())
        val changes=RoomMaterialComparison.assignmentChanges(plan,records,next)
        assertEquals(setOf("tiles" to -1,"flooring" to -1),changes.map{it.kind to it.surface}.toSet())
        assertNull(changes.single{it.kind=="tiles"}.payload)
        assertNotNull(changes.single{it.kind=="flooring"}.payload)
    }
    @Test fun adhesivePresetsDoNotExposeWaterproofingAndPrimerUsesCoverage(){
        val presets=AccessoryEngine.presets(AccessorySuggestion(AccessoryKind.TILE_ADHESIVE,BigDecimal.TEN,Measure.M2))
        assertEquals(5,presets.size);assertTrue(presets.all{it.unit==Measure.KG})
        assertEquals(1L,AccessoryEngine.packages(BigDecimal("12"),BigDecimal("10"),BigDecimal("1.32"),BigDecimal.TEN,true))
    }
    @Test fun comparisonCannotBeSavedAgainstChangedPlan(){
        val card=CatalogMaterial("tile",CatalogKind.TILE,"Tile",width="500",length="500",pack="4")
        val candidate=RoomMaterialComparison.calculate(plan,listOf(-1),card,CompareSettings())
        try{RoomMaterialComparison.assignmentChanges(plan.copy(wallHeight=2_600_000),emptyList(),candidate);fail("Stale comparison accepted")}catch(_:IllegalArgumentException){}
    }
    @Test fun tileReplacementRetainsGroutAndAccessoryRevisionsDetectChanges(){
        val card=CatalogMaterial("tile",CatalogKind.TILE,"Tile",width="500",length="500",pack="4")
        val c=RoomMaterialComparison.calculate(plan,listOf(0),card,CompareSettings())
        val raw=c.assignments.single().payload!!
        val saved=TileSavedCodec.decode(raw)
        val choice=GroutCatalogue.choice("Kiilto","10 Traffic white")
        val old=SavedCalculation("r","Room","tiles",0,TileSavedCodec.encode(saved.copy(grout=choice)))
        val changes=RoomMaterialComparison.assignmentChanges(plan,listOf(old),c)
        assertEquals(choice,TileSavedCodec.decode(changes.single().payload!!).grout)
        val s=AccessorySuggestion(AccessoryKind.TILE_ADHESIVE,BigDecimal.TEN,Measure.M2)
        val key=AccessoryIdentity.key("r",s,plan,listOf(old))
        assertTrue(AccessoryIdentity.sameItem(key,"r",s))
        assertFalse(AccessoryIdentity.outdated(key,setOf(key)))
        assertTrue(AccessoryIdentity.outdated(key,setOf(AccessoryIdentity.key("r",s,plan.copy(wallHeight=2_600_000),listOf(old)))))
        val e=Extra(key,"Glue",2,BigDecimal.TEN)
        assertEquals(e,ShoppingCodec.decode(ShoppingCodec.encode(ShoppingState(extras=listOf(e)))).extras.single())
    }
    @Test fun staleAccessoryIsFlaggedInSharedShoppingEngineNotDeleted(){
        val card=CatalogMaterial("tile",CatalogKind.TILE,"Tile",width="500",length="500",pack="4")
        val c=RoomMaterialComparison.calculate(plan,listOf(-1),card,CompareSettings()).assignments.single()
        val record=SavedCalculation("r","Room",c.kind,c.surface,c.payload!!)
        val source=DemandEngine.collect(listOf(SourceRoom("r","Room",PlanCodec.encode(plan),listOf(record))))
        val ref=source.accessories!!.single{it.suggestion.kind==AccessoryKind.TILE_ADHESIVE}
        val extra=Extra(ref.key,"Glue",2,BigDecimal.TEN,true)
        val state=ShoppingState(extras=listOf(extra))
        assertTrue(ShoppingEngine.calculate(source,state).warnings.none{it.source=="Glue"})
        val changed=DemandEngine.collect(listOf(SourceRoom("r","Room",PlanCodec.encode(plan.copy(wallHeight=2_600_000)),listOf(record))))
        val result=ShoppingEngine.calculate(changed,state)
        assertTrue(result.warnings.any{it.source=="Glue"&&it.issue==Issue.STALE})
        assertTrue(result.rows.single{it.material==Material.EXTRA}.acquired)
    }
    @Test fun adhesivePresetsRespectSelectedGroutFamily(){
        val card=CatalogMaterial("tile",CatalogKind.TILE,"Tile",width="500",length="500",pack="4")
        val c=RoomMaterialComparison.calculate(plan,listOf(0),card,CompareSettings()).assignments.single()
        val saved=TileSavedCodec.decode(c.payload!!).copy(grout=GroutCatalogue.choice("Kiilto","10 Traffic white"))
        val record=SavedCalculation("r","Room","tiles",0,TileSavedCodec.encode(saved))
        val s=AccessoryEngine.suggest(plan,listOf(record)).single{it.kind==AccessoryKind.TILE_ADHESIVE}
        assertEquals("Kiilto Pro Lightfix",s.product)
        assertEquals(listOf("Kiilto Pro Lightfix"),AccessoryEngine.presets(s).map{it.name})
    }
    @Test fun wallpaperComparisonIncludesOffcutsInUnusedLength(){
        val card=CatalogMaterial("paper",CatalogKind.WALLPAPER,"Paper",width="500",length="10000")
        val r=RoomMaterialComparison.calculate(plan,listOf(0),card,CompareSettings())
        assertEquals(r.packages*10.0-r.area.toDouble()/0.5,r.unused.toDouble(),1e-8)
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
