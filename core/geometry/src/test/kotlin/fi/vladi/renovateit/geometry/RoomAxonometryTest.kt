package fi.vladi.renovateit.geometry

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class RoomAxonometryTest{
    @Test fun oppositeViewsCoverEveryWallWithoutShorteningHeight(){
        val room=RoomPlan.rectangle(4_000_000,3_000_000,2_500_000)
        val a=RoomAxonometry();val b=RoomAxonometry(true)
        assertEquals(setOf(0,3),a.visibleWalls(room).toSet())
        assertEquals(setOf(1,2),b.visibleWalls(room).toSet())
        for(camera in listOf(a,b)){
            val base=camera.project(0.0,0.0,0.0)
            val top=camera.project(0.0,0.0,room.wallHeight.toDouble())
            assertEquals(base.first,top.first,1e-8)
            assertEquals(room.wallHeight*cos(Math.toRadians(52.0)),base.second-top.second,1e-6)
            assertTrue(camera.depth(0.0,0.0,room.wallHeight.toDouble())>camera.depth(0.0,0.0,0.0))
        }
        val point=a.project(3.0,2.0,0.0);val opposite=b.project(3.0,2.0,0.0)
        assertEquals(-point.first,opposite.first,1e-8);assertEquals(-point.second,opposite.second,1e-8)
    }
    @Test fun floorExtendsDownFromRearCornerAndBothCamerasAreAbove(){
        val w=4_000_000.0;val d=3_000_000.0;val h=2_500_000.0
        for((cam,far,near) in listOf(Triple(RoomAxonometry(),0.0 to 0.0,w to d),Triple(RoomAxonometry(true),w to d,0.0 to 0.0))){
            val rear=cam.project(far.first,far.second,0.0)
            val front=cam.project(near.first,near.second,0.0)
            val top=cam.project(far.first,far.second,h)
            assertTrue(front.second>rear.second)
            assertTrue(rear.second>top.second)
            assertTrue(cam.depth(near.first,near.second,0.0)>cam.depth(far.first,far.second,0.0))
            assertTrue(cam.depth(far.first,far.second,h)>cam.depth(far.first,far.second,0.0))
        }
    }
    @Test fun reversedWindingAndConcaveRoomsStillCoverAllWalls(){
        for(plan in listOf(RoomPlan.rectangle(4_000_000,3_000_000,2_500_000),
            RoomPlan.lShape(4_000_000,3_000_000,2_500_000,1_000_000,1_000_000),
            RoomPlan.uShape(4_000_000,3_000_000,2_500_000,1_000_000,1_000_000))){
            for(p in listOf(plan,plan.copy(vertices=plan.vertices.reversed()))){
                val a=RoomAxonometry().visibleWalls(p);val b=RoomAxonometry(true).visibleWalls(p)
                assertEquals(p.vertices.indices.toSet(),(a+b).toSet())
                assertTrue(a.intersect(b.toSet()).isEmpty())
            }
        }
    }
}
