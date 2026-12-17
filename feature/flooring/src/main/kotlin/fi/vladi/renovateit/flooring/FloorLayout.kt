package fi.vladi.renovateit.flooring

import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.math.Procurement
import org.locationtech.jts.geom.*
import org.locationtech.jts.geom.util.AffineTransformation
import org.locationtech.jts.operation.buffer.BufferOp
import org.locationtech.jts.operation.buffer.BufferParameters
import org.locationtech.jts.operation.overlayng.OverlayNG
import org.locationtech.jts.operation.overlayng.OverlayNGRobust
import java.math.BigDecimal
import kotlin.math.*

enum class FloorMaterial { PARQUET, LAMINATE, VINYL }
enum class Connection { CLICK, GLUE }
enum class FloorPattern { ROWS, HERRINGBONE }
data class FloorSpec(val length:Long,val width:Long,val gap:Long,val kerf:Long,val minEnd:Long,
    val minWidth:Long,val minStagger:Long,val stagger:Long,val perPack:Int?,val reserve:BigDecimal,
    val packPrice:BigDecimal,val material:FloorMaterial=FloorMaterial.LAMINATE,
    val connection:Connection=Connection.CLICK,val pattern:FloorPattern=FloorPattern.ROWS,
    val angle:Double=0.0,val phase:Long=0,val crossPhase:Long=0,
    val underlayPackM2:BigDecimal=BigDecimal.ZERO,val underlayPrice:BigDecimal=BigDecimal.ZERO,
    val skirtingLength:Long=0,val skirtingPrice:BigDecimal=BigDecimal.ZERO,val packAreaM2:BigDecimal?=null) {
    init {
        require(length in 1..MAX_COORD && width in 1..length && gap in 0..MAX_COORD && kerf in 0..length)
        require(minEnd in 0..(if(pattern==FloorPattern.HERRINGBONE)MAX_COORD else length) && minWidth in 0..(if(pattern==FloorPattern.HERRINGBONE)MAX_COORD else width) && minStagger in 0..length && stagger in 0 until length)
        require(perPack == null || perPack > 0)
        require(packAreaM2 == null || packAreaM2.signum() > 0)
        require(perPack != null || packAreaM2 != null)
        require(reserve.signum()>=0 && reserve<=BigDecimal("1000") && packPrice.signum()>=0)
        require(angle.isFinite() && angle in -360.0..360.0 && phase in -MAX_COORD..MAX_COORD && crossPhase in -MAX_COORD..MAX_COORD)
        require(underlayPackM2.signum()>=0 && underlayPrice.signum()>=0 && skirtingLength in 0..MAX_COORD && skirtingPrice.signum()>=0)
        // Generic click profiles cannot be assumed compatible with alternating A/B boards.
        require(pattern!=FloorPattern.HERRINGBONE || (connection==Connection.GLUE && length>width))
    }
    /** Rotate the board direction, not the room or product dimensions. */
    fun quarterTurn():FloorSpec=copy(angle=((angle+90.0)%360.0+360.0)%360.0)
    val boardAreaM2 get()=BigDecimal.valueOf(length,6)*BigDecimal.valueOf(width,6)
    val packageSize get()=perPack?.let { BigDecimal.valueOf(it.toLong()) } ?: requireNotNull(packAreaM2)
    fun requiredQuantity(stock:Int):BigDecimal {
        val boards=BigDecimal.valueOf(stock.toLong())
        return if(perPack==null) boards*boardAreaM2 else boards
    }
}
data class FloorPoint(val x:Double,val y:Double)
data class FloorShape(val shell:List<FloorPoint>,val holes:List<List<FloorPoint>>)
data class BoardPiece(val id:Int,val row:Int,val shape:FloorShape,val length:Long,val width:Long,
    val startLock:Boolean,val endLock:Boolean,val fullWidth:Boolean,val rectangular:Boolean,
    val vertical:Boolean,val short:Boolean,val narrow:Boolean,val areaM2:Double,
    val originalFrom:Long=0,val originalAcross:Long=0)
data class BoardCut(val pieceId:Int,val stock:Int,val from:Long,val length:Long,val reused:Boolean,
    val startLock:Boolean,val endLock:Boolean,val across:Long=0,val sideStartLock:Boolean=true,val sideEndLock:Boolean=true)
