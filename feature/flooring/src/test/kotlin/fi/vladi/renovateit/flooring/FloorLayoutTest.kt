package fi.vladi.renovateit.flooring
import fi.vladi.renovateit.geometry.*
import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test
class FloorLayoutTest {
    private val m=1_000_000L
    private val s=FloorSpec(m,200_000,0,3000,0,0,0,500_000,5,BigDecimal.ZERO,BigDecimal("20"))
    @Test fun exactArea() {
        val r=FloorEngine.quick(2*m,m,s)
        assertEquals(2.0,r.netM2,1e-8);assertEquals(2.0,r.pieces.sumOf{it.areaM2},1e-8)
        assertEquals(15L,r.purchasedBoards)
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
        assertEquals(5.25,r.skirtingM,1e-9);assertEquals(2L,r.underlayPacks);assertEquals(3L,r.skirtingPieces)
        assertEquals(r.packs*20+35,r.total.longValueExact())
    }
    @Test fun herringboneGlue() {
        val r=FloorEngine.quick(2*m,2*m,s.copy(pattern=FloorPattern.HERRINGBONE,connection=Connection.GLUE,angle=45.0))
        assertEquals(4.0,r.pieces.sumOf{it.areaM2},1e-7);assertTrue(r.pieces.any{it.vertical})
    }
    @Test(expected=IllegalArgumentException::class) fun rejectGenericClickHerringbone() { s.copy(pattern=FloorPattern.HERRINGBONE) }
    @Test fun compareRanks() { val r=FloorEngine.compare(RoomPlan.rectangle(3*m,2*m,2*m),s.copy(minEnd=300_000));assertTrue(r.size>=4);assertTrue(r.zipWithNext().all{it.first.short+it.first.narrow+it.first.staggerViolations<=it.second.short+it.second.narrow+it.second.staggerViolations}) }
    @Test fun savedRoundTrip() {
        val p=RoomPlan.rectangle(2*m,m,2*m)
        val value=SavedFloor(s,FloorSavedCodec.fingerprint(p))
        assertEquals(value,FloorSavedCodec.decode(FloorSavedCodec.encode(value)))
        assertNotEquals(value.planHash,FloorSavedCodec.fingerprint(p.copy(wallHeight=3*m)))
    }
}
