package fi.vladi.renovateit.geometry

import kotlin.math.hypot
import kotlin.math.roundToLong

/** Coordinates share one isotropic image scale. Only for a fronto-parallel plan,
 * not perspective photos of a room. Explicit physical reference required. */
data class ImagePoint(val x:Double,val y:Double){
    init { require(x.isFinite() && y.isFinite() && x in 0.0..1.0 && y in 0.0..1.0) }
}
object PhotoPlanGeometry {
    fun trace(points:List<ImagePoint>,start:ImagePoint,end:ImagePoint,referenceUm:Long,wallHeightUm:Long,imageAspect:Double):RoomPlan{
        require(points.size in 3..128 && referenceUm in 1..MAX_COORD && imageAspect.isFinite() && imageAspect in 0.01..100.0)
        val length=hypot((end.x-start.x)*imageAspect,end.y-start.y)
        require(length>=0.005)
        val scale=referenceUm/length
        val minX=points.minOf{it.x};val minY=points.minOf{it.y}
        val vertices=points.map{
            val x=(it.x-minX)*imageAspect*scale;val y=(it.y-minY)*scale
            require(x.isFinite() && y.isFinite() && x<=MAX_COORD && y<=MAX_COORD)
            Point(x.roundToLong(),y.roundToLong())
        }
        return RoomPlan(vertices,wallHeightUm).also{RoomGeometry.metrics(it)}
    }
}
