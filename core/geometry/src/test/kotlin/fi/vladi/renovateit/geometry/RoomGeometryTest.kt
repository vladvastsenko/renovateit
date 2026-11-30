package fi.vladi.renovateit.geometry
import org.junit.Assert.*
import org.junit.Test
class RoomGeometryTest {
    private val m=1_000_000L
    private val rect=RoomPlan.rectangle(4*m,3*m,2_500_000)
    @Test fun rectangle() {
        val r=RoomGeometry.metrics(rect)
        assertEquals(12.0,r.netFloorM2,1e-9); assertEquals(14.0,r.perimeterM,1e-9); assertEquals(35.0,r.netWallM2,1e-9)
    }
    @Test fun lAndU() {
        assertEquals(10.0,RoomGeometry.metrics(RoomPlan.lShape(4*m,3*m,2*m,2*m,m)).netFloorM2,1e-9)
        assertEquals(10.0,RoomGeometry.metrics(RoomPlan.uShape(4*m,3*m,2*m,m,m)).netFloorM2,1e-9)
    }
    @Test fun overlapObstaclesNotDoubleSubtracted() {
        assertEquals(9.0,RoomGeometry.metrics(rect.copy(obstacles=listOf(Obstacle(0,0,2*m,m),Obstacle(m,0,2*m,m)))).netFloorM2,1e-9)
    }
    @Test fun openingAddEditDeletePreservesOtherWallsAndCodec(){
        val door=Opening(0,m,900_000,0,2*m,OpeningKind.DOOR)
        val window=Opening(2,500_000,1200_000,900_000,m,OpeningKind.WINDOW)
        val added=OpeningEdits.put(OpeningEdits.put(rect,null,door),null,window)
        assertEquals(32.0,RoomGeometry.metrics(added).netWallM2,1e-9)
        val changed=OpeningEdits.put(added,1,window.copy(edge=1,width=m))
        assertEquals(listOf(door,window.copy(edge=1,width=m)),changed.openings)
        assertEquals(32.2,RoomGeometry.metrics(changed).netWallM2,1e-9)
        assertEquals(changed,PlanCodec.decode(PlanCodec.encode(changed)))
        val removed=OpeningEdits.remove(changed,0)
        assertEquals(listOf(window.copy(edge=1,width=m)),removed.openings)
        assertEquals(34.0,RoomGeometry.metrics(removed).netWallM2,1e-9)
        assertEquals(rect.vertices,removed.vertices)
        assertTrue(runCatching{OpeningEdits.put(changed,1,window.copy(offset=4*m))}.isFailure)
        assertEquals(2,changed.openings.size)
    }
    @Test fun overlappingOpenings() {
        val a=Opening(0,0,2*m,0,m,OpeningKind.DOOR)
        val b=a.copy(offset=m)
        assertEquals(32.0,RoomGeometry.metrics(rect.copy(openings=listOf(a,b))).netWallM2,1e-9)
    }
    @Test fun diagonal() {
        val p=RoomPlan(listOf(Point(0,0),Point(3*m,0),Point(0,4*m)),2*m)
        assertEquals(6.0,RoomGeometry.metrics(p).netFloorM2,1e-9)
        assertEquals(12.0,RoomGeometry.metrics(p).perimeterM,1e-9)
    }
    @Test fun roundTrip() {
        val p=rect.copy(obstacles=listOf(Obstacle(m,m,m,m)),openings=listOf(Opening(0,m,m,0,2*m,OpeningKind.DOOR)))
        assertEquals(p,PlanCodec.decode(PlanCodec.encode(p)))
    }
    @Test(expected=IllegalArgumentException::class) fun crossing() {
        RoomGeometry.metrics(RoomPlan(listOf(Point(0,0),Point(m,m),Point(m,0),Point(0,m)),2*m))
    }
    @Test(expected=IllegalArgumentException::class) fun exteriorObstacle() {
        RoomGeometry.metrics(rect.copy(obstacles=listOf(Obstacle(3*m,0,2*m,m))))
    }
    @Test(expected=IllegalArgumentException::class) fun invalidOpening() {
        RoomGeometry.metrics(rect.copy(openings=listOf(Opening(0,3*m,2*m,0,m,OpeningKind.DOOR))))
    }
    @Test(expected=IllegalArgumentException::class) fun unknownCodecVersion() { PlanCodec.decode("2|0|||") }
    @Test fun reverseWinding() {
        assertEquals(RoomGeometry.metrics(rect),RoomGeometry.metrics(rect.copy(vertices=rect.vertices.reversed())))
    }
    @Test(expected=IllegalArgumentException::class) fun negativeRectangleRejected(){RoomPlan.rectangle(-1000,2000,3000)}
    @Test(expected=IllegalArgumentException::class) fun zeroRectangleRejected(){RoomPlan.rectangle(0,2000,3000)}
}
