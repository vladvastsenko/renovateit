package fi.vladi.renovateit.geometry

import kotlin.math.*

/** Orthographic view from ABOVE the floor, with opposite azimuths.
 * Room coordinates are X right, Y down on the plan, and Z UP from the floor.
 * The camera's horizontal direction points from the room towards the viewer.
 * Screen Y increases downwards; a higher Z must always move UP on the sheet. */
class RoomAxonometry(opposite:Boolean=false){
    private val direction=if(opposite)-1.0 else 1.0
    private val azimuth=Math.toRadians(40.0)
    private val elevation=Math.toRadians(52.0)
    private val towardX=direction*cos(azimuth)
    private val towardY=direction*sin(azimuth)
    private val downFloor=sin(elevation)
    private val upHeight=cos(elevation)

    private fun horizontalDepth(x:Double,y:Double)=x*towardX+y*towardY

    fun project(x:Double,y:Double,z:Double):Pair<Double,Double>{
        val right=x*towardY-y*towardX
        return right to (horizontalDepth(x,y)*downFloor-z*upHeight)
    }

    /** Larger depth is closer to the elevated observer. A point above a floor
     * point is closer, never farther, unlike a view of the underside. */
    fun depth(x:Double,y:Double,z:Double)=horizontalDepth(x,y)*upHeight+z*downFloor

    fun visibleWalls(plan:RoomPlan):List<Int>{
        val signed=plan.vertices.indices.sumOf{i->
            val a=plan.vertices[i];val b=plan.vertices[(i+1)%plan.vertices.size]
            a.x.toDouble()*b.y-b.x.toDouble()*a.y
        }
        // Keep only rear walls whose INTERIOR faces the elevated camera.
        // Foreground walls are omitted entirely; visible walls retain their full height.
        return plan.vertices.indices.filter{i->
            val a=plan.vertices[i];val b=plan.vertices[(i+1)%plan.vertices.size]
            val dx=b.x.toDouble()-a.x;val dy=b.y.toDouble()-a.y
            val normal=(-dy*towardX+dx*towardY)*sign(signed)
            normal>0 || (normal==0.0 && direction>0)
        }.sortedBy{i->
            val a=plan.vertices[i];val b=plan.vertices[(i+1)%plan.vertices.size]
            horizontalDepth((a.x.toDouble()+b.x)/2,(a.y.toDouble()+b.y)/2)
        }
    }
}
