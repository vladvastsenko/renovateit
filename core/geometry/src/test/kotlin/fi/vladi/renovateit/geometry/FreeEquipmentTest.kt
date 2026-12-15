package fi.vladi.renovateit.geometry
import org.junit.Assert.*
import org.junit.Test

class FreeEquipmentTest {
    private val room=RoomPlan.rectangle(3000000,2500000,2200000)
    private val item=RoomEquipment.free(EquipmentKind.CUSTOM,Point(1500000,1250000),0,800000,400000,600000,0)
    @Test fun freeRotationKeepsCenterAndSwapsBounds(){
        val p=requireNotNull(item.footprint(room))
        val q=requireNotNull(item.copy(quarterTurns=1).footprint(room))
        assertEquals(800000L,p.maxOf{it.x}-p.minOf{it.x})
        assertEquals(400000L,q.maxOf{it.x}-q.minOf{it.x})
        assertEquals(800000L,q.maxOf{it.y}-q.minOf{it.y})
        assertEquals(1500000L,(q.maxOf{it.x}+q.minOf{it.x})/2)
        assertNull(item.edge(room))
        assertTrue(EquipmentDrawing.elevation(item,room,0).isEmpty())
        assertTrue(EquipmentDrawing.volume(item,room).isNotEmpty())
    }
    @Test fun mixedCodecAndLegacy(){
        val wall=RoomEquipment.onWall(room,0,EquipmentKind.VANITY)
        assertTrue(EquipmentCodec.encode(listOf(wall)).startsWith("1|"))
        val items=listOf(wall,item.copy(quarterTurns=3))
        val raw=EquipmentCodec.encode(items)
        assertTrue(raw.startsWith("2|"))
        assertEquals(items,EquipmentCodec.decode(raw))
        assertNull(item.copy(freeCenter=Point(0,0)).footprint(room))
    }
}
