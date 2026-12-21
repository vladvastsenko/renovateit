package fi.vladi.renovateit.tiles

import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.math.Procurement
import org.locationtech.jts.geom.*
import org.locationtech.jts.geom.util.AffineTransformation
import org.locationtech.jts.operation.overlayng.OverlayNG
import org.locationtech.jts.operation.overlayng.OverlayNGRobust
import java.math.BigDecimal
import kotlin.math.*

enum class TilePattern { STRAIGHT, HALF, THIRD, HERRINGBONE }
data class TileSpec(val width: Long, val height: Long, val joint: Long, val kerf: Long,
    val narrow: Long, val perPack: Int, val reserve: BigDecimal, val packPrice: BigDecimal) {
    init {
        require(width in 1..MAX_COORD && height in 1..MAX_COORD && joint in 0..min(width,height))
        require(kerf in 0..min(width,height) && narrow in 0..MAX_COORD)
        require(perPack>0 && reserve.signum()>=0 && reserve<=BigDecimal("1000") && packPrice.signum()>=0)
    }
}
data class Placement(val pattern: TilePattern=TilePattern.STRAIGHT, val angle: Double=0.0,
    val shiftX: Long=0, val shiftY: Long=0, val centered: Boolean=false, val floorAnchor: Long?=null, val fromLeft: Boolean=false, val fromRight: Boolean=false) {
    val fromWall: Boolean get() = fromLeft || fromRight
    init {
        require(angle.isFinite() && angle in -360.0..360.0 && shiftX in -MAX_COORD..MAX_COORD && shiftY in -MAX_COORD..MAX_COORD)
        // True floor datum in the top-left wall coordinate system, including openings.
        require(floorAnchor==null || (floorAnchor in 1..MAX_COORD && angle==0.0 && centered && shiftX==0L && shiftY==0L))
        require(!(fromLeft && fromRight))
        require(!fromWall || (pattern!=TilePattern.HERRINGBONE && angle==0.0 && centered && shiftX==0L && shiftY==0L))
    }
}
data class XY(val x: Double,val y: Double)
data class Ring(val points: List<XY>)
data class Shape(val shell: Ring,val holes: List<Ring>)
data class TilePiece(val id: Int,val shapes: List<Shape>,val width: Long,val height: Long,
    val full: Boolean,val reusableRectangle: Boolean,val narrow: Boolean,val areaM2: Double,val sideBelowHalf:Boolean=false)
