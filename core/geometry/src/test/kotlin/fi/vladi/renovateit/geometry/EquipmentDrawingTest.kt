package fi.vladi.renovateit.geometry

import org.junit.Assert.*
import org.junit.Test

class EquipmentDrawingTest {
    private val room=RoomPlan.rectangle(3000000,2500000,2200000)
    @Test fun allPresetsHaveNormalizedSymbols(){
        for(k in EquipmentKind.entries)for(front in listOf(true,false)){
            val strokes=EquipmentDrawing.symbol(k,front)
            assertTrue(strokes.isNotEmpty())
            assertTrue(strokes.flatten().all{it.u in 0.0..1.0 && it.v in 0.0..1.0})
        }
    }
    @Test fun mountingHeightAndWidthAreShared(){
        val item=RoomEquipment.onWall(room,0,EquipmentKind.VANITY,350000)
        val pts=EquipmentDrawing.elevation(item,room,0).flatten()
        assertEquals(350000.0,pts.minOf{it.u},.001)
        assertEquals(1150000.0,pts.maxOf{it.u},.001)
        assertEquals(1350000.0,pts.minOf{it.v},.001)
        assertEquals(1950000.0,pts.maxOf{it.v},.001)
        assertTrue(EquipmentDrawing.elevation(item,room,1).isEmpty())
        val box=EquipmentDrawing.volume(item,room).flatten()
        assertEquals(250000.0,box.minOf{it.z},.001)
        assertEquals(850000.0,box.maxOf{it.z},.001)
        assertTrue(EquipmentDrawing.plan(item,room).isNotEmpty())
    }
    @Test fun staleWallDoesNotRender(){
        val item=RoomEquipment.onWall(room,0,EquipmentKind.VANITY)
        val changed=RoomPlan.rectangle(3100000,2500000,2200000)
        assertTrue(EquipmentDrawing.plan(item,changed).isEmpty())
        assertTrue(EquipmentDrawing.volume(item,changed).isEmpty())
        assertTrue(EquipmentDrawing.elevation(item,changed,0).isEmpty())
    }
}
