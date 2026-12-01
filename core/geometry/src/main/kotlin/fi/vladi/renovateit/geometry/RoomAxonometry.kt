package fi.vladi.renovateit.geometry

import kotlin.math.*

/** A pair of orthographic cameras separated by 180 degrees in azimuth.
 * Elevation is measured above the floor; physical wall heights are preserved. */
class RoomAxonometry(opposite:Boolean=false){
    private val direction=if(opposite)-1.0 else 1.0
    private val elevation=Math.toRadians(68.0)
    fun project(x:Double,y:Double,z:Double):Pair<Double,Double>{
        val depth=direction*(x+y)/sqrt(2.0)
        return direction*(x-y)/sqrt(2.0) to (depth*sin(elevation)-z*cos(elevation))
    }
    fun visibleWalls(plan:RoomPlan):List<Int>{
        val signed=plan.vertices.indices.sumOf{i->
            val a=plan.vertices[i];val b=plan.vertices[(i+1)%plan.vertices.size]
            a.x.toDouble()*b.y-b.x.toDouble()*a.y
        }
        // Select inward-facing rear walls, independent of polygon winding.
        // Include edge-on walls on one side only so every wall appears in at least one view.
        return plan.vertices.indices.filter{i->
            val a=plan.vertices[i];val b=plan.vertices[(i+1)%plan.vertices.size]
            val normal=(b.x.toDouble()-a.x-(b.y.toDouble()-a.y))*sign(signed)
            normal*direction>0 || (normal==0.0 && direction>0)
        }.sortedBy{i->
            val a=plan.vertices[i];val b=plan.vertices[(i+1)%plan.vertices.size]
            direction*(a.x.toDouble()+a.y+b.x+b.y)
        }
    }
}