data class CutAssignment(val pieceId: Int,val stockId: Int,val x: Long,val y: Long,val width: Long,val height: Long)
data class LayoutResult(val placement: Placement,val outline: List<Shape>,val pieces: List<TilePiece>,
    val cuts: List<CutAssignment>,val stock: Int,val packs: Long,val price: BigDecimal,val installedM2: Double,
    val purchasedTiles: Long,val reviewPieces: Int,val tileAreaM2: Double,val spec: TileSpec) {
    val full get()=pieces.count { it.full }
    val trimmed get()=pieces.size-full
    val narrow get()=pieces.count { it.narrow }
    val belowHalf get()=pieces.count { !it.full && (if(placement.floorAnchor!=null)it.sideBelowHalf else it.width*2<spec.width || it.height*2<spec.height) }
    val theoreticalMinimum get()=if(pieces.isEmpty()) 0 else ceil((installedM2 / tileAreaM2)-1e-9).toInt().coerceAtLeast(0)
}
object TileSurface {
    private val factory=GeometryFactory()
    fun rectangle(w: Double,h: Double): Geometry {
        require(w.isFinite() && h.isFinite() && w>0 && h>0 && w<=MAX_COORD*3.0 && h<=MAX_COORD*3.0)
        return factory.toGeometry(Envelope(0.0,w,0.0,h))
    }
    fun floor(plan: RoomPlan): Geometry { RoomGeometry.metrics(plan); return RoomGeometry.usableFloor(plan) }
    fun wall(plan: RoomPlan,edge: Int): Geometry {
        RoomGeometry.metrics(plan)
        var g=rectangle(RoomGeometry.edgeLength(plan,edge),plan.wallHeight.toDouble())
        for(o in plan.openings.filter { it.edge==edge }) {
            // Wall elevation has a top-left origin for consistent drawing/export.
            val p=factory.toGeometry(Envelope(o.offset.toDouble(),(o.offset+o.width).toDouble(),(plan.wallHeight-o.sill-o.height).toDouble(),(plan.wallHeight-o.sill).toDouble()))
            g=OverlayNGRobust.overlay(g,p,OverlayNG.DIFFERENCE)
        }
        return g
    }
}
object TileEngine {
    private val factory=GeometryFactory()
    private const val EPS=0.00001
    private fun polygons(g: Geometry): List<Polygon> = when(g) {
        is Polygon -> if(g.isEmpty || g.area<=0) emptyList() else listOf(g)
        is GeometryCollection -> (0 until g.numGeometries).flatMap { polygons(g.getGeometryN(it)) }
        else -> emptyList()
    }
    private fun shape(p: Polygon): Shape {
        fun ring(l: LineString)=Ring(l.coordinates.dropLast(1).map { XY(it.x,it.y) })
        return Shape(ring(p.exteriorRing),(0 until p.numInteriorRing).map { ring(p.getInteriorRingN(it)) })
    }
    private fun roundedUp(value: Double, maximum: Long): Long {
        require(value.isFinite() && value>0 && value<=maximum+EPS)
        // Snap only numerical noise below 0.00001 micrometres, never whole millimetres.
        val near=round(value)
        return (if(abs(value-near)<EPS) near else ceil(value)).toLong().coerceIn(1,maximum)
    }
    /** Pick between a tile and a joint on the symmetry axis. Compare actual edge
     * pieces (not merely the remainder of span / tile size), including grout joints. */
    internal fun balancedPhase(span:Double,dimension:Long,joint:Long):Double {
        val pitch=(dimension+joint).toDouble()
        val d=dimension.toDouble()
        val center=(span-d)/2
        if(span<=d) return center
        fun score(phase:Double):Pair<Double,Double>{
            // first/last cells having a positive intersection with the span
            val first=floor((-phase-d)/pitch).toLong()+1
            val last=ceil((span-phase)/pitch).toLong()-1
            if(last<first)return 0.0 to span
            val left=phase+first*pitch;val right=phase+last*pitch
            fun cut(x:Double)=(min(span,x+d)-max(0.0,x)).coerceAtLeast(0.0)
            val gap=max(0.0,left)+max(0.0,span-right-d)
            return min(cut(left),cut(right)) to gap
        }
        val candidates=listOf(center,center+pitch/2)
        return candidates.maxWithOrNull(compareBy<Double>{if(score(it).second<=EPS)1 else 0}
            .thenBy{score(it).first}.thenBy{-score(it).second})!!
    }
    private fun phase(span:Double,dimension:Long,joint:Long,pattern:TilePattern):Double =
        if(pattern==TilePattern.STRAIGHT)balancedPhase(span,dimension,joint)else (span-dimension)/2
    fun layout(surface: Geometry,spec: TileSpec,placement: Placement): LayoutResult {
        require(surface.isValid && surface.area>0 && surface.dimension==2)
        val a=placement.angle*PI/180
        val toGrid=AffineTransformation.rotationInstance(-a)
        val toWorld=AffineTransformation.rotationInstance(a)
        val local=toGrid.transform(factory.createGeometry(surface))
        val bounds=local.envelopeInternal
        val px=spec.width+spec.joint; val py=spec.height+spec.joint
        val sx=if(placement.fromRight) bounds.maxX-spec.width else if(placement.fromLeft) 0.0 else bounds.minX+(if(placement.centered) phase(bounds.width,spec.width,spec.joint,placement.pattern) else 0.0)+Math.floorMod(placement.shiftX,px)
        val rowPeriod=when(placement.pattern){TilePattern.HALF->2L;TilePattern.THIRD->3L;else->1L}
        val sy=placement.floorAnchor?.let{floor->
            require(bounds.minY>=-EPS && bounds.maxY<=floor+EPS)
            floor.toDouble()-spec.height
        } ?: (bounds.minY+(when {
            placement.fromWall -> balancedPhase(bounds.height,spec.height,spec.joint)
            placement.centered -> phase(bounds.height,spec.height,spec.joint,placement.pattern)
            else -> 0.0
        })+Math.floorMod(placement.shiftY,py*rowPeriod))
        val pieces=ArrayList<TilePiece>()
        fun addCell(x:Double,y:Double,vertical:Boolean=false) {
            val width=if(vertical) spec.height else spec.width
            val height=if(vertical) spec.width else spec.height
            val cell=factory.toGeometry(Envelope(x,x+width,y,y+height))
            if(!local.envelopeInternal.intersects(cell.envelopeInternal)) return
            val clipped=OverlayNGRobust.overlay(local,cell,OverlayNG.INTERSECTION)
            for(p in polygons(clipped)) {
                val e=p.envelopeInternal
                val w=roundedUp(if(vertical) e.height else e.width,spec.width)
                val h=roundedUp(if(vertical) e.width else e.height,spec.height)
                val rect=p.isRectangle
                val full=rect && abs(e.width-width)<EPS && abs(e.height-height)<EPS
                val sideWidth=if(vertical)h else w
                val sideBelow=placement.floorAnchor!=null&&sideWidth*2<width
                pieces.add(TilePiece(pieces.size+1,polygons(toWorld.transform(p)).map(::shape),w,h,full,rect,
                    !full && min(e.width,e.height)+EPS<spec.narrow,p.area/1e12,sideBelow))
            }
        }
        if(placement.pattern==TilePattern.HERRINGBONE) {
            val longPitch=max(px,py);val shortPitch=min(px,py)
            require(longPitch>shortPitch){"Herringbone requires unequal rectangular sides"}
            val period=2*longPitch
            val ox=bounds.minX+(if(placement.centered) (bounds.width-spec.width)/2 else 0.0)+Math.floorMod(placement.shiftX,period)
            val oy=placement.floorAnchor?.let{it.toDouble()-spec.height}?: (bounds.minY+(if(placement.centered) (bounds.height-spec.height)/2 else 0.0)+Math.floorMod(placement.shiftY,period))
            HerringboneGrid.visit(bounds.minX,bounds.minY,bounds.maxX,bounds.maxY,ox,oy,longPitch,shortPitch){x,y,vertical,_->
                addCell(x,y,vertical xor (spec.width<spec.height))
            }
        } else {
            val firstY=floor((bounds.minY-sy-spec.height)/py).toLong()
            val lastY=ceil((bounds.maxY-sy)/py).toLong()
            val cols=ceil(bounds.width/px).toLong()+5
            require(lastY>=firstY && lastY-firstY+1<=20000 && cols<=20000 && (lastY-firstY+1)*cols<=20000) { "Layout exceeds cell limit" }
            // The first wall row is the lowest one; a door must not shift the pattern
            // when the floor datum was explicitly chosen.
            val startRow=if(placement.floorAnchor!=null) 0L else ceil((bounds.maxY-sy-EPS)/py).toLong()-1
            for(row in firstY..lastY) {
                if(Thread.currentThread().isInterrupted) throw InterruptedException()
                val patternRow=if(placement.fromWall) startRow-row else row
                val shift=when(placement.pattern) { TilePattern.STRAIGHT->0.0;TilePattern.HALF->Math.floorMod(patternRow,2L)*px/2.0;TilePattern.THIRD->Math.floorMod(patternRow,3L)*px/3.0;TilePattern.HERRINGBONE->error("unreachable") }
                val x0=if(placement.fromRight) sx-shift else sx+shift;val y=sy+row*py
                val start=floor((bounds.minX-x0-spec.width)/px).toLong()
                val end=ceil((bounds.maxX-x0)/px).toLong()
                for(col in start..end) addCell(x0+col*px,y)
            }
        }
        val cuts=CutPlanner.plan(pieces,spec)
        val stock=cuts.maxOfOrNull { it.stockId }?:0
        val packs=Procurement.packs(BigDecimal.valueOf(stock.toLong()),BigDecimal.valueOf(spec.perPack.toLong()),spec.reserve)
        return LayoutResult(placement,polygons(surface).map(::shape),pieces,cuts,stock,packs,Procurement.cost(packs,spec.packPrice),
            pieces.sumOf { it.areaM2 },Math.multiplyExact(packs,spec.perPack.toLong()),pieces.count { !it.reusableRectangle },spec.width.toDouble()*spec.height/1e12,spec)
    }
    // Finite candidate search, not proof of optimality.
    fun compare(surface: Geometry,spec: TileSpec,base: Placement,wall: Boolean=false): List<LayoutResult> {
        val centered=base.copy(centered=true,shiftX=0,shiftY=0,fromLeft=false,fromRight=false)
        val wallEdge=if(wall && base.pattern!=TilePattern.HERRINGBONE)
            listOf(centered.copy(angle=0.0,fromLeft=true),centered.copy(angle=0.0,fromRight=true),centered.copy(angle=0.0)) else emptyList()
        val candidates=if(base.floorAnchor!=null) listOf(base)+wallEdge else listOf(base,centered,
            centered.copy(shiftX=(spec.width+spec.joint)/2),
            centered.copy(shiftY=(spec.height+spec.joint)/2),
            centered.copy(shiftX=(spec.width+spec.joint)/2,shiftY=(spec.height+spec.joint)/2),
            centered.copy(angle=(base.angle+90)%360))+wallEdge
        val valid=candidates.distinct().mapNotNull { try{layout(surface,spec,it)}catch(_:IllegalArgumentException){null} }
        require(valid.isNotEmpty()) { "No feasible tile layout" }
        return valid.sortedWith(compareBy<LayoutResult>{it.narrow}.thenBy{it.belowHalf}
            .thenBy{it.packs}.thenBy{it.stock}.thenBy{it.trimmed}
            .thenBy{if(it.placement.centered&&!it.placement.fromWall&&it.placement.shiftX==0L&&it.placement.shiftY==0L)0 else 1})
    }
}
object CutPlanner {
    private data class Free(val stock:Int,val x:Long,val y:Long,val w:Long,val h:Long)
    // Guillotine cuts only, no rotation (directional patterns). Complex shapes get their own
    // stock blank; their physical cutting feasibility is explicitly left for review.
    fun plan(pieces: List<TilePiece>,spec: TileSpec): List<CutAssignment> {
        val free=mutableListOf<Free>();val out=mutableListOf<CutAssignment>();var count=0
        for(p in pieces.sortedWith(compareByDescending<TilePiece>{it.full}.thenByDescending{it.width.toDouble()*it.height}.thenBy{it.id})) {
            if(Thread.currentThread().isInterrupted)throw InterruptedException()
            require(p.width in 1..spec.width && p.height in 1..spec.height)
            if(p.full || !p.reusableRectangle) {
                out.add(CutAssignment(p.id,++count,0,0,p.width,p.height));continue
            }
            val index=free.indices.asSequence().filter { free[it].w>=p.width && free[it].h>=p.height &&
                (free[it].w==p.width || free[it].w-p.width>=spec.kerf) &&
                (free[it].h==p.height || free[it].h-p.height>=spec.kerf) }
                .minByOrNull { free[it].w.toDouble()*free[it].h }
            val f=if(index!=null) free.removeAt(index) else Free(++count,0,0,spec.width,spec.height)
            // Cutting close to a factory edge can consume the whole scrap. Never offer negative leftovers.
            out.add(CutAssignment(p.id,f.stock,f.x,f.y,p.width,p.height))
            val right=f.w-p.width-spec.kerf
            val bottom=f.h-p.height-spec.kerf
            if(right>0) free.add(Free(f.stock,f.x+p.width+spec.kerf,f.y,right,f.h))
            if(bottom>0) free.add(Free(f.stock,f.x,f.y+p.height+spec.kerf,p.width,bottom))
        }
        return out.sortedBy { it.pieceId }
    }
}
