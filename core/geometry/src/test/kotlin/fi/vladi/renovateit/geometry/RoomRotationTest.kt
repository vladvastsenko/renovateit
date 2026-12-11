package fi.vladi.renovateit.geometry

import org.junit.Assert.*
import org.junit.Test

class RoomRotationTest {
    private val plan=RoomPlan.rectangle(3000000,2000000,2200000)
    private val room=PositionedRoom("r",plan,RoomPosition(1000000,1000000))
    @Test fun rotateAroundCenterAndRestore(){
        var r=room
        repeat(4){
            r=r.copy(position=r.rotatedPosition())
            assertEquals(plan,r.plan)
            assertEquals(2500000L,r.position.left+r.width/2)
            assertEquals(2000000L,r.position.top+r.height/2)
            assertEquals(r.position,RoomPositionCodec.decode(RoomPositionCodec.encode(r.position)))
        }
        assertEquals(room,r)
        assertEquals("1|1000000|1000000",RoomPositionCodec.encode(room.position))
    }
    @Test fun transformedVerticesAndEquipment(){
        val r=room.copy(position=RoomPosition(0,0,1))
        assertEquals(2000000L,r.width);assertEquals(3000000L,r.height)
        assertEquals(SymbolPoint(2000000.0,0.0),r.world(0.0,0.0))
        assertEquals(SymbolPoint(1500000.0,1000000.0),r.world(1000000.0,500000.0))
        val anchor=room.copy(id="a")
        val p=CombinedRoomPlan.adjacent(r,anchor,RoomSide.RIGHT,100000)
        assertEquals(1,p.quarterTurns)
        assertTrue(CombinedRoomPlan.overlaps(listOf(anchor,r.copy(position=p))).isEmpty())
    }
    @Test fun alignRotatedDoor(){
        val a=PositionedRoom("a",RoomPlan.rectangle(3000000,2500000,2200000).copy(openings=listOf(
            Opening(1,500000,800000,0,2000000,OpeningKind.DOOR))),RoomPosition(0,0))
        val b=PositionedRoom("b",RoomPlan.rectangle(2000000,1500000,2200000).copy(openings=listOf(
            Opening(2,400000,800000,0,2000000,OpeningKind.DOOR))),RoomPosition(0,0,1))
        val p=requireNotNull(RoomPartitions.alignDoors(b,a,RoomSide.RIGHT,100000))
        assertEquals(1,p.quarterTurns)
        assertEquals(listOf(PlanRect(3000000,500000,3100000,1300000)),RoomPartitions.build(listOf(a,b.copy(position=p))).single().passages)
    }
}
