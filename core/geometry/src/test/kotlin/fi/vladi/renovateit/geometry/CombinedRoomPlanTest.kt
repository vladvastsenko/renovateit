package fi.vladi.renovateit.geometry
import org.junit.Assert.*
import org.junit.Test
class CombinedRoomPlanTest {
    private val a=PositionedRoom("bath",RoomPlan.rectangle(3000000,2500000,2200000),RoomPosition(0,0))
    private val b=PositionedRoom("sauna",RoomPlan.rectangle(1500000,2000000,2200000),RoomPosition(0,0))
    @Test fun adjacencyAndOverlap(){
        assertEquals(setOf("bath","sauna"),CombinedRoomPlan.overlaps(listOf(a,b)))
        val p=CombinedRoomPlan.adjacent(b,a,RoomSide.RIGHT,100000)
        assertEquals(RoomPosition(3100000,0),p)
        assertTrue(CombinedRoomPlan.overlaps(listOf(a,b.copy(position=p))).isEmpty())
        assertEquals(p,RoomPositionCodec.decode(RoomPositionCodec.encode(p)))
        for(side in RoomSide.entries)assertTrue(CombinedRoomPlan.overlaps(listOf(a,b.copy(position=CombinedRoomPlan.adjacent(b,a,side,0)))).isEmpty())
    }
    @Test fun translatedOrigin(){
        val room=a.copy(plan=a.plan.copy(vertices=a.plan.vertices.map{Point(it.x-100000,it.y-200000)}))
        assertEquals(SymbolPoint(0.0,0.0),room.outline().first())
    }
}
