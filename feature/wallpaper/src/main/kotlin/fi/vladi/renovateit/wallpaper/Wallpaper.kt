package fi.vladi.renovateit.wallpaper

import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.math.Procurement
import org.locationtech.jts.geom.*
import org.locationtech.jts.operation.overlayng.OverlayNG
import org.locationtech.jts.operation.overlayng.OverlayNGRobust
import java.math.BigDecimal
import kotlin.math.*

enum class Match { FREE, STRAIGHT, OFFSET }
data class ExistingRoll(val length:Long,val phase:Long)
data class PaperSpec(val width:Long,val rollLength:Long,val repeat:Long,val offset:Long,
    val match:Match,val reverse:Boolean,val topTrim:Long,val bottomTrim:Long,
    val firstPhase:Long,val rollPhase:Long,val horizontalShift:Long,
    val reserve:BigDecimal,val rollPrice:BigDecimal,val glueGramsM2:BigDecimal,
    val gluePackKg:BigDecimal,val gluePrice:BigDecimal,val existing:List<ExistingRoll> = emptyList()) {
    init {
        require(width in 1..MAX_COORD && rollLength in 1..MAX_COORD)
        require(repeat in 0..rollLength && offset>=0 && firstPhase>=0 && rollPhase>=0)
        if(match!=Match.FREE) {
            require(repeat>0 && firstPhase<repeat && rollPhase<repeat)
            require(if(match==Match.OFFSET) offset in 1 until repeat else offset==0L)
        }
        // Reversing a patterned strip also reverses the motif itself: without a product
        // specific symmetry model we only allow reverse hanging for free match.
        require(!reverse || match==Match.FREE)
        require(topTrim in 0..rollLength && bottomTrim in 0..rollLength && horizontalShift in -MAX_COORD..MAX_COORD)
        require(reserve.signum()>=0 && reserve<=BigDecimal("1000") && rollPrice.signum()>=0)
        require(glueGramsM2.signum()>=0 && gluePackKg.signum()>=0 && gluePrice.signum()>=0)
        require(glueGramsM2.signum()==0 || gluePackKg.signum()>0)
        require(existing.size<=128 && existing.all{it.length in 1..rollLength && it.phase in 0 until period})
    }
    val period get()=if(match==Match.FREE) 1L else repeat
}
data class PaperPoint(val x:Double,val y:Double)
data class PaperShape(val shell:List<PaperPoint>,val holes:List<List<PaperPoint>>)
data class PaperWall(val index:Int,val width:Long,val height:Long,val shapes:List<PaperShape>)
data class PaperPiece(val id:Int,val wall:Int,val strip:Int,val top:Long,val bottom:Long,
    val cutLength:Long,val phase:Long,val reversed:Boolean,val shapes:List<PaperShape>,val areaM2:Double,
    val sourceAcross:Long=0,val visibleWidth:Long=0)
