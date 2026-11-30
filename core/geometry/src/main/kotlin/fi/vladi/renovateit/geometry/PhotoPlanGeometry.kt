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
    /** Projective rectification from four corners of a known rectangle in the
     * same physical plane, in order (top-left, top-right, bottom-right, bottom-left).
     * This is not a depth scanner. Verify measurements independently. */
    fun perspective(points:List<ImagePoint>,reference:List<ImagePoint>,widthUm:Long,depthUm:Long,wallHeightUm:Long):RoomPlan{
        require(points.size in 3..128 && reference.size==4 && widthUm in 1..MAX_COORD && depthUm in 1..MAX_COORD)
        val cross=reference.indices.map{i->
            val a=reference[i];val b=reference[(i+1)%4];val c=reference[(i+2)%4]
            (b.x-a.x)*(c.y-b.y)-(b.y-a.y)*(c.x-b.x)
        }
        require(cross.all{it>0.000001}||cross.all{it< -0.000001})
        val target=listOf(0.0 to 0.0,1.0 to 0.0,1.0 to 1.0,0.0 to 1.0)
        val a=Array(8){DoubleArray(9)}
        for(i in 0..3){
            val (x,y)=reference[i];val (v,w)=target[i]
            a[2*i]=doubleArrayOf(x,y,1.0,0.0,0.0,0.0,-v*x,-v*y,v)
            a[2*i+1]=doubleArrayOf(0.0,0.0,0.0,x,y,1.0,-w*x,-w*y,w)
        }
        for(j in 0..7){
            val pivot=(j..7).maxByOrNull{kotlin.math.abs(a[it][j])}!!
            require(kotlin.math.abs(a[pivot][j])>1e-10)
            val row=a[j];a[j]=a[pivot];a[pivot]=row
            val divisor=a[j][j]
            for(k in j..8)a[j][k]/=divisor
            for(i in 0..7)if(i!=j){
                val multiplier=a[i][j]
                for(k in j..8)a[i][k]-=multiplier*a[j][k]
            }
        }
        val h=DoubleArray(8){a[it][8]}
        fun denominator(p:ImagePoint)=h[6]*p.x+h[7]*p.y+1.0
        val sign=denominator(reference.first())
        require((points+reference).all{val d=denominator(it);kotlin.math.abs(d)>1e-5 && d*sign>0})
        val projected=points.map{p->
            val d=denominator(p)
            ((h[0]*p.x+h[1]*p.y+h[2])/d*widthUm) to ((h[3]*p.x+h[4]*p.y+h[5])/d*depthUm)
        }
        val minX=projected.minOf{it.first};val minY=projected.minOf{it.second}
        val vertices=projected.map{(x,y)->
            val dx=x-minX;val dy=y-minY
            require(dx.isFinite()&&dy.isFinite()&&dx in 0.0..MAX_COORD.toDouble()&&dy in 0.0..MAX_COORD.toDouble())
            Point(dx.roundToLong(),dy.roundToLong())
        }
        return RoomPlan(vertices,wallHeightUm).also{RoomGeometry.metrics(it)}
    }
}
