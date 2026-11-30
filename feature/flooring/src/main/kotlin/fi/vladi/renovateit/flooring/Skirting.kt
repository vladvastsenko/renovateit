package fi.vladi.renovateit.flooring

import fi.vladi.renovateit.geometry.*
import kotlin.math.ceil

data class SkirtingCut(val wall:Int,val offset:Long,val length:Long,val stock:Int,val from:Long)
data class SkirtingPlan(val lengthM:Double,val cuts:List<SkirtingCut>,val stock:Int)
object SkirtingEngine {
    // Exterior walls only; no automatic trim around obstacles.
    // Split each wall at door openings (overlaps handled as a union), then cut each
    // continuous span independently. Long spans may have intermediate joints.
    fun calculate(plan:RoomPlan,stockLength:Long,kerf:Long):SkirtingPlan {
        require(stockLength in 0..MAX_COORD && kerf>=0)
        data class Span(val wall:Int,val offset:Long,val length:Long)
        val spans=mutableListOf<Span>()
        var net=0.0
        for(i in plan.vertices.indices){
            val exact=RoomGeometry.edgeLength(plan,i)
            val limit=ceil(exact).toLong()
            val doors=plan.openings.filter{it.edge==i && it.kind==OpeningKind.DOOR}.sortedBy{it.offset}
            var start=0L
            for(o in doors) {
                if(o.offset>start){spans.add(Span(i,start,o.offset-start));net+=o.offset-start}
                start=maxOf(start,o.offset+o.width)
            }
            if(limit>start){spans.add(Span(i,start,limit-start));net+=maxOf(0.0,exact-start)}
        }
        if(stockLength==0L)return SkirtingPlan(net/1e6,emptyList(),0)
        val parts=mutableListOf<Span>()
        for(s in spans){
            var n=s.length;var offset=s.offset
            require((n-1)/stockLength+1+parts.size<=20000){"Skirting exceeds piece limit"}
            while(n>0){val take=minOf(n,stockLength);parts.add(Span(s.wall,offset,take));offset+=take;n-=take}
        }
        data class Free(val stock:Int,val from:Long,val length:Long)
        var stock=0;val free=mutableListOf<Free>();val cuts=mutableListOf<SkirtingCut>()
        for(p in parts.sortedByDescending{it.length}){
            if(Thread.currentThread().isInterrupted)throw InterruptedException()
            val i=free.indices.asSequence().filter{free[it].length>=p.length}.minByOrNull{free[it].length}
            val f=if(i!=null)free.removeAt(i) else Free(++stock,0,stockLength)
            cuts.add(SkirtingCut(p.wall,p.offset,p.length,f.stock,f.from))
            val left=f.length-p.length-kerf
            if(left>0)free.add(Free(f.stock,f.from+p.length+kerf,left))
        }
        return SkirtingPlan(net/1e6,cuts.sortedWith(compareBy<SkirtingCut>{it.wall}.thenBy{it.offset}),stock)
    }
}
