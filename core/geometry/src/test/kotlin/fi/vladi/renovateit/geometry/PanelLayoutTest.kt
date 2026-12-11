package fi.vladi.renovateit.geometry
import org.junit.Assert.*
import org.junit.Test
class PanelLayoutTest {
    private val room=RoomPlan.rectangle(3000000,2000000,2200000)
    private val spec=PanelSpec(100000,2400000,PanelDirection.VERTICAL,10)
    @Test fun verticalWallAndReserve(){
        val r=PanelEngine.layout(room,spec,listOf(0))
        assertEquals(30,r.stockBoards);assertEquals(33,r.purchaseBoards)
        assertEquals(6.6,r.netAreaM2,1e-8);assertEquals(66.0,r.cutMetres,1e-8)
    }
    @Test fun windowAndCeiling(){
        val p=room.copy(openings=listOf(Opening(0,1000000,1000000,1000000,1000000,OpeningKind.WINDOW)))
        val r=PanelEngine.layout(p,spec,listOf(0,-1))
        assertEquals(11.6,r.netAreaM2,1e-8)
        assertTrue(r.faces.flatMap{it.pieces}.all{it.cutLength<=spec.stockLength+1&&it.cutWidth<=spec.coverage+1})
    }
    @Test fun horizontalShortBoardsAndCodec(){
        val h=spec.copy(direction=PanelDirection.HORIZONTAL,stockLength=1500000)
        val r=PanelEngine.layout(room,h,listOf(0))
        assertEquals(44,r.stockBoards);assertEquals(6.6,r.netAreaM2,1e-8)
        val s=PanelSaved(PanelCodec.fingerprint(room),h,listOf(0,-1))
        assertEquals(s,PanelCodec.decode(PanelCodec.encode(s)))
    }
    @Test fun lShapedCeiling(){
        val p=RoomPlan.lShape(3000000,3000000,2200000,1000000,1000000)
        assertEquals(8.0,PanelEngine.layout(p,spec,listOf(-1)).netAreaM2,1e-8)
    }
}
