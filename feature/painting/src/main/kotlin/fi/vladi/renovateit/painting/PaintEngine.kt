package fi.vladi.renovateit.painting

import fi.vladi.renovateit.geometry.*
import org.locationtech.jts.geom.*
import org.locationtech.jts.operation.overlayng.OverlayNG
import org.locationtech.jts.operation.overlayng.OverlayNGRobust
import java.math.BigDecimal
import fi.vladi.renovateit.math.CatalogIdentity
import java.math.RoundingMode

enum class ProductKind { PAINT, PRIMER }
enum class RateUnit { M2_PER_L, L_PER_M2 }
enum class Goal { COST, REMAINDER }
data class Can(val ml:Long,val price:BigDecimal) {
    init { require(ml in 1..100_000 && price.signum()>=0 && price<=BigDecimal("1000000") && price.scale() in -6..6) }
}
data class Coating(val name:String,val rgb:Int,val kind:ProductKind,val surfaces:List<Int>,val coats:Int,
    val rate:BigDecimal,val unit:RateUnit,val reserve:BigDecimal,val cans:List<Can>,val goal:Goal,val shade:ShadeRef?=null,val product:CatalogIdentity?=null) {
    val displayName get()=if(shade==null)name else "$name · ${shade.label}"
    init {
        require(name.isNotBlank() && name.length<=80 && rgb in 0..0xffffff)
        require(shade==null || shade.rgb==rgb)
        require(product==null || product.barcode.isBlank() || cans.size==1)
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
data class PurchaseOptions(val cost:Purchase,val remainder:Purchase) {
    fun forGoal(goal:Goal)=if(goal==Goal.COST)cost else remainder
}
object CanOptimizer {
    private fun gcd(a:Long,b:Long):Long=if(b==0L)a else gcd(b,a%b)
    // Exact unbounded integer optimization over reachable volumes on the gcd lattice.
    // A solution beyond target+largest can can always remove one can and remain feasible.
    // Tie breakers: the other objective, then fewer cans. Reject oversized state spaces.
    fun optimize(requiredL:BigDecimal,cans:List<Can>,goal:Goal):Purchase = options(requiredL,cans).forGoal(goal)
    fun options(requiredL:BigDecimal,cans:List<Can>):PurchaseOptions {
        require(requiredL.signum()>=0 && cans.size in 1..12 && cans.map{it.ml}.distinct().size==cans.size)
        if(requiredL.signum()==0){val zero=Purchase(requiredL,0,BigDecimal.ZERO,emptyList());return PurchaseOptions(zero,zero)}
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
        var cheapest=-1;var smallest=-1
        for(v in target.toInt()..limit){
            val c=cost[v]?:continue
            if(smallest<0)smallest=v
            if(cheapest<0 || c<cost[cheapest]!! || (c.compareTo(cost[cheapest]!!)==0 && v<cheapest))cheapest=v
        }
        check(cheapest>=0 && smallest>=0)
        fun purchase(best:Int):Purchase{
            val counts=LongArray(cans.size);var v=best
            while(v>0){val i=previous[v];check(i>=0);counts[i]++;v-=sizes[i]}
            return Purchase(requiredL,best*step,cost[best]!!,cans.indices.filter{counts[it]>0}.map{CanCount(cans[it],counts[it])})
        }
        return PurchaseOptions(purchase(cheapest),purchase(smallest))
    }
}
data class PaintPoint(val x:Double,val y:Double)
data class PaintShape(val shell:List<PaintPoint>,val holes:List<List<PaintPoint>>)
data class Surface(val id:Int,val areaM2:BigDecimal,val shapes:List<PaintShape>)
data class MaterialNeed(val coating:Coating,val areaM2:BigDecimal,val baseL:BigDecimal,val requiredL:BigDecimal,val purchase:Purchase,val alternative:Purchase)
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
        require(coatings.size in 1..258)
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
            val base=if(c.unit==RateUnit.M2_PER_L)multilayer.divide(c.rate,6,RoundingMode.CEILING)else (multilayer*c.rate).setScale(6,RoundingMode.CEILING)
            val reservedArea=multilayer.multiply(BigDecimal.ONE+c.reserve.movePointLeft(2))
            // Apply reserve before division. Rounding an intermediate quotient can
            // otherwise push an exact package boundary into the next package.
            val required=if(c.unit==RateUnit.M2_PER_L)reservedArea.divide(c.rate,6,RoundingMode.CEILING)
                else (reservedArea*c.rate).setScale(6,RoundingMode.CEILING)
            val options=CanOptimizer.options(required,c.cans)
            MaterialNeed(c,area,base,required,options.forGoal(c.goal),options.forGoal(if(c.goal==Goal.COST)Goal.REMAINDER else Goal.COST))
        }
        return PaintResult(surfaces,needs)
    }
}
