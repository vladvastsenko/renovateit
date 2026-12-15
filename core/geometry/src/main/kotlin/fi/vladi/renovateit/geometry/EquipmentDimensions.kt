package fi.vladi.renovateit.geometry

/** Measurements on a wall's elevation. Installation height is the bottom edge
 * measured from the finished floor, not the top-left drawing origin. */
data class EquipmentDimensions(val left:Long,val right:Long,val top:Long,val bottom:Long,
    val width:Long,val height:Long,val depth:Long,val mountingHeight:Long)
object EquipmentDimensioning {
    fun onWall(item:RoomEquipment,room:RoomPlan,edge:Int):EquipmentDimensions?{
        if(item.edge(room)!=edge||item.footprint(room)==null)return null
        return EquipmentDimensions(item.offset,item.offset+item.width,
            room.wallHeight-item.bottom-item.height,room.wallHeight-item.bottom,
            item.width,item.height,item.depth,item.bottom)
    }
}
