package fi.vladi.renovateit

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.pdf.PdfDocument
import fi.vladi.renovateit.database.ProjectSnapshot
import fi.vladi.renovateit.geometry.*

/** Overview of deliberately positioned rooms. Each room retains its own
 * detailed material drawings; no inferred wall construction or door linkage. */
internal fun appendCombinedPlan(doc:PdfDocument,context:Context,project:ProjectSnapshot){
    val entries=combinedEntries(project,false)
    if(entries.size<2)return
    val rooms=entries.map{it.room}
    val overlap=CombinedRoomPlan.overlaps(rooms)
    val left=rooms.minOf{it.position.left}.toDouble();val top=rooms.minOf{it.position.top}.toDouble()
    val width=rooms.maxOf{it.position.left+it.width}-left
    val height=rooms.maxOf{it.position.top+it.height}-top
    val scale=minOf(750.0/width,430.0/height)
    fun p(v:SymbolPoint)=PointF((421+(v.u-left-width/2)*scale).toFloat(),(320+(v.v-top-height/2)*scale).toFloat())
    val page=doc.startPage(PdfDocument.PageInfo.Builder(842,595,doc.pages.size+1).create())
    try{
        val c=page.canvas
        val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(Color.WHITE)
        fun text(s:String,x:Float,y:Float,size:Float,center:Boolean=false){
            paint.style=Paint.Style.FILL;paint.color=Color.BLACK;paint.textSize=size
            paint.textAlign=if(center)Paint.Align.CENTER else Paint.Align.LEFT
            c.drawText(s,x,y,paint)
        }
        fun line(a:PointF,b:PointF,color:Int,weight:Float=1f){
            paint.style=Paint.Style.STROKE;paint.color=color;paint.strokeWidth=weight
            c.drawLine(a.x,a.y,b.x,b.y,paint)
        }
        text(context.getString(R.string.combined_plan),24f,29f,17f)
        text(project.project.name.take(100),24f,49f,13f)
        text(context.getString(R.string.combined_saved_only),24f,65f,10f)
        if(overlap.isNotEmpty())text(context.getString(R.string.combined_overlap),24f,81f,10f)
        for(e in entries){
            val room=e.room
            val color=if(room.id in overlap)0xffb00020.toInt()else 0xff263746.toInt()
            val path=Path().apply{room.outline().forEachIndexed{i,v->val q=p(v);if(i==0)moveTo(q.x,q.y)else lineTo(q.x,q.y)};close()}
            paint.color=0xfff0f3f5.toInt();paint.style=Paint.Style.FILL;c.drawPath(path,paint)
            paint.color=color;paint.style=Paint.Style.STROKE;paint.strokeWidth=1.8f;c.drawPath(path,paint)
            for(o in room.plan.openings){
                val a=room.plan.vertices[o.edge];val b=room.plan.vertices[(o.edge+1)%room.plan.vertices.size];val l=RoomGeometry.edgeLength(room.plan,o.edge)
                fun at(n:Long)=p(room.world(a.x+(b.x-a.x)*n/l,a.y+(b.y-a.y)*n/l))
                line(at(o.offset),at(o.offset+o.width),0xffb00020.toInt(),2.4f)
            }
            for(item in e.equipment)for(stroke in EquipmentDrawing.plan(item,room.plan))stroke.zipWithNext().forEach{(u,v)->
                line(p(room.world(u.u,u.v)),p(room.world(v.u,v.v)),0xff235c78.toInt())
            }
            val mid=p(SymbolPoint(room.position.left+room.width/2.0,room.position.top+room.height/2.0))
            c.save()
            val a=p(SymbolPoint(room.position.left.toDouble(),room.position.top.toDouble()))
            val b=p(SymbolPoint((room.position.left+room.width).toDouble(),(room.position.top+room.height).toDouble()))
            c.clipRect(a.x,a.y,b.x,b.y)
            text(e.name,mid.x,mid.y,10f,true);c.restore()
        }
        text(page.info.pageNumber.toString(),790f,576f,10f)
    }finally{doc.finishPage(page)}
}