data class RollCut(val piece:Int,val roll:Int,val start:Long,val end:Long,val skipped:Long,val phase:Long)
data class PaperRoll(val id:Int,val cuts:List<RollCut>,val remaining:Long,val capacity:Long,val startPhase:Long,val existing:Boolean)
data class PaperResult(val spec:PaperSpec,val walls:List<PaperWall>,val pieces:List<PaperPiece>,
    val rolls:List<PaperRoll>,val purchasedRolls:Long,val netM2:Double,val glueKg:BigDecimal,
    val gluePacks:Long,val total:BigDecimal) {
    val cutLength get()=pieces.sumOf{it.cutLength}
    val phaseWaste get()=rolls.sumOf{r->r.cuts.sumOf{it.skipped}}
    val remaining get()=rolls.sumOf{it.remaining}
    val newRolls get()=rolls.count{!it.existing}
    val existingUsed get()=rolls.count{it.existing}
}
object RollPlanner {
    private data class Stock(val id:Int,val capacity:Long,val phase:Long,val existing:Boolean,var end:Long=0,val cuts:MutableList<RollCut> = mutableListOf())
    private fun allocate(pieces:List<PaperPiece>,s:PaperSpec):List<PaperRoll> {
        val stocks=s.existing.mapIndexed{i,r->Stock(i+1,r.length,r.phase,true)}.toMutableList()
        fun skip(p:PaperPiece,r:Stock)=Math.floorMod(p.phase-Math.floorMod(r.phase+r.end,s.period),s.period)
        for(p in pieces) {
            if(Thread.currentThread().isInterrupted) throw InterruptedException()
            require(p.cutLength in 1..s.rollLength && p.phase in 0 until s.period)
            val chosen=stocks.asSequence().filter{it.end+skip(p,it)+p.cutLength<=it.capacity}
                .minWithOrNull(compareBy<Stock>{!it.existing}.thenBy{it.capacity-it.end-skip(p,it)-p.cutLength}.thenBy{skip(p,it)}.thenBy{it.id})
                ?:Stock(stocks.size+1,s.rollLength,Math.floorMod(s.rollPhase,s.period),false).also{stocks.add(it)}
            val waste=skip(p,chosen)
            val start=chosen.end+waste;val end=start+p.cutLength
            require(end<=chosen.capacity){"Piece cannot fit a roll at required phase"}
            chosen.cuts.add(RollCut(p.id,chosen.id,start,end,waste,p.phase));chosen.end=end
        }
        return stocks.filter{it.cuts.isNotEmpty()}.map{PaperRoll(it.id,it.cuts.toList(),it.capacity-it.end,it.capacity,it.phase,it.existing)}
    }
    fun plan(pieces:List<PaperPiece>,s:PaperSpec):List<PaperRoll> {
        val orders=listOf(pieces,pieces.sortedWith(compareByDescending<PaperPiece>{it.cutLength}.thenBy{it.id}),
            pieces.sortedWith(compareBy<PaperPiece>{it.phase}.thenByDescending{it.cutLength}.thenBy{it.id}))
        val candidates=orders.mapNotNull{order->try{allocate(order,s)}catch(_:IllegalArgumentException){null}}
        require(candidates.isNotEmpty()){"No feasible roll allocation"}
        return candidates.minWith(compareBy<List<PaperRoll>>{r->r.count{!it.existing}}.thenBy{r->r.sumOf{it.cuts.sumOf{c->c.skipped}}}.thenBy{it.size})
    }
}
object WallpaperEngine {
    private val f=GeometryFactory()
    private fun rect(x:Double,y:Double,w:Double,h:Double):Geometry=f.toGeometry(Envelope(x,x+w,y,y+h))
    private fun polys(g:Geometry):List<Polygon> = when(g) {
        is Polygon -> if(g.area>0)listOf(g)else emptyList()
        is GeometryCollection -> (0 until g.numGeometries).flatMap{polys(g.getGeometryN(it))}
        else -> emptyList()
    }
    private fun shape(p:Polygon):PaperShape {
        fun ring(l:LineString)=l.coordinates.dropLast(1).map{PaperPoint(it.x,it.y)}
        return PaperShape(ring(p.exteriorRing),(0 until p.numInteriorRing).map{ring(p.getInteriorRingN(it))})
    }
    private fun diff(a:Geometry,b:Geometry)=OverlayNGRobust.overlay(a,b,OverlayNG.DIFFERENCE)
    private fun intersection(a:Geometry,b:Geometry)=OverlayNGRobust.overlay(a,b,OverlayNG.INTERSECTION)
    fun calculate(plan:RoomPlan,s:PaperSpec,wallIndices:List<Int> = plan.vertices.indices.toList()):PaperResult {
        RoomGeometry.metrics(plan)
        require(wallIndices.isNotEmpty() && wallIndices.distinct().size==wallIndices.size && wallIndices.all{it in plan.vertices.indices})
        val walls=mutableListOf<PaperWall>();val pieces=mutableListOf<PaperPiece>()
        var net=0.0
        for(edge in wallIndices) {
            val width=RoomGeometry.edgeLength(plan,edge)
            val height=plan.wallHeight
            var g=rect(0.0,0.0,width,height.toDouble())
            for(o in plan.openings.filter{it.edge==edge}) {
                g=diff(g,rect(o.offset.toDouble(),(height-o.sill-o.height).toDouble(),o.width.toDouble(),o.height.toDouble()))
            }
            net+=g.area/1e12
            walls.add(PaperWall(edge,ceil(width).toLong(),height,polys(g).map(::shape)))
            val origin=Math.floorMod(s.horizontalShift,s.width)
            val first=if(origin==0L)0L else -1L
            val last=ceil((width-origin)/s.width).toLong()-1
            require(last-first+1 in 1..10000 && last-first+1+pieces.size<=10000)
            for(i in first..last) {
                if(Thread.currentThread().isInterrupted)throw InterruptedException()
                val x=origin+i*s.width
                val band=intersection(g,rect(x.toDouble(),0.0,s.width.toDouble(),height.toDouble()))
                // Project the clipped polygons onto the vertical axis. Overlapping spans
                // stay a single full-width blank; only entirely absent cross-sections
                // may separate short pieces (e.g. above and below a wide window).
                val groups=mutableListOf<MutableList<Polygon>>()
                var end=Double.NEGATIVE_INFINITY
                for(p in polys(band).sortedBy{it.envelopeInternal.minY}) {
                    val e=p.envelopeInternal
                    if(groups.isEmpty()||e.minY>end) {groups.add(mutableListOf(p));end=e.maxY}
                    else {groups.last().add(p);end=maxOf(end,e.maxY)}
                }
                val strip=(i-first).toInt()+1
                val shift=if(s.match==Match.OFFSET)Math.floorMod((strip-1L)*s.offset,s.period) else 0L
                for(group in groups) {
                    val top=floor(group.minOf{it.envelopeInternal.minY}).toLong()
                    val bottom=ceil(group.maxOf{it.envelopeInternal.maxY}).toLong()
                    val cut=bottom-top+s.topTrim+s.bottomTrim
                    val phase=Math.floorMod(s.firstPhase+shift+top-s.topTrim,s.period)
                    require(pieces.size<10000)
                    val reversed=s.reverse && strip%2==0
                    val left=floor(group.minOf{it.envelopeInternal.minX}-x).toLong().coerceIn(0,s.width)
                    val right=ceil(group.maxOf{it.envelopeInternal.maxX}-x).toLong().coerceIn(left,s.width)
                    val across=if(reversed)s.width-right else left
                    pieces.add(PaperPiece(pieces.size+1,edge,strip,top,bottom,cut,phase,reversed,
                        group.map(::shape),group.sumOf{it.area}/1e12,across,right-left))
                }
            }
        }
        require(abs(net-pieces.sumOf{it.areaM2})<=maxOf(1e-7,net*1e-10)){"Wall area mismatch"}
        val rolls=RollPlanner.plan(pieces,s)
        val count=Procurement.packs(BigDecimal.valueOf(rolls.count{!it.existing}.toLong()),BigDecimal.ONE,s.reserve)
        val glue=BigDecimal.valueOf(net).multiply(s.glueGramsM2).movePointLeft(3)
        val gluePacks=if(s.gluePackKg.signum()>0)Procurement.packs(glue,s.gluePackKg,s.reserve)else 0L
        return PaperResult(s,walls,pieces,rolls,count,net,glue,gluePacks,
            Procurement.cost(count,s.rollPrice)+Procurement.cost(gluePacks,s.gluePrice))
    }
    fun compare(plan:RoomPlan,s:PaperSpec,walls:List<Int>):List<PaperResult> {
        val candidates=listOf(s,s.copy(horizontalShift=0),s.copy(horizontalShift=s.width/2),
            s.copy(horizontalShift=s.width/4),s.copy(horizontalShift=s.width*3/4)).distinct()
        val results=candidates.mapNotNull{candidate->try{calculate(plan,candidate,walls)}catch(_:IllegalArgumentException){null}}
        require(results.isNotEmpty()){"No feasible wallpaper layout"}
        return results.sortedWith(compareBy<PaperResult>{it.purchasedRolls}.thenBy{it.newRolls}.thenBy{it.phaseWaste}.thenBy{it.cutLength})
    }
}
