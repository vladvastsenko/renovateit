package fi.vladi.renovateit.geometry
import org.junit.Assert.*
import org.junit.Test
class PhotoPlanGeometryTest {
    @Test fun nonSquareImageKeepsPhysicalAspect(){
        val p=listOf(ImagePoint(.1,.2),ImagePoint(.6,.2),ImagePoint(.6,.7),ImagePoint(.1,.7))
        val r=PhotoPlanGeometry.trace(p,p[0],p[1],4_000_000,2_500_000,2.0)
        assertEquals(8.0,RoomGeometry.metrics(r).netFloorM2,0.00001)
        assertEquals(2_000_000L,r.vertices[2].y)
        assertEquals(r,PlanCodec.decode(PlanCodec.encode(r)))
    }
    @Test(expected=IllegalArgumentException::class) fun zeroReferenceRejected(){
        val p=listOf(ImagePoint(0.0,0.0),ImagePoint(1.0,0.0),ImagePoint(1.0,1.0))
        PhotoPlanGeometry.trace(p,p[0],p[0],1_000_000,2_500_000,1.0)
    }
    @Test(expected=IllegalArgumentException::class) fun crossedOutlineRejected(){
        val p=listOf(ImagePoint(0.0,0.0),ImagePoint(1.0,1.0),ImagePoint(0.0,1.0),ImagePoint(1.0,0.0))
        PhotoPlanGeometry.trace(p,p[0],p[1],1_000_000,2_500_000,1.0)
    }
    @Test fun perspectiveRectangleRecoversKnownDimensions(){
        val corners=listOf(ImagePoint(.3,.2),ImagePoint(.7,.2),ImagePoint(.9,.8),ImagePoint(.1,.8))
        val r=PhotoPlanGeometry.perspective(corners,corners,4_000_000,3_000_000,2_500_000)
        assertEquals(12.0,RoomGeometry.metrics(r).netFloorM2,0.00001)
        assertEquals(4_000_000L,r.vertices[1].x)
        assertEquals(3_000_000L,r.vertices[2].y)
    }
    @Test(expected=IllegalArgumentException::class) fun crossedReferenceRejected(){
        val p=listOf(ImagePoint(.1,.1),ImagePoint(.9,.9),ImagePoint(.9,.1),ImagePoint(.1,.9))
        PhotoPlanGeometry.perspective(p,p,1_000_000,1_000_000,2_500_000)
    }
}
