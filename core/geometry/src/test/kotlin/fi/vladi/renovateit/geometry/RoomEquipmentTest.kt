package fi.vladi.renovateit.geometry

import org.junit.Assert.*
import org.junit.Test

class RoomEquipmentTest {
    private val plan=RoomPlan.rectangle(3000000,2500000,2200000)
    @Test fun roundTripAndIndependentGeometry(){
        val item=RoomEquipment.onWall(plan,0,EquipmentKind.VANITY,350000)
        assertEquals(listOf(item),EquipmentCodec.decode(EquipmentCodec.encode(listOf(item))))
        assertEquals(emptyList<RoomEquipment>(),EquipmentCodec.decode("1|"))
        assertEquals(listOf(Point(350000,0),Point(1150000,0),Point(1150000,450000),Point(350000,450000)),item.footprint(plan))
        assertEquals(7.5,RoomGeometry.metrics(plan).netFloorM2,0.000001)
    }
    @Test fun everyWallAndReversedWinding(){
        for(p in listOf(plan,plan.copy(vertices=plan.vertices.reversed()))){
            for(edge in p.vertices.indices)assertNotNull(RoomEquipment.onWall(p,edge,EquipmentKind.VANITY).footprint(p))
        }
    }
    @Test fun staleWallAndOutOfBounds(){
        val item=RoomEquipment.onWall(plan,0,EquipmentKind.VANITY)
        assertNull(item.footprint(RoomPlan.rectangle(3100000,2500000,2200000)))
        assertNull(item.copy(offset=2900000).footprint(plan))
        assertNull(item.copy(bottom=2000000).footprint(plan))
        assertNull(item.copy(depth=2600000).footprint(plan))
    }
    @Test fun newFurnitureCanBeResizedMovedAndRestored(){
        val room=RoomPlan.rectangle(5000000,4000000,2500000)
        for(kind in listOf(EquipmentKind.SOFA,EquipmentKind.ARMCHAIR,EquipmentKind.BED,EquipmentKind.TABLE,EquipmentKind.CHAIR,EquipmentKind.DESK,EquipmentKind.FRIDGE,EquipmentKind.STOVE,EquipmentKind.DISHWASHER,EquipmentKind.BATHTUB,EquipmentKind.WARDROBE)){
            val item=RoomEquipment.free(kind,Point(2500000,2000000),1,kind.widthMm*1000,kind.depthMm*1000,kind.heightMm*1000,0)
            assertNotNull(item.footprint(room))
            val edited=item.copy(width=item.width+10000,freeCenter=Point(2600000,2000000),quarterTurns=2)
            assertNotNull(edited.footprint(room))
            assertEquals(listOf(edited),EquipmentCodec.decode(EquipmentCodec.encode(listOf(edited))))
        }
    }
    @Test(expected=IllegalArgumentException::class) fun rejectMalformed(){EquipmentCodec.decode("1|VANITY")}
}
