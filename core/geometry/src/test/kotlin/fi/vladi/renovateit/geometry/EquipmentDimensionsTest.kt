package fi.vladi.renovateit.geometry
import org.junit.Assert.*
import org.junit.Test

class EquipmentDimensionsTest {
    @Test fun installationDimensionsUseFinishedFloor(){
        val room=RoomPlan.rectangle(3000000,2500000,2200000)
        val item=RoomEquipment.onWall(room,0,EquipmentKind.VANITY,350000)
        val d=requireNotNull(EquipmentDimensioning.onWall(item,room,0))
        assertEquals(350000L,d.left);assertEquals(1150000L,d.right)
        assertEquals(1350000L,d.top);assertEquals(1950000L,d.bottom)
        assertEquals(250000L,d.mountingHeight)
        assertNull(EquipmentDimensioning.onWall(item,room,1))
        assertNull(EquipmentDimensioning.onWall(item,RoomPlan.rectangle(3100000,2500000,2200000),0))
    }
}
