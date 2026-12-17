package fi.vladi.renovateit.flooring
import fi.vladi.renovateit.geometry.*
import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test
class FloorLayoutTest {
    private val m=1_000_000L
    private val s=FloorSpec(m,200_000,0,3000,0,0,0,500_000,5,BigDecimal.ZERO,BigDecimal("20"))
    @Test fun quarterTurnRetainsAllProductAndLayoutParameters(){
        val room=RoomPlan.rectangle(3*m,2*m,2_500_000)
        val spec=s.copy(material=FloorMaterial.PARQUET,angle=0.0,phase=100_000,crossPhase=20_000)
        val rotated=spec.quarterTurn()
        assertEquals(spec.copy(angle=90.0),rotated)
        assertEquals(spec,rotated.quarterTurn().quarterTurn().quarterTurn())
        val original=FloorEngine.layout(room,spec)
        val result=FloorEngine.layout(room,rotated)
        assertEquals(original.netM2,result.netM2,1e-8)
        assertEquals(result.netM2,result.pieces.sumOf{it.areaM2},1e-7)
        val saved=SavedFloor(rotated,FloorSavedCodec.fingerprint(room))
        assertEquals(saved,FloorSavedCodec.decode(FloorSavedCodec.encode(saved)))
    }
    @Test fun exactArea() {
        val r=FloorEngine.quick(2*m,m,s)
        assertEquals(2.0,r.netM2,1e-8);assertEquals(2.0,r.pieces.sumOf{it.areaM2},1e-8)
        assertEquals(15L,requireNotNull(r.purchasedBoards))
    }
    @Test fun areaOnlyCartonsSurviveSavingAndSupplyTheLayout() {
        val spec=s.copy(perPack=null,packAreaM2=BigDecimal("2.22"),kerf=0,stagger=0)
        val room=RoomPlan.rectangle(3*m,3*m,2*m)
        val saved=SavedFloor(spec,FloorSavedCodec.fingerprint(room))
        val restored=FloorSavedCodec.decode(FloorSavedCodec.encode(saved))
        assertEquals(saved,restored)
        val result=FloorEngine.layout(room,restored.spec)
        assertEquals(5L,result.packs)
        assertNull(result.purchasedBoards)
        assertEquals(BigDecimal("100"),result.total)
    }
    @Test fun gapAndObstacle() {
        val p=RoomPlan.rectangle(4*m,3*m,2*m).copy(obstacles=listOf(Obstacle(m,m,m,m)))
        val r=FloorEngine.layout(p,s.copy(gap=10_000))
        assertEquals(11.0,r.underlayM2,1e-8)
        assertEquals(10.82,r.netM2,1e-8)
    }
    @Test fun diagonal() {
        val r=FloorEngine.quick(2*m,m,s.copy(angle=45.0))
        assertEquals(2.0,r.pieces.sumOf{it.areaM2},1e-7);assertTrue(r.review>0)
    }
    @Test fun staggerViolation() {
        val r=FloorEngine.quick(3*m,m,s.copy(stagger=0,minStagger=300_000))
        assertTrue(r.staggerViolations>0);assertFalse(r.valid)
        assertEquals(0,FloorEngine.quick(3*m,m,s.copy(minStagger=300_000)).staggerViolations)
    }
    @Test fun compareFindsOffsetsThatMeetManufacturerMinimumWithoutChangingManualLayout() {
        val room=RoomPlan.rectangle(3*m,2*m,2_500_000)
        for(material in listOf(FloorMaterial.LAMINATE,FloorMaterial.PARQUET)) {
            for(step in listOf(0L,200_000L,800_000L)) {
                val spec=s.copy(material=material,minStagger=350_000,stagger=step)
                assertFalse(FloorEngine.layout(room,spec).valid)
                val options=FloorEngine.compare(room,spec)
                assertTrue(options.first().valid)
                assertTrue(options.first().spec.stagger in 350_000L..650_000L)
                assertEquals(350_000L,options.first().spec.minStagger)
                assertTrue(options.any{it.spec==spec && !it.valid})
            }
        }
    }
    @Test fun compareDoesNotInventValidPeriodicOffsetWhenMinimumExceedsHalfBoard() {
        val room=RoomPlan.rectangle(3*m,2*m,2_500_000)
        val spec=s.copy(minStagger=550_000,stagger=500_000)
        val options=FloorEngine.compare(room,spec)
        assertTrue(options.none{it.valid})
        assertTrue(options.all{it.spec.minStagger==550_000L && it.spec.stagger==500_000L})
    }
    @Test fun minimumSizes() {
        val r=FloorEngine.quick(1_100_000,250_000,s.copy(minEnd=200_000,minWidth=100_000,stagger=0))
        assertTrue(r.short>0 && r.narrow>0)
    }
    private fun piece(id:Int,l:Long,left:Boolean,right:Boolean)=BoardPiece(id,1,FloorShape(emptyList(),emptyList()),l,200_000,left,right,true,true,false,false,false,0.0)
    @Test fun oppositeLocksReuse() {
        val cuts=BoardCutPlanner.plan(listOf(piece(1,600_000,true,false),piece(2,397_000,false,true)),s)
        assertEquals(1,cuts.maxOf{it.stock});assertEquals(603_000L,cuts[1].from);assertTrue(cuts[1].endLock)
    }
    @Test fun sameLockCannotReuse() {
        val cuts=BoardCutPlanner.plan(listOf(piece(1,400_000,true,false),piece(2,400_000,true,false)),s)
        assertEquals(2,cuts.maxOf{it.stock})
    }
    @Test fun kerfPreventsReuse() {
        assertEquals(2,BoardCutPlanner.plan(listOf(piece(1,600_000,true,false),piece(2,400_000,false,true)),s).maxOf{it.stock})
    }
    @Test fun doorwayDeductionAndCosts() {
        val p=RoomPlan.rectangle(2*m,m,2*m).copy(openings=listOf(Opening(0,0,500_000,0,m,OpeningKind.DOOR),Opening(0,250_000,500_000,0,m,OpeningKind.DOOR)))
        val r=FloorEngine.layout(p,s.copy(underlayPackM2=BigDecimal("1.5"),underlayPrice=BigDecimal("10"),skirtingLength=2*m,skirtingPrice=BigDecimal("5")))
        assertEquals(5.25,r.skirtingM,1e-9);assertEquals(2L,r.underlayPacks);assertEquals(4L,r.skirtingPieces)
        assertEquals(r.packs*20+40,r.total.longValueExact())
    }
    @Test fun herringboneGlue() {
        val r=FloorEngine.quick(2*m,2*m,s.copy(pattern=FloorPattern.HERRINGBONE,connection=Connection.GLUE,angle=45.0))
        assertEquals(4.0,r.pieces.sumOf{it.areaM2},1e-7);assertTrue(r.pieces.any{it.vertical})
    }
    @Test fun arbitraryRectangleHerringboneCoversRoom(){
        val plan=RoomPlan.rectangle(4*m,3*m,2_500_000)
        val spec=s.copy(length=600_000,width=170_000,stagger=0,connection=Connection.GLUE,pattern=FloorPattern.HERRINGBONE,gap=10_000)
        for(angle in listOf(0.0,45.0)){
            val r=FloorEngine.layout(plan,spec.copy(angle=angle))
            assertEquals(3.98*2.98,r.netM2,1e-8)
            assertEquals(r.netM2,r.pieces.sumOf{it.areaM2},1e-7)
            assertTrue(r.pieces.any{it.vertical})
            assertTrue(r.pieces.any{!it.vertical})
            assertTrue(requireNotNull(r.purchasedBoards)>=r.stock)
        }
    }
    @Test(expected=IllegalArgumentException::class) fun rejectGenericClickHerringbone() { s.copy(pattern=FloorPattern.HERRINGBONE) }
    @Test fun compareRanks() { val r=FloorEngine.compare(RoomPlan.rectangle(3*m,2*m,2*m),s.copy(minEnd=300_000));assertTrue(r.size>=4);assertTrue(r.zipWithNext().all{it.first.short+it.first.narrow+it.first.staggerViolations<=it.second.short+it.second.narrow+it.second.staggerViolations}) }
    @Test fun savedRoundTrip() {
        val p=RoomPlan.rectangle(2*m,m,2*m)
        val value=SavedFloor(s,FloorSavedCodec.fingerprint(p))
        assertEquals(value,FloorSavedCodec.decode(FloorSavedCodec.encode(value)))
        assertNotEquals(value.planHash,FloorSavedCodec.fingerprint(p.copy(wallHeight=3*m)))
    }
    @Test fun rippedBoardRetainsCorrectLongEdge() {
        val p=piece(1,600_000,true,false).copy(width=120_000,fullWidth=false,originalAcross=80_000)
        val c=BoardCutPlanner.plan(listOf(p),s).single()
        assertEquals(80_000L,c.across)
        assertFalse(c.sideStartLock);assertTrue(c.sideEndLock)
    }
    @Test fun randomizedStockNeverOverlapsAndLocksArePreserved() {
        val rng=java.util.Random(37)
        for(i in 0 until 24) {
            val r=FloorEngine.quick(1_000_000L+rng.nextInt(2_000_000),800_000L+rng.nextInt(1_200_000),
                s.copy(phase=rng.nextInt(1_000_000).toLong(),crossPhase=rng.nextInt(200_000).toLong(),angle=if(i%2==0)0.0 else 45.0))
            assertEquals(r.netM2,r.pieces.sumOf{it.areaM2},1e-6)
            assertEquals(r.pieces.size,r.cuts.map{it.pieceId}.distinct().size)
            for(group in r.cuts.groupBy{it.stock}.values)for(a in group){
                val p=r.pieces[a.pieceId-1]
                assertTrue(a.from>=0 && a.from+a.length<=s.length && a.across>=0 && a.across+p.width<=s.width)
                if(p.rectangular && p.fullWidth) {
                    if(p.startLock)assertTrue(a.startLock)
                    if(p.endLock)assertTrue(a.endLock)
                }
                for(b in group.filter{it.pieceId>a.pieceId})assertTrue(a.from+a.length+s.kerf<=b.from || b.from+b.length+s.kerf<=a.from)
            }
        }
    }
    @Test fun interruptedBoardPlannerStops(){
        Thread.currentThread().interrupt()
        try{
            BoardCutPlanner.plan(listOf(piece(1,400_000,true,false)),s)
            fail("Interrupted planner continued")
        }catch(_:InterruptedException){}finally{Thread.interrupted()}
    }
}
