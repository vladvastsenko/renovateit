package fi.vladi.renovateit.geometry

import org.locationtech.jts.geom.Coordinate
import org.locationtech.jts.geom.GeometryFactory
import kotlin.math.hypot
import kotlin.math.roundToLong

/** Independent furniture layer. Never subtract equipment from material surfaces. */
enum class EquipmentKind(val widthMm:Long,val depthMm:Long,val heightMm:Long,val bottomMm:Long=0) {
    VANITY(800,450,600,250), TOILET(400,650,800), SHOWER(900,900,2000),
    WASHER(600,600,850), DRYER(600,600,850,850), CABINET(350,350,1800),
    MIRROR(800,50,700,1100), RADIATOR(600,100,600,150),
    SAUNA_BENCH(1000,550,100,1050), SAUNA_HEATER(450,450,700),
    SOCKET(80,30,80,1000), SWITCH(80,30,80,1000), CUSTOM(500,500,500),
    SOFA(2000,850,850), ARMCHAIR(850,850,850), BED(1600,2000,550),
    TABLE(1200,750,750), CHAIR(450,500,850), DESK(1200,600,750),
    FRIDGE(600,650,1800), STOVE(600,600,900), DISHWASHER(600,600,850),
    BATHTUB(1700,750,550), WARDROBE(1200,600,2000)
}

/** The wall endpoints are stored rather than a mutable edge index. An altered
 * wall requires explicit reattachment; never silently move a saved object. */
data class RoomEquipment(val kind:EquipmentKind,val start:Point,val end:Point,
    val offset:Long,val width:Long,val depth:Long,val height:Long,val bottom:Long,
    val freeCenter:Point?=null,val quarterTurns:Int=0) {
    init {
        require(start!=end)
        require(quarterTurns in 0..3)
        require(freeCenter!=null || quarterTurns==0)
        require(offset in 0..MAX_COORD && bottom in 0..MAX_COORD)
        require(listOf(width,depth,height).all{it in 1..MAX_COORD})
    }
    fun edge(plan:RoomPlan):Int?=if(freeCenter!=null)null else plan.vertices.indices.firstOrNull{
        plan.vertices[it]==start && plan.vertices[(it+1)%plan.vertices.size]==end
    }
    fun footprint(plan:RoomPlan):List<Point>? {
        if(bottom+height>plan.wallHeight)return null
        val center=freeCenter
        if(center!=null){
            return runCatching{
                val points=listOf(-width/2.0 to -depth/2.0,width/2.0 to -depth/2.0,
                    width/2.0 to depth/2.0,-width/2.0 to depth/2.0).map{(u,v)->
                    val (x,y)=when(quarterTurns){0->u to v;1->-v to u;2->-u to -v;else->v to -u}
                    Point((center.x+x).roundToLong(),(center.y+y).roundToLong())
                }
                checkedFootprint(plan,points)
            }.getOrNull()
        }
        if(edge(plan)==null)return null
        val dx=(end.x-start.x).toDouble();val dy=(end.y-start.y).toDouble()
        val length=hypot(dx,dy)
        if(offset+width>length+0.001)return null
        val ccw=plan.vertices.indices.sumOf{i->
            val p=plan.vertices[i];val q=plan.vertices[(i+1)%plan.vertices.size]
            p.x.toDouble()*q.y-p.y.toDouble()*q.x
        }>0
        val ux=dx/length;val uy=dy/length
        val sign=if(ccw)1 else -1
        fun p(along:Long,inward:Long)=Point((start.x+ux*along-sign*uy*inward).roundToLong(),
            (start.y+uy*along+sign*ux*inward).roundToLong())
        return runCatching{
            val points=listOf(p(offset,0),p(offset+width,0),p(offset+width,depth),p(offset,depth))
            checkedFootprint(plan,points)
        }.getOrNull()
    }
    private fun checkedFootprint(plan:RoomPlan,points:List<Point>):List<Point>?{
        val factory=GeometryFactory()
        fun polygon(v:List<Point>)=factory.createPolygon((v+v.first()).map{Coordinate(it.x.toDouble(),it.y.toDouble())}.toTypedArray())
        val shape=polygon(points)
        return if(shape.isValid && shape.area>0 && polygon(plan.vertices).buffer(2.0).covers(shape))points else null
    }
    companion object {
        fun free(kind:EquipmentKind,center:Point,turns:Int,width:Long,depth:Long,height:Long,bottom:Long)=
            RoomEquipment(kind,Point(0,0),Point(1,0),0,width,depth,height,bottom,center,turns)
        fun onWall(plan:RoomPlan,edge:Int,kind:EquipmentKind,offset:Long=0,
            width:Long=kind.widthMm*1000,depth:Long=kind.depthMm*1000,
            height:Long=kind.heightMm*1000,bottom:Long=kind.bottomMm*1000)=
            RoomEquipment(kind,plan.vertices[edge],plan.vertices[(edge+1)%plan.vertices.size],offset,width,depth,height,bottom)
    }
}

object EquipmentCodec {
    const val KIND="equipment"
    fun encode(items:List<RoomEquipment>):String {
        require(items.size<=128)
        val free=items.any{it.freeCenter!=null}
        return (if(free)"2|" else "1|")+items.joinToString(";"){item->
            val row=listOf(item.kind.name,item.start.x,item.start.y,item.end.x,item.end.y,
                item.offset,item.width,item.depth,item.height,item.bottom).joinToString(",")
            if(!free)row else row+","+(item.freeCenter?.x?.toString()?:"_")+","+
                (item.freeCenter?.y?.toString()?:"_")+","+item.quarterTurns
        }
    }
    fun decode(raw:String):List<RoomEquipment>{
        require(raw.length<=64000 && (raw.startsWith("1|")||raw.startsWith("2|")))
        val v2=raw.startsWith("2|")
        if(raw.length==2)return emptyList()
        return raw.substring(2).split(';').also{require(it.size<=128)}.map{row->
            val v=row.split(',');require(v.size==if(v2)13 else 10)
            val center=if(v2){
                require((v[10]=="_")== (v[11]=="_"))
                if(v[10]=="_")null else Point(v[10].toLong(),v[11].toLong())
            }else null
            RoomEquipment(EquipmentKind.valueOf(v[0]),Point(v[1].toLong(),v[2].toLong()),
                Point(v[3].toLong(),v[4].toLong()),v[5].toLong(),v[6].toLong(),v[7].toLong(),v[8].toLong(),v[9].toLong(),
                center,if(v2)v[12].toInt() else 0)
        }
    }
}
