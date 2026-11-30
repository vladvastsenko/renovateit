package fi.vladi.renovateit.geometry

import org.locationtech.jts.geom.*
import org.locationtech.jts.operation.overlayng.OverlayNG
import org.locationtech.jts.operation.overlayng.OverlayNGRobust
import org.locationtech.jts.operation.valid.IsValidOp
import java.math.BigDecimal
import java.math.BigInteger
import kotlin.math.hypot
import kotlin.math.roundToLong

// Integer micrometres. Limit coordinates to +/- 1 km to keep operations bounded.
const val MAX_COORD = 1_000_000_000L
data class Point(val x: Long, val y: Long) {
    init { require(x in -MAX_COORD..MAX_COORD && y in -MAX_COORD..MAX_COORD) }
}
data class Obstacle(val x: Long, val y: Long, val width: Long, val depth: Long) {
    init { require(width in 1..MAX_COORD && depth in 1..MAX_COORD); Point(x,y); Point(x+width,y+depth) }
    fun vertices() = listOf(Point(x,y), Point(x+width,y), Point(x+width,y+depth), Point(x,y+depth))
}
enum class OpeningKind { DOOR, WINDOW }
data class Opening(val edge: Int, val offset: Long, val width: Long, val sill: Long, val height: Long, val kind: OpeningKind) {
    init { require(edge >= 0 && offset in 0..MAX_COORD && width in 1..MAX_COORD && sill in 0..MAX_COORD && height in 1..MAX_COORD) }
}
data class RoomPlan(val vertices: List<Point>, val wallHeight: Long, val obstacles: List<Obstacle> = emptyList(),
    val openings: List<Opening> = emptyList()) {
    init { require(vertices.size in 3..128 && wallHeight in 1..MAX_COORD && obstacles.size <= 128 && openings.size <= 128) }
    companion object {
        fun rectangle(w: Long, d: Long, h: Long):RoomPlan {
            require(w in 1..MAX_COORD && d in 1..MAX_COORD)
            return RoomPlan(listOf(Point(0,0), Point(w,0), Point(w,d), Point(0,d)),h)
        }
        fun lShape(w: Long, d: Long, h: Long, cutW: Long, cutD: Long): RoomPlan {
            require(w in 1..MAX_COORD && d in 1..MAX_COORD && cutW in 1 until w && cutD in 1 until d)
            return RoomPlan(listOf(Point(0,0),Point(w,0),Point(w,d-cutD),Point(w-cutW,d-cutD),Point(w-cutW,d),Point(0,d)),h)
        }
        fun uShape(w: Long, d: Long, h: Long, arm: Long, recess: Long): RoomPlan {
            require(w in 1..MAX_COORD && d in 1..MAX_COORD && arm > 0 && arm < w/2 && recess in 1 until d)
            return RoomPlan(listOf(Point(0,0),Point(w,0),Point(w,d),Point(w-arm,d),Point(w-arm,d-recess),Point(arm,d-recess),Point(arm,d),Point(0,d)),h)
        }
    }
}
/** Opening edits use the same validated plan as every layout and archive. */
object OpeningEdits {
    fun put(plan:RoomPlan,index:Int?,opening:Opening):RoomPlan{
        val list=plan.openings.toMutableList()
        if(index==null)list.add(opening)else {require(index in list.indices);list[index]=opening}
        return plan.copy(openings=list.toList()).also{RoomGeometry.metrics(it)}
    }
    fun remove(plan:RoomPlan,index:Int):RoomPlan{
        require(index in plan.openings.indices)
        return plan.copy(openings=plan.openings.filterIndexed{i,_->i!=index}).also{RoomGeometry.metrics(it)}
    }
}
data class RoomMetrics(val grossFloorM2: BigDecimal, val netFloorM2: Double, val perimeterM: Double,
    val grossWallM2: Double, val netWallM2: Double)
