package fi.vladi.renovateit.geometry

import org.locationtech.jts.geom.Coordinate
import org.locationtech.jts.geom.GeometryFactory
import kotlin.math.*

/** Positions reference the upper left of each room's bounding box.
 * Room geometry and material coordinates are never modified. */
data class RoomPosition(val left:Long,val top:Long){
    init { require(left in -MAX_COORD..MAX_COORD && top in -MAX_COORD..MAX_COORD) }
}
object RoomPositionCodec {
    const val KIND="room_position"
    fun encode(p:RoomPosition)="1|"+p.left+"|"+p.top
    fun decode(raw:String):RoomPosition{
        require(raw.length<=64)
        val p=raw.split('|');require(p.size==3&&p[0]=="1")
        return RoomPosition(p[1].toLong(),p[2].toLong())
    }
}
enum class RoomSide { LEFT, RIGHT, ABOVE, BELOW }
data class PositionedRoom(val id:String,val plan:RoomPlan,val position:RoomPosition){
    val minX=plan.vertices.minOf{it.x}
    val minY=plan.vertices.minOf{it.y}
    val width=plan.vertices.maxOf{it.x}-minX
    val height=plan.vertices.maxOf{it.y}-minY
    fun world(x:Double,y:Double)=SymbolPoint(position.left+x-minX,position.top+y-minY)
    fun outline()=plan.vertices.map{world(it.x.toDouble(),it.y.toDouble())}
}
object CombinedRoomPlan {
    /** Bounding boxes are aligned at one end; the gap is the nominal partition
     * thickness for rectangular adjoining rooms, not a modeled wall solid. */
    fun adjacent(room:PositionedRoom,anchor:PositionedRoom,side:RoomSide,gap:Long):RoomPosition{
        require(room.id!=anchor.id&&gap in 0..1000000)
        val p=anchor.position
        return when(side){
            RoomSide.LEFT->RoomPosition(p.left-room.width-gap,p.top)
            RoomSide.RIGHT->RoomPosition(p.left+anchor.width+gap,p.top)
            RoomSide.ABOVE->RoomPosition(p.left,p.top-room.height-gap)
            RoomSide.BELOW->RoomPosition(p.left,p.top+anchor.height+gap)
        }
    }
    fun overlaps(rooms:List<PositionedRoom>):Set<String>{
        val factory=GeometryFactory()
        val polygons=rooms.map{r->val v=r.outline();factory.createPolygon((v+v.first()).map{Coordinate(it.u,it.v)}.toTypedArray())}
        val hits=mutableSetOf<String>()
        for(i in rooms.indices)for(j in i+1 until rooms.size){
            if(polygons[i].envelopeInternal.intersects(polygons[j].envelopeInternal)&&
                polygons[i].intersection(polygons[j]).area>1.0){hits.add(rooms[i].id);hits.add(rooms[j].id)}
        }
        return hits
    }
}