data class FloorResult(val spec:FloorSpec,val outline:List<FloorShape>,val pieces:List<BoardPiece>,val cuts:List<BoardCut>,
    val staggerViolations:Int,val netM2:Double,val underlayM2:Double,val skirtingM:Double,
    val packs:Long,val purchasedBoards:Long?,val underlayPacks:Long,val skirtingPieces:Long,val total:BigDecimal,
    val skirtingCuts:List<SkirtingCut>) {
    val stock get()=cuts.maxOfOrNull{it.stock}?:0
    val reused get()=cuts.count{it.reused}
    val short get()=pieces.count{it.short}
    val narrow get()=pieces.count{it.narrow}
    val review get()=pieces.count{!it.rectangular}
    val valid get()=short==0 && narrow==0 && staggerViolations==0
}
object BoardCutPlanner {
    private data class Free(val stock:Int,val start:Long,val end:Long)
    // A free interval carries the actual original ends, not imaginary new locks.
    // Only full-width rectangular pieces share stock; cut long edges or irregular shapes
    // are allocated their original cell orientation on a dedicated board.
    fun plan(pieces:List<BoardPiece>,spec:FloorSpec):List<BoardCut> {
        var stock=0
        val available=mutableListOf<Free>()
        val used=mutableListOf<BoardCut>()
        for(p in pieces.sortedWith(compareByDescending<BoardPiece>{it.startLock&&it.endLock}.thenByDescending{it.length}.thenBy{it.id})) {
            if(Thread.currentThread().isInterrupted)throw InterruptedException()
            require(p.length in 1..spec.length && p.width in 1..spec.width)
            if(!p.rectangular || !p.fullWidth || spec.pattern==FloorPattern.HERRINGBONE) {
                val x=if(p.startLock)0L else if(p.endLock)spec.length-p.length else p.originalFrom.coerceIn(0,spec.length-p.length)
                val y=p.originalAcross.coerceIn(0,spec.width-p.width)
                used.add(BoardCut(p.id,++stock,x,p.length,false,x==0L,x+p.length==spec.length,y,y==0L,y+p.width==spec.width));continue
            }
            fun position(f:Free):Long? {
                val left=spec.connection==Connection.CLICK && p.startLock
                val right=spec.connection==Connection.CLICK && p.endLock
                val x=if(right) spec.length-p.length else f.start
                if(left && x!=0L || right && x+p.length!=spec.length) return null
                if(x<f.start || x+p.length>f.end) return null
                if(x>f.start && x-f.start<spec.kerf || x+p.length<f.end && f.end-x-p.length<spec.kerf) return null
                return x
            }
            val i=available.indices.asSequence().filter{position(available[it])!=null}.minByOrNull{available[it].end-available[it].start}
            val f=if(i!=null) available.removeAt(i) else Free(++stock,0,spec.length)
            // A fresh blank can sacrifice edge waste shorter than kerf; no reusable interval is produced there.
            val x=position(f) ?: if(spec.connection==Connection.CLICK && p.endLock) spec.length-p.length else 0L
            check(x>=f.start && x+p.length<=f.end)
            used.add(BoardCut(p.id,f.stock,x,p.length,i!=null,x==0L,x+p.length==spec.length))
            if(x-spec.kerf>f.start) available.add(Free(f.stock,f.start,x-spec.kerf))
            if(x+p.length+spec.kerf<f.end) available.add(Free(f.stock,x+p.length+spec.kerf,f.end))
        }
        return used.sortedBy{it.pieceId}
    }
}
object FloorEngine {
    private val factory=GeometryFactory()
    private const val EPS=0.001
    private fun polys(g:Geometry):List<Polygon> = when(g) {
        is Polygon -> if(g.area>0) listOf(g) else emptyList()
        is GeometryCollection -> (0 until g.numGeometries).flatMap{polys(g.getGeometryN(it))}
        else -> emptyList()
    }
    private fun shape(p:Polygon):FloorShape {
        fun ring(l:LineString)=l.coordinates.dropLast(1).map{FloorPoint(it.x,it.y)}
        return FloorShape(ring(p.exteriorRing),(0 until p.numInteriorRing).map{ring(p.getInteriorRingN(it))})
    }
    private fun up(d:Double,max:Long):Long {
        require(d.isFinite() && d>0 && d<=max+EPS)
        return ceil(d-EPS).toLong().coerceIn(1,max)
    }
    private fun rect(w:Long,h:Long):Geometry=factory.toGeometry(Envelope(0.0,w.toDouble(),0.0,h.toDouble()))
    fun quick(w:Long,h:Long,spec:FloorSpec):FloorResult {
        require(w in 1..MAX_COORD && h in 1..MAX_COORD)
        return layout(RoomPlan.rectangle(w,h,2_500_000),spec)
    }
    fun layout(plan:RoomPlan,spec:FloorSpec):FloorResult {
        RoomGeometry.metrics(plan)
        val raw=RoomGeometry.usableFloor(plan)
        val buffered=if(spec.gap==0L) raw else BufferOp.bufferOp(raw,-spec.gap.toDouble(),BufferParameters(8,BufferParameters.CAP_FLAT,BufferParameters.JOIN_MITRE,5.0))
        require(!buffered.isEmpty && buffered.area>0) { "Expansion gap consumes surface" }
        val a=spec.angle*PI/180
        val toGrid=AffineTransformation.rotationInstance(-a)
        val toWorld=AffineTransformation.rotationInstance(a)
        // The room geometry factory has a fixed 1 micrometre precision model.
        // Copy to a floating factory before rotation so diagonal coordinates are not snapped twice.
        val local=toGrid.transform(factory.createGeometry(buffered));val b=local.envelopeInternal
        val pieces=mutableListOf<BoardPiece>()
        val seams=sortedMapOf<Long,MutableList<Double>>()
        fun add(x:Double,y:Double,row:Long,vertical:Boolean=false) {
            val w=if(vertical) spec.width else spec.length
            val h=if(vertical) spec.length else spec.width
            val cell=factory.toGeometry(Envelope(x,x+w,y,y+h))
            if(!b.intersects(cell.envelopeInternal)) return
            val clipped=OverlayNGRobust.overlay(local,cell,OverlayNG.INTERSECTION)
            for(p in polys(clipped)) {
                val e=p.envelopeInternal
                val l=up(if(vertical)e.height else e.width,spec.length)
                val d=up(if(vertical)e.width else e.height,spec.width)
                val start=if(vertical) abs(e.minY-y)<EPS else abs(e.minX-x)<EPS
                val end=if(vertical) abs(e.maxY-y-h)<EPS else abs(e.maxX-x-w)<EPS
                val fullWidth=d==spec.width && abs(if(vertical)e.width-spec.width else e.height-spec.width)<EPS
                // An interior seam must have material on both sides. Check a narrow line through
                // the row interior, not an outer boundary ending exactly on the grid.
                if(!vertical && spec.pattern==FloorPattern.ROWS && end) {
                    val seam=x+w
                    val mid=(e.minY+e.maxY)/2
                    if(local.covers(factory.createPoint(Coordinate(seam+1.0,mid))) &&
                       local.covers(factory.createPoint(Coordinate(seam-1.0,mid)))) seams.getOrPut(row){mutableListOf()}.add(seam)
                }
                val world=toWorld.transform(p) as Polygon
                pieces.add(BoardPiece(pieces.size+1,row.toInt(),shape(world),l,d,start,end,fullWidth,p.isRectangle,vertical,
                    l<spec.minEnd,d<spec.minWidth,p.area/1e12,
                    floor((if(vertical)e.minY-y else e.minX-x)+EPS).toLong().coerceIn(0,spec.length-l),
                    floor((if(vertical)e.minX-x else e.minY-y)+EPS).toLong().coerceIn(0,spec.width-d)))
            }
        }
        if(spec.pattern==FloorPattern.ROWS) {
            val sy=b.minY+Math.floorMod(spec.crossPhase,spec.width)
            val r0=floor((b.minY-sy)/spec.width).toLong()
            val r1=ceil((b.maxY-sy)/spec.width).toLong()
            val cols=ceil(b.width/spec.length).toLong()+4
            require(r1-r0+1 in 1..20000 && cols in 1..20000 && (r1-r0+1)*cols<=20000)
            for(row in r0..r1) {
                if(Thread.currentThread().isInterrupted) throw InterruptedException()
                val offset=Math.floorMod(Math.floorMod(row,spec.length)*spec.stagger+Math.floorMod(spec.phase,spec.length),spec.length)
                val sx=b.minX+offset
                val c0=floor((b.minX-sx)/spec.length).toLong()
                val c1=ceil((b.maxX-sx)/spec.length).toLong()
                for(col in c0..c1) add(sx+col*spec.length,sy+row*spec.width,row)
            }
        } else {
            val period=2*spec.length
            val ox=b.minX+Math.floorMod(spec.phase,period)
            val oy=b.minY+Math.floorMod(spec.crossPhase,period)
            HerringboneGrid.visit(b.minX,b.minY,b.maxX,b.maxY,ox,oy,spec.length,spec.width){x,y,vertical,row->
                add(x,y,row,vertical)
            }
        }
        require(pieces.isNotEmpty())
        // Area check protects against accidentally missing cells or duplicating a complete board.
        require(abs(pieces.sumOf{it.areaM2}-buffered.area/1e12)<=maxOf(0.000001,buffered.area/1e12*1e-8)) { "Layout area mismatch" }
        val minRow=pieces.minOf{it.row}
        val numbered=pieces.map{it.copy(row=it.row-minRow+1)}
        var violations=0
        if(spec.pattern==FloorPattern.ROWS && spec.minStagger>0) for((row,positions) in seams) {
            if(Thread.currentThread().isInterrupted)throw InterruptedException()
            val next=seams[row+1]?.sorted()?:continue
            for(x in positions.distinct()) {
                // Nearest sorted seam suffices; avoid a quadratic adjacent-row scan.
                val found=next.binarySearch(x)
                val pos=if(found>=0)found else -found-1
                if((pos<next.size && abs(next[pos]-x)+EPS<spec.minStagger) ||
                    (pos>0 && abs(next[pos-1]-x)+EPS<spec.minStagger))violations++
            }
        }
        val cuts=BoardCutPlanner.plan(numbered,spec);val stock=cuts.maxOf{it.stock}
        val packs=Procurement.packs(spec.requiredQuantity(stock),spec.packageSize,spec.reserve)
        // Underlay covers the raw usable floor, before the board expansion gap.
        val underlay=raw.area/1e12
        val trim=SkirtingEngine.calculate(plan,spec.skirtingLength,spec.kerf)
        val skirting=trim.lengthM
        val upacks=if(spec.underlayPackM2.signum()>0) Procurement.packs(BigDecimal.valueOf(underlay),spec.underlayPackM2,spec.reserve) else 0L
        val strips=Procurement.packs(BigDecimal.valueOf(trim.stock.toLong()),BigDecimal.ONE,spec.reserve)
        val total=Procurement.cost(packs,spec.packPrice)+Procurement.cost(upacks,spec.underlayPrice)+Procurement.cost(strips,spec.skirtingPrice)
        return FloorResult(spec,polys(buffered).map(::shape),numbered,cuts,violations,buffered.area/1e12,underlay,skirting,
            packs,spec.perPack?.let { Math.multiplyExact(packs,it.toLong()) },upacks,strips,total,trim.cuts)
    }
    fun compare(plan:RoomPlan,spec:FloorSpec):List<FloorResult> {
        val candidates=listOf(spec,spec.copy(phase=spec.length/4),spec.copy(phase=spec.length/2),
            spec.copy(crossPhase=spec.width/2),spec.copy(phase=spec.length/2,crossPhase=spec.width/2),
            spec.copy(angle=(spec.angle+90)%360)).distinct()
        fun evaluate(options:List<FloorSpec>)=options.mapNotNull{try{layout(plan,it)}catch(_:IllegalArgumentException){null}}
        val results=evaluate(candidates).toMutableList()
        if(spec.pattern==FloorPattern.ROWS && spec.minStagger>0 && results.none{it.valid}) {
            // Periodic rows have two neighbouring seam distances: step and board length - step.
            val low=spec.minStagger
            val high=spec.length-low
            if(low<=high) {
                val steps=listOf(spec.stagger.coerceIn(low,high),spec.length/2).distinct()
                val alternate=steps.flatMap{step->candidates.map{it.copy(stagger=step)}}
                    .distinct().filterNot{it in candidates}
                results.addAll(evaluate(alternate))
            }
        }
        require(results.isNotEmpty()) { "No feasible floor layout" }
        return results.sortedWith(compareBy<FloorResult>{it.short+it.narrow+it.staggerViolations}.thenBy{it.total}.thenBy{it.stock})
    }
}
