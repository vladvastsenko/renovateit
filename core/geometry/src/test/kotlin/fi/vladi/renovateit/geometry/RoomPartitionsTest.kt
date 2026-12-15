package fi.vladi.renovateit.geometry
import org.junit.Assert.*
import org.junit.Test
class RoomPartitionsTest {
    private val a=PositionedRoom("a",RoomPlan.rectangle(3000000,2500000,2200000).copy(openings=listOf(
        Opening(1,500000,800000,0,2000000,OpeningKind.DOOR))),RoomPosition(0,0))
    private val b=PositionedRoom("b",RoomPlan.rectangle(1500000,2000000,2200000).copy(openings=listOf(
        Opening(3,400000,800000,0,2000000,OpeningKind.DOOR))),RoomPosition(3100000,0))
    @Test fun alignAndCutSharedDoor(){
        val pos=requireNotNull(RoomPartitions.alignDoors(b,a,RoomSide.RIGHT,100000))
        assertEquals(RoomPosition(3100000,-300000),pos)
        val wall=RoomPartitions.build(listOf(a,b.copy(position=pos))).single()
        assertEquals(100000L,wall.thickness)
        assertEquals(listOf(PlanRect(3000000,500000,3100000,1300000)),wall.passages)
        assertEquals(2,wall.solids.size)
        assertTrue(RoomPartitions.build(listOf(a,b)).single().passages.isEmpty())
    }
    @Test fun noWallAcrossLargeGapOrThirdRoom(){
        assertTrue(RoomPartitions.build(listOf(a,b.copy(position=RoomPosition(5000000,0)))).isEmpty())
        val third=PositionedRoom("c",RoomPlan.rectangle(50000,500000,2200000),RoomPosition(3025000,0))
        assertTrue(RoomPartitions.build(listOf(a,b,third)).none{it.roomA=="a"&&it.roomB=="b"})
    }
}
