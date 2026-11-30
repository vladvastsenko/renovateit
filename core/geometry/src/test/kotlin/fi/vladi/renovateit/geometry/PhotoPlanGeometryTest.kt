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
}
