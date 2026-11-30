package fi.vladi.renovateit.painting

import fi.vladi.renovateit.geometry.*
import org.locationtech.jts.geom.*
import org.locationtech.jts.operation.overlayng.OverlayNG
import org.locationtech.jts.operation.overlayng.OverlayNGRobust
import java.math.BigDecimal
import java.math.RoundingMode

enum class ProductKind { PAINT, PRIMER }
enum class RateUnit { M2_PER_L, L_PER_M2 }
enum class Goal { COST, REMAINDER }
data class Can(val ml:Long,val price:BigDecimal) {
    init { require(ml in 1..100_000 && price.signum()>=0 && price<=BigDecimal("1000000") && price.scale() in -6..6) }
}
data class Coating(val name:String,val rgb:Int,val kind:ProductKind,val surfaces:List<Int>,val coats:Int,
    val rate:BigDecimal,val unit:RateUnit,val reserve:BigDecimal,val cans:List<Can>,val goal:Goal) {
    init {
        require(name.isNotBlank() && name.length<=80 && rgb in 0..0xffffff)
        require(surfaces.isNotEmpty() && surfaces.distinct().size==surfaces.size && surfaces.all{it in -1..127})
        require(coats in 1..20 && rate.signum()>0 && rate<=BigDecimal("10000") && rate.scale() in -6..6)
        require(reserve.signum()>=0 && reserve<=BigDecimal("1000") && reserve.scale() in -6..6)
        require(cans.size in 1..12 && cans.map{it.ml}.distinct().size==cans.size)
    }
}
data class CanCount(val can:Can,val count:Long)
data class Purchase(val requiredL:BigDecimal,val purchasedMl:Long,val cost:BigDecimal,val counts:List<CanCount>) {
    val purchasedL get()=BigDecimal.valueOf(purchasedMl,3)
    val leftoverL get()=purchasedL.subtract(requiredL)
}
object CanOptimizer {
    private fun gcd(a:Long,b:Long):Long=if(b==0L)a else gcd(b,a%b)
    // Exact unbounded integer optimization over reachable volumes on the gcd lattice.
    // A solution beyond target+largest can can always remove one can and remain feasible.
    // Tie breakers: the other objective, then fewer cans. Reject oversized state spaces.
    fun optimize(requiredL:BigDecimal,cans:List<Can>,goal:Goal):Purchase {
        require(requiredL.signum()>=0 && cans.size in 1..12 && cans.map{it.ml}.distinct().size==cans.size)
        if(requiredL.signum()==0)return Purchase(requiredL,0,BigDecimal.ZERO,emptyList())
        val step=cans.map{it.ml}.reduce(::gcd)
        val target=requiredL.movePointRight(3).divide(BigDecimal.valueOf(step),0,RoundingMode.CEILING).longValueExact()
        val sizes=cans.map{(it.ml/step).toInt()}
        require(target in 1..200000 && target+sizes.max()<=200001){"Package optimization limit exceeded"}
        val limit=(target+sizes.max()-1).toInt()
        val cost=arrayOfNulls<BigDecimal>(limit+1)
        val count=IntArray(limit+1){Int.MAX_VALUE}
        val previous=IntArray(limit+1){-1}
        cost[0]=BigDecimal.ZERO;count[0]=0
        for(v in 1..limit) {
            if(v%1024==0 && Thread.currentThread().isInterrupted)throw InterruptedException()
            for(i in cans.indices){
                val p=v-sizes[i];if(p<0)continue
                val old=cost[p]?:continue
                val c=old+cans[i].price;val n=count[p]+1
                val current=cost[v]
                if(current==null || c<current || (c.compareTo(current)==0 && n<count[v])){
                    cost[v]=c;count[v]=n;previous[v]=i
                }
            }
        }
        var best=-1
        for(v in target.toInt()..limit){
            val c=cost[v]?:continue
            if(best<0 || (goal==Goal.COST && (c<cost[best]!! || (c.compareTo(cost[best]!!)==0 && v<best))) ||
                (goal==Goal.REMAINDER && v<best))best=v
        }
        check(best>=0)
        val counts=LongArray(cans.size);var v=best
        while(v>0){val i=previous[v];check(i>=0);counts[i]++;v-=sizes[i]}
        return Purchase(requiredL,best*step,cost[best]!!,cans.indices.filter{counts[it]>0}.map{CanCount(cans[it],counts[it])})
    }
}
data class PaintPoint(val x:Double,val y:Double)
data class PaintShape(val shell:List<PaintPoint>,val holes:List<List<PaintPoint>>)
data class Surface(val id:Int,val areaM2:BigDecimal,val shapes:List<PaintShape>)
data class MaterialNeed(val coating:Coating,val areaM2:BigDecimal,val baseL:BigDecimal,val requiredL:BigDecimal,val purchase:Purchase)
data class PaintResult(val surfaces:List<Surface>,val materials:List<MaterialNeed>) {
    val total get()=materials.fold(BigDecimal.ZERO){a,b->a+b.purchase.cost}
}
object PaintEngine {
    private val f=GeometryFactory()
    private fun polys(g:Geometry):List<Polygon> = when(g){
        is Polygon -> if(g.area>0)listOf(g)else emptyList()
        is GeometryCollection -> (0 until g.numGeometries).flatMap{polys(g.getGeometryN(it))}
        else -> emptyList()
    }
    private fun shape(p:Polygon):PaintShape{
        fun ring(l:LineString)=l.coordinates.dropLast(1).map{PaintPoint(it.x,it.y)}
        return PaintShape(ring(p.exteriorRing),(0 until p.numInteriorRing).map{ring(p.getInteriorRingN(it))})
    }
    fun surfaces(plan:RoomPlan,excludeCeilingObstacles:Boolean=false):List<Surface>{
        val metrics=RoomGeometry.metrics(plan)
        val result=plan.vertices.indices.map{edge->
            val w=RoomGeometry.edgeLength(plan,edge);val h=plan.wallHeight
            var g=f.toGeometry(Envelope(0.0,w,0.0,h.toDouble()))
            for(o in plan.openings.filter{it.edge==edge}){
                val opening=f.toGeometry(Envelope(o.offset.toDouble(),(o.offset+o.width).toDouble(),(h-o.sill-o.height).toDouble(),(h-o.sill).toDouble()))
                g=OverlayNGRobust.overlay(g,opening,OverlayNG.DIFFERENCE)
            }
            Surface(edge,BigDecimal.valueOf(g.area).movePointLeft(12),polys(g).map(::shape))
        }
        val ceiling=if(excludeCeilingObstacles)RoomGeometry.usableFloor(plan)else f.createPolygon(
            (plan.vertices+plan.vertices.first()).map{Coordinate(it.x.toDouble(),it.y.toDouble())}.toTypedArray())
        val area=if(excludeCeilingObstacles)BigDecimal.valueOf(ceiling.area).movePointLeft(12)else metrics.grossFloorM2
        return result+Surface(-1,area,polys(ceiling).map(::shape))
    }
    fun calculate(plan:RoomPlan,coatings:List<Coating>,excludeCeilingObstacles:Boolean=false):PaintResult{
        require(coatings.size in 1..32)
        val surfaces=surfaces(plan,excludeCeilingObstacles)
        val map=surfaces.associateBy{it.id}
        // One finish and one primer per surface. Distinct products/colours never share cans.
        for(kind in ProductKind.entries){
            val ids=coatings.filter{it.kind==kind}.flatMap{it.surfaces}
            require(ids.distinct().size==ids.size){"Surface assigned twice for the same product kind"}
        }
        val needs=coatings.map{c->
            val area=c.surfaces.fold(BigDecimal.ZERO){a,id->a+requireNotNull(map[id]).areaM2}
            val multilayer=area.multiply(BigDecimal.valueOf(c.coats.toLong()))
            val base=if(c.unit==RateUnit.M2_PER_L)multilayer.divide(c.rate,12,RoundingMode.CEILING)else multilayer*c.rate
            val required=base.multiply(BigDecimal.ONE+c.reserve.movePointLeft(2)).setScale(6,RoundingMode.CEILING)
            MaterialNeed(c,area,base.setScale(6,RoundingMode.CEILING),required,CanOptimizer.optimize(required,c.cans,c.goal))
        }
        return PaintResult(surfaces,needs)
    }
}
