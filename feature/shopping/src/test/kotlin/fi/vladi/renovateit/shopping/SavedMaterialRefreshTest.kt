package fi.vladi.renovateit.shopping
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.tiles.*
import fi.vladi.renovateit.flooring.*
import fi.vladi.renovateit.wallpaper.*
import fi.vladi.renovateit.painting.*
import fi.vladi.renovateit.math.CatalogIdentity
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal

class SavedMaterialRefreshTest{
    private fun b(v:String)=BigDecimal(v)
    private val p=RoomPlan.rectangle(4_000_000,3_000_000,2_500_000)
    private val next=p.copy(openings=listOf(Opening(0,500_000,1_000_000,0,2_000_000,OpeningKind.DOOR),Opening(1,500_000,1_000_000,1_000_000,1_000_000,OpeningKind.WINDOW)))
    private val old=TileSavedCodec.fingerprint(p)
    private val hash=TileSavedCodec.fingerprint(next)
    private val product=CatalogIdentity("p","Product","0012345678905")
    private val ts=TileSpec(500_000,500_000,0,0,0,5,b("0"),b("20"))
    private val fs=FloorSpec(1_000_000,200_000,0,0,0,0,0,0,5,b("0"),b("20"),skirtingLength=2_000_000)
    private val ps=PaperSpec(500_000,10_000_000,0,0,Match.FREE,false,0,0,0,0,0,b("0"),b("20"),b("0"),b("0"),b("0"))
    private val cs=Coating("White",0xffffff,ProductKind.PAINT,listOf(0,1),2,b("10"),RateUnit.M2_PER_L,b("0"),listOf(Can(1000,b("10"))),Goal.COST,product=product)
    @Test fun refreshAllMaterialsAndPreserveInputs(){
        assertTrue(SavedMaterialRefresh.onlyOpeningsChanged(p,next))
        assertFalse(SavedMaterialRefresh.onlyOpeningsChanged(p,next.copy(wallHeight=3_000_000)))
        val t=SavedTile(ts,Placement(),old,product=product)
        val f=SavedFloor(fs,old,product)
        val w=listOf(SavedPaper(ps,listOf(0),old,product),SavedPaper(ps.copy(width=530_000),listOf(1),old))
        val c=SavedPaint(listOf(cs),false,old)
        val wet=WaterproofPlan("Kiilto",listOf(-1,0),WaterproofEngine.products("Kiilto").map{v->
            val variant=if(v.role==WetRole.TAPE)"100 mm" else ""
            WetLine(v.role,v.suggestedRate?:if(v.areaRate)b("0.1")else b("0"),WetAudit.waterproofPacks("Kiilto",v,variant).firstOrNull()?:BigDecimal.ONE,BigDecimal.ZERO,variant)
        },BigDecimal.TEN,old)
        val a=TileSavedCodec.decode(SavedMaterialRefresh.refresh("tiles",0,TileSavedCodec.encode(t),old,next))
        assertEquals(t.copy(planHash=hash),a)
        assertTrue(TileEngine.layout(TileSurface.wall(next,0),a.spec,a.placement).stock<TileEngine.layout(TileSurface.wall(p,0),t.spec,t.placement).stock)
        assertEquals(f.copy(planHash=hash),FloorSavedCodec.decode(SavedMaterialRefresh.refresh("flooring",-1,FloorSavedCodec.encode(f),old,next)))
        assertEquals(w.map{it.copy(hash=hash)},PaperSavedCodec.decodeAll(SavedMaterialRefresh.refresh("wallpaper",-1,PaperSavedCodec.encodeAll(w),old,next)))
        assertEquals(c.copy(hash=hash),PaintSavedCodec.decode(SavedMaterialRefresh.refresh("painting",-1,PaintSavedCodec.encode(c),old,next)))
        assertEquals(wet.copy(hash=hash),WaterproofCodec.decode(SavedMaterialRefresh.refresh("waterproofing",-1,WaterproofCodec.encode(wet),old,next)))
        val reverted=SavedMaterialRefresh.refresh("tiles",0,TileSavedCodec.encode(a),hash,p)
        assertEquals(t,TileSavedCodec.decode(reverted))
    }
    @Test fun staleAndInvalidInputsAreNotSilentlyReassigned(){
        val raw=TileSavedCodec.encode(SavedTile(ts,Placement(),old))
        assertEquals(raw,SavedMaterialRefresh.refresh("tiles",0,raw,"0".repeat(64),next))
        assertEquals(raw,SavedMaterialRefresh.refresh("tiles",99,raw,old,next))
        assertEquals("invalid",SavedMaterialRefresh.refresh("tiles",0,"invalid",old,next))
        assertEquals(hash,TileSavedCodec.decode(SavedMaterialRefresh.refresh("tiles",0,raw,null,next)).planHash)
    }
}
