package fi.vladi.renovateit

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.geometry.RoomPlan
import fi.vladi.renovateit.geometry.RoomGeometry

internal data class OpeningMark(val points:List<Pair<Double,Double>>)
internal fun RoomPlan?.wallOpeningMarks(edge:Int):List<OpeningMark>{
    val p=this?:return emptyList()
    if(edge !in p.vertices.indices)return emptyList()
    return p.openings.filter{it.edge==edge}.map{o->
        val left=o.offset.toDouble();val right=(o.offset+o.width).toDouble()
        val top=(p.wallHeight-o.sill-o.height).toDouble();val bottom=(p.wallHeight-o.sill).toDouble()
        OpeningMark(listOf(left to top,right to top,right to bottom,left to bottom,left to top))
    }
}
internal fun RoomPlan?.floorOpeningMarks():List<OpeningMark>{
    val p=this?:return emptyList()
    return p.openings.map{o->
        val a=p.vertices[o.edge];val b=p.vertices[(o.edge+1)%p.vertices.size];val len=RoomGeometry.edgeLength(p,o.edge)
        fun at(n:Long):Pair<Double,Double>{val t=n/len;return (a.x+(b.x-a.x)*t) to (a.y+(b.y-a.y)*t)}
        OpeningMark(listOf(at(o.offset),at(o.offset+o.width)))
    }
}
internal fun RoomPlan?.tileOpeningMarks(edge:Int)=if(edge==-1)floorOpeningMarks()else wallOpeningMarks(edge)
internal fun DrawScope.drawOpeningMarks(marks:List<OpeningMark>,project:(Double,Double)->Offset){
    for(mark in marks)for((a,b) in mark.points.zipWithNext()){
        drawLine(Color(0xffd00000),project(a.first,a.second),project(b.first,b.second),strokeWidth=2.5.dp.toPx())
    }
}
internal fun Canvas.drawOpeningMarks(marks:List<OpeningMark>,project:(Double,Double)->PointF){
    val p=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=0xffd00000.toInt();strokeWidth=1.6f;style=Paint.Style.STROKE}
    for(mark in marks)for((a,b) in mark.points.zipWithNext()){
        val x=project(a.first,a.second);val y=project(b.first,b.second)
        drawLine(x.x,x.y,y.x,y.y,p)
    }
}
