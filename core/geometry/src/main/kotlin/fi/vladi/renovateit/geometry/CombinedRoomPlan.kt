package fi.vladi.renovateit.geometry

import org.locationtech.jts.geom.Coordinate
import org.locationtech.jts.geom.GeometryFactory
import kotlin.math.*

/** Positions reference the upper left of each room's bounding box.
 * Room geometry and material coordinates are never modified. */
data class RoomPosition(val left:Long,val top:Long,val quarterTurns:Int=0){
    init { require(left in -MAX_COORD..MAX_COORD && top in -MAX_COORD..MAX_COORD && quarterTurns in 0..3) }
}
object RoomPositionCodec {
    const val KIND="room_position"
    fun encode(p:RoomPosition)=if(p.quarterTurns==0)"1|"+p.left+"|"+p.top else
        "2|"+p.left+"|"+p.top+"|"+p.quarterTurns
    fun decode(raw:String):RoomPosition{
        require(raw.length<=64)
        val p=raw.split('|')
        require((p.size==3&&p[0]=="1")||(p.size==4&&p[0]=="2"))
        return RoomPosition(p[1].toLong(),p[2].toLong(),if(p[0]=="2")p[3].toInt()else 0)
    }
}
enum class RoomSide { LEFT, RIGHT, ABOVE, BELOW }
data class PositionedRoom(val id:String,val plan:RoomPlan,val position:RoomPosition){
    val minX=plan.vertices.minOf{it.x}
    val minY=plan.vertices.minOf{it.y}
    private val localWidth=plan.vertices.maxOf{it.x}-minX
    private val localHeight=plan.vertices.maxOf{it.y}-minY
    val width=if(position.quarterTurns%2==0)localWidth else localHeight
    val height=if(position.quarterTurns%2==0)localHeight else localWidth
    fun world(x:Double,y:Double):SymbolPoint{
        val u=x-minX;val v=y-minY
        val (rx,ry)=when(position.quarterTurns){
            0->u to v
            1->(localHeight-v) to u
            2->(localWidth-u) to (localHeight-v)
            else->v to (localWidth-u)
        }
        return SymbolPoint(position.left+rx,position.top+ry)
    }
    /** Rotate around the bounding box center without mutating the local plan. */
    fun rotatedPosition():RoomPosition{
        val next=(position.quarterTurns+1)%4
        val w=if(next%2==0)localWidth else localHeight
        val h=if(next%2==0)localHeight else localWidth
        return position.copy(left=position.left+(width-w)/2,top=position.top+(height-h)/2,quarterTurns=next)
    }
    fun outline()=plan.vertices.map{world(it.x.toDouble(),it.y.toDouble())}
}
object CombinedRoomPlan {
    /** Bounding boxes are aligned at one end; the gap is the nominal partition
     * thickness for rectangular adjoining rooms, not a modeled wall solid. */
    fun adjacent(room:PositionedRoom,anchor:PositionedRoom,side:RoomSide,gap:Long):RoomPosition{
        require(room.id!=anchor.id&&gap in 0..1000000)
        val p=anchor.position
        return when(side){
            RoomSide.LEFT->room.position.copy(left=p.left-room.width-gap,top=p.top)
            RoomSide.RIGHT->room.position.copy(left=p.left+anchor.width+gap,top=p.top)
            RoomSide.ABOVE->room.position.copy(left=p.left,top=p.top-room.height-gap)
            RoomSide.BELOW->room.position.copy(left=p.left,top=p.top+anchor.height+gap)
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
