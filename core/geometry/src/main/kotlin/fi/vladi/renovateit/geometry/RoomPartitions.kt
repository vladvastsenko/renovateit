package fi.vladi.renovateit.geometry

import kotlin.math.*

/** Plan-only partition geometry between rectangular rooms. Never changes the
 * room polygons, finish quantities or opening records. */
data class PlanRect(val left:Long,val top:Long,val right:Long,val bottom:Long){
    init { require(right>left&&bottom>top) }
    fun intersects(other:PlanRect)=left<other.right&&right>other.left&&top<other.bottom&&bottom>other.top
    fun points()=listOf(SymbolPoint(left.toDouble(),top.toDouble()),SymbolPoint(right.toDouble(),top.toDouble()),
        SymbolPoint(right.toDouble(),bottom.toDouble()),SymbolPoint(left.toDouble(),bottom.toDouble()))
}
data class Partition(val roomA:String,val roomB:String,val thickness:Long,val solids:List<PlanRect>,val passages:List<PlanRect>)
object RoomPartitions {
    private data class Span(val start:Long,val end:Long)
    private fun box(r:PositionedRoom)=PlanRect(r.position.left,r.position.top,r.position.left+r.width,r.position.top+r.height)
    private fun rectangular(r:PositionedRoom):Boolean {
        val b=box(r)
        return r.outline().size==4&&r.outline().toSet()==b.points().toSet()
    }
    private fun doors(r:PositionedRoom,vertical:Boolean,fixed:Long):List<Span>{
        return r.plan.openings.filter{it.kind==OpeningKind.DOOR}.mapNotNull{o->
            val a=r.plan.vertices[o.edge];val b=r.plan.vertices[(o.edge+1)%r.plan.vertices.size]
            val u=r.world(a.x.toDouble(),a.y.toDouble());val v=r.world(b.x.toDouble(),b.y.toDouble())
            if(vertical&&(u.u!=fixed.toDouble()||v.u!=fixed.toDouble())||
                !vertical&&(u.v!=fixed.toDouble()||v.v!=fixed.toDouble()))return@mapNotNull null
            val start=if(vertical)u.v else u.u;val end=if(vertical)v.v else v.u
            val sign=if(end>=start)1 else -1
            val l=start.roundToLong()+sign*o.offset;val h=l+sign*o.width
            Span(minOf(l,h),maxOf(l,h))
        }
    }
    /** Align only an unambiguous single equal-width door on each facing side.
     * The selected room moves, never the existing doors. */
    fun alignDoors(room:PositionedRoom,anchor:PositionedRoom,side:RoomSide,gap:Long):RoomPosition?{
        if(!rectangular(room)||!rectangular(anchor))return null
        val base=CombinedRoomPlan.adjacent(room,anchor,side,gap)
        val moved=room.copy(position=base);val a=box(anchor);val b=box(moved)
        val vertical=side==RoomSide.LEFT||side==RoomSide.RIGHT
        val (af,bf)=when(side){
            RoomSide.LEFT->a.left to b.right
            RoomSide.RIGHT->a.right to b.left
            RoomSide.ABOVE->a.top to b.bottom
            RoomSide.BELOW->a.bottom to b.top
        }
        val ad=doors(anchor,vertical,af).singleOrNull()?:return null
        val bd=doors(moved,vertical,bf).singleOrNull()?:return null
        if(ad.end-ad.start!=bd.end-bd.start)return null
        val delta=ad.start-bd.start
        return if(vertical)RoomPosition(base.left,base.top+delta)else RoomPosition(base.left+delta,base.top)
    }
    fun build(rooms:List<PositionedRoom>):List<Partition>{
        val result=mutableListOf<Partition>()
        for(i in rooms.indices)for(j in i+1 until rooms.size){
            val a=rooms[i];val b=rooms[j]
            if(!rectangular(a)||!rectangular(b))continue
            val ra=box(a);val rb=box(b)
            val vertical=ra.right<=rb.left||rb.right<=ra.left
            val horizontal=ra.bottom<=rb.top||rb.bottom<=ra.top
            if(vertical==horizontal)continue
            val (lo,hi,from,to)=if(vertical){
                val l=minOf(ra.right,rb.right);val h=maxOf(ra.left,rb.left)
                listOf(l,h,maxOf(ra.top,rb.top),minOf(ra.bottom,rb.bottom))
            }else{
                val l=minOf(ra.bottom,rb.bottom);val h=maxOf(ra.top,rb.top)
                listOf(l,h,maxOf(ra.left,rb.left),minOf(ra.right,rb.right))
            }
            if(hi-lo !in 1..1000000||to<=from)continue
            fun rect(s:Long,e:Long)=if(vertical)PlanRect(lo,s,hi,e)else PlanRect(s,lo,e,hi)
            val strip=rect(from,to)
            // Do not infer walls across an intervening room.
            if(rooms.indices.any{k->k!=i&&k!=j&&box(rooms[k]).intersects(strip)})continue
            val af=if(vertical){if(ra.right==lo)lo else hi}else{if(ra.bottom==lo)lo else hi}
            val bf=if(af==lo)hi else lo
            val ad=doors(a,vertical,af);val bd=doors(b,vertical,bf)
            val matches=ad.filter{it in bd&&it.start>=from&&it.end<=to}.distinct().sortedBy{it.start}
            val solid=mutableListOf<PlanRect>();val passage=mutableListOf<PlanRect>();var cursor=from
            for(d in matches){
                if(d.start>cursor)solid.add(rect(cursor,d.start))
                if(d.end>maxOf(cursor,d.start))passage.add(rect(maxOf(cursor,d.start),d.end))
                cursor=maxOf(cursor,d.end)
            }
            if(cursor<to)solid.add(rect(cursor,to))
            result.add(Partition(a.id,b.id,hi-lo,solid,passage))
        }
        return result
    }
}
