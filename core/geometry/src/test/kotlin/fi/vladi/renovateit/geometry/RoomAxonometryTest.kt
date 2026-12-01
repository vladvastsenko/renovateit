package fi.vladi.renovateit.geometry

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class RoomAxonometryTest{
    @Test fun oppositeViewsCoverEveryWallWithoutShorteningHeight(){
        val room=RoomPlan.rectangle(4_000_000,3_000_000,2_500_000)
        val a=RoomAxonometry();val b=RoomAxonometry(true)
        val first=a.visibleWalls(room);val second=b.visibleWalls(room)
        assertEquals(2,first.size);assertEquals(2,second.size)
        assertTrue(first.intersect(second.toSet()).isEmpty())
        assertEquals(room.vertices.indices.toSet(),(first+second).toSet())
        for(camera in listOf(a,b)){
            val base=camera.project(0.0,0.0,0.0)
            val top=camera.project(0.0,0.0,room.wallHeight.toDouble())
            assertEquals(base.first,top.first,1e-8)
            assertEquals(room.wallHeight*cos(Math.toRadians(68.0)),base.second-top.second,1e-6)
        }
        val point=a.project(3.0,2.0,0.0);val opposite=b.project(3.0,2.0,0.0)
        assertEquals(-point.first,opposite.first,1e-8);assertEquals(-point.second,opposite.second,1e-8)
    }
    @Test fun reversedWindingStillCoversAllWalls(){
        val plan=RoomPlan.rectangle(4_000_000,3_000_000,2_500_000)
        val reversed=plan.copy(vertices=plan.vertices.reversed())
        val a=RoomAxonometry().visibleWalls(reversed)
        val b=RoomAxonometry(true).visibleWalls(reversed)
        assertEquals(reversed.vertices.indices.toSet(),(a+b).toSet())
        assertTrue(a.intersect(b.toSet()).isEmpty())
    }
}