object RoomGeometry {
    private val factory = GeometryFactory(PrecisionModel(1.0))
    private fun polygon(points: List<Point>): Polygon {
        require(points.distinct().size == points.size)
        val coords = (points + points.first()).map { Coordinate(it.x.toDouble(),it.y.toDouble()) }.toTypedArray()
        val p = factory.createPolygon(coords)
        require(IsValidOp(p).isValid && p.area > 0)
        return p
    }
    fun edgeLength(plan: RoomPlan, edge: Int): Double {
        require(edge in plan.vertices.indices)
        val a = plan.vertices[edge]; val b = plan.vertices[(edge+1)%plan.vertices.size]
        return hypot((b.x-a.x).toDouble(),(b.y-a.y).toDouble())
    }
    private fun difference(a: Geometry,b: Geometry) = OverlayNGRobust.overlay(a,b,OverlayNG.DIFFERENCE)
    private fun union(a: Geometry,b: Geometry) = OverlayNGRobust.overlay(a,b,OverlayNG.UNION)
    fun usableFloor(plan: RoomPlan): Geometry {
        val outer = polygon(plan.vertices)
        var usable: Geometry = outer
        for (obstacle in plan.obstacles) {
            val p = polygon(obstacle.vertices())
            require(outer.covers(p))
            usable = difference(usable,p)
        }
        return usable
    }
    fun metrics(plan: RoomPlan): RoomMetrics {
        val floor = usableFloor(plan)
        var twiceArea = BigInteger.ZERO
        var perimeter = 0.0
        for (i in plan.vertices.indices) {
            val a = plan.vertices[i]; val b = plan.vertices[(i+1)%plan.vertices.size]
            twiceArea = twiceArea.add(BigInteger.valueOf(a.x).multiply(BigInteger.valueOf(b.y))
                .subtract(BigInteger.valueOf(b.x).multiply(BigInteger.valueOf(a.y))))
            perimeter += edgeLength(plan,i)
        }
        val gross = BigDecimal(twiceArea.abs()).divide(BigDecimal("2000000000000"))
        var openingArea = 0.0
        for ((edge, openings) in plan.openings.groupBy { it.edge }) {
            val len = edgeLength(plan,edge)
            var combined: Geometry = factory.createPolygon()
            for (o in openings) {
                require(o.offset+o.width <= len && o.sill+o.height <= plan.wallHeight)
                require(o.kind != OpeningKind.DOOR || o.sill == 0L)
                val p = polygon(listOf(Point(o.offset,o.sill),Point(o.offset+o.width,o.sill),
                    Point(o.offset+o.width,o.sill+o.height),Point(o.offset,o.sill+o.height)))
                combined = union(combined,p)
            }
            openingArea += combined.area
        }
        val wall = perimeter * plan.wallHeight / 1e12
        return RoomMetrics(gross,floor.area/1e12,perimeter/1e6,wall,(wall-openingArea/1e12).coerceAtLeast(0.0))
    }
}
// Versioned compact local representation. All fields are integers or enum names;
// strict parsing, bounded input, no locale-dependent decimals.
object PlanCodec {
    fun encode(plan: RoomPlan): String {
        RoomGeometry.metrics(plan)
        return listOf("1",plan.wallHeight.toString(),plan.vertices.joinToString(";") { "${it.x},${it.y}" },
            plan.obstacles.joinToString(";") { "${it.x},${it.y},${it.width},${it.depth}" },
            plan.openings.joinToString(";") { "${it.edge},${it.offset},${it.width},${it.sill},${it.height},${it.kind.name}" }).joinToString("|")
    }
    fun decode(value: String): RoomPlan {
        require(value.length <= 64000)
        val p = value.split('|'); require(p.size==5 && p[0]=="1")
        fun records(s: String) = if(s.isEmpty()) emptyList() else s.split(';').map { it.split(',') }.also { require(it.size<=128) }
        val plan = RoomPlan(records(p[2]).map { require(it.size==2); Point(it[0].toLong(),it[1].toLong()) },p[1].toLong(),
            records(p[3]).map { require(it.size==4); Obstacle(it[0].toLong(),it[1].toLong(),it[2].toLong(),it[3].toLong()) },
            records(p[4]).map { require(it.size==6); Opening(it[0].toInt(),it[1].toLong(),it[2].toLong(),it[3].toLong(),it[4].toLong(),OpeningKind.valueOf(it[5])) })
        RoomGeometry.metrics(plan)
        return plan
    }
}
