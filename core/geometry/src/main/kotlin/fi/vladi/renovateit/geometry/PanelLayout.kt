package fi.vladi.renovateit.geometry

import org.locationtech.jts.geom.*
import org.locationtech.jts.operation.overlayng.OverlayNG
import org.locationtech.jts.operation.overlayng.OverlayNGRobust
import java.security.MessageDigest
import kotlin.math.*

enum class PanelDirection { VERTICAL, HORIZONTAL }
data class PanelSpec(val coverage:Long,val stockLength:Long,val direction:PanelDirection,val reservePercent:Int){
    init { require(coverage in 10000..1000000 && stockLength in 100000..20000000 && reservePercent in 0..100) }
}
/** Ceiling is -1; walls use their existing indices. */
data class PanelSaved(val hash:String,val spec:PanelSpec,val surfaces:List<Int>){
    init { require(hash.matches(Regex("[0-9a-f]{64}")) && surfaces.isNotEmpty() &&
        surfaces.size<=129 && surfaces.distinct().size==surfaces.size && surfaces.all{it in -1..127}) }
}
object PanelCodec {
    const val KIND="paneling"
    fun fingerprint(plan:RoomPlan)=MessageDigest.getInstance("SHA-256").digest(PlanCodec.encode(plan).toByteArray(Charsets.UTF_8))
        .joinToString(""){"%02x".format(java.util.Locale.ROOT,it.toInt() and 255)}
    fun encode(s:PanelSaved)=listOf("1",s.hash,s.spec.coverage,s.spec.stockLength,s.spec.direction.name,s.spec.reservePercent,s.surfaces.joinToString(",")).joinToString("|")
    fun decode(raw:String):PanelSaved{
        require(raw.length<=4096)
        val p=raw.split('|');require(p.size==7&&p[0]=="1")
        return PanelSaved(p[1],PanelSpec(p[2].toLong(),p[3].toLong(),PanelDirection.valueOf(p[4]),p[5].toInt()),p[6].split(',').map(String::toInt))
    }
}
data class PanelPiece(val rings:List<List<SymbolPoint>>,val cutLength:Double,val cutWidth:Double,val areaM2:Double)
data class PanelFace(val surface:Int,val pieces:List<PanelPiece>)
data class PanelResult(val faces:List<PanelFace>,val netAreaM2:Double,val cutMetres:Double,val stockBoards:Int,val purchaseBoards:Int)
object PanelEngine{
    private val f=GeometryFactory()
    private const val MAX_CELLS=20000
    private fun rect(x:Double,y:Double,w:Double,h:Double):Polygon=f.createPolygon(arrayOf(Coordinate(x,y),Coordinate(x+w,y),Coordinate(x+w,y+h),Coordinate(x,y+h),Coordinate(x,y)))
    private fun polygons(g:Geometry):List<Polygon> = when(g){
        is Polygon->if(g.isEmpty||g.area<=0)emptyList()else listOf(g)
        is GeometryCollection->(0 until g.numGeometries).flatMap{polygons(g.getGeometryN(it))}
        else->emptyList()
    }
    private fun surface(plan:RoomPlan,id:Int):Geometry{
        if(id==-1)return f.createPolygon((plan.vertices+plan.vertices.first()).map{Coordinate(it.x.toDouble(),it.y.toDouble())}.toTypedArray())
        var g:Geometry=rect(0.0,0.0,RoomGeometry.edgeLength(plan,id),plan.wallHeight.toDouble())
        for(o in plan.openings.filter{it.edge==id}){
            g=OverlayNGRobust.overlay(g,rect(o.offset.toDouble(),(plan.wallHeight-o.sill-o.height).toDouble(),o.width.toDouble(),o.height.toDouble()),OverlayNG.DIFFERENCE)
        }
        return g
    }
    fun layout(plan:RoomPlan,spec:PanelSpec,surfaces:List<Int>):PanelResult{
        RoomGeometry.metrics(plan)
        require(surfaces.isNotEmpty()&&surfaces.distinct().size==surfaces.size&&surfaces.all{it==-1||it in plan.vertices.indices})
        var cells=0L;var pieces=0;var area=0.0;var length=0.0
        val faces=surfaces.sorted().map{id->
            val g=surface(plan,id)
            val b=g.envelopeInternal
            val result=mutableListOf<PanelPiece>()
            if(!g.isEmpty){
                val vertical=spec.direction==PanelDirection.VERTICAL
                val dx=if(vertical)spec.coverage else spec.stockLength
                val dy=if(vertical)spec.stockLength else spec.coverage
                val nx=ceil(b.width/dx).toLong();val ny=ceil(b.height/dy).toLong()
                require(nx in 1..MAX_CELLS.toLong()&&ny in 1..MAX_CELLS.toLong())
                cells+=nx*ny;require(cells<=MAX_CELLS){"Panel layout exceeds safe complexity"}
                for(i in 0 until nx)for(j in 0 until ny){
                    if(Thread.currentThread().isInterrupted)throw InterruptedException()
                    val clip=rect(b.minX+i*dx,b.minY+j*dy,dx.toDouble(),dy.toDouble())
                    for(poly in polygons(OverlayNGRobust.overlay(g,clip,OverlayNG.INTERSECTION))){
                        require(++pieces<=MAX_CELLS)
                        val e=poly.envelopeInternal
                        val cut=if(vertical)e.height else e.width
                        val width=if(vertical)e.width else e.height
                        val rings=(listOf(poly.exteriorRing)+(0 until poly.numInteriorRing).map{poly.getInteriorRingN(it)})
                            .map{r->r.coordinates.dropLast(1).map{SymbolPoint(it.x,it.y)}}
                        val m2=poly.area/1e12
                        area+=m2;length+=cut/1e6
                        result.add(PanelPiece(rings,cut,width,m2))
                    }
                }
            }
            PanelFace(id,result)
        }
        // Conservative purchase: one stock board per clipped piece. No claim
        // of reusable offcuts or safe end joints without product-specific data.
        val purchase=ceil(pieces*(100+spec.reservePercent)/100.0).toInt()
        return PanelResult(faces,area,length,pieces,purchase)
    }
}
