package fi.vladi.renovateit

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import fi.vladi.renovateit.database.RoomSnapshot
import fi.vladi.renovateit.database.ProjectSnapshot
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.settings.UnitSystem
import fi.vladi.renovateit.tiles.*
import fi.vladi.renovateit.flooring.*
import fi.vladi.renovateit.wallpaper.*
import fi.vladi.renovateit.painting.*
import org.locationtech.jts.geom.Geometry
import org.locationtech.jts.geom.Polygon
import org.locationtech.jts.geom.GeometryCollection
import kotlin.math.*

private data class P2(val x:Double,val y:Double)
private data class FaceShape(val rings:List<List<P2>>,val rgb:Int)
private data class Face(val id:Int,val width:Double,val height:Double,val origin:P2,val shapes:List<FaceShape>,
    val finish:String,val conflict:Boolean=false)
private const val FLOOR=-1
private const val CEILING=-2
private val neutral=0xfff2f4f5.toInt()
private val jointColor=0xffe1e6e9.toInt()
private val tileColor=0xffd5e0e5.toInt()
private val narrowColor=0xffe6a196.toInt()
private val paperColors=listOf(0xffd0ded4.toInt(),0xffe6d3ad.toInt(),0xffc7d7e7.toInt(),0xffe4c9c7.toInt(),0xffd9d4e5.toInt())
private fun geometryShapes(g:Geometry,rgb:Int):List<FaceShape> = when(g){
    is Polygon->if(g.isEmpty)emptyList()else listOf(FaceShape((listOf(g.exteriorRing)+(0 until g.numInteriorRing).map{g.getInteriorRingN(it)}).map{r->r.coordinates.dropLast(1).map{P2(it.x,it.y)}},rgb))
    is GeometryCollection->(0 until g.numGeometries).flatMap{geometryShapes(g.getGeometryN(it),rgb)}
    else->emptyList()
}
private fun tileShape(s:fi.vladi.renovateit.tiles.Shape,color:Int)=FaceShape((listOf(s.shell)+s.holes).map{r->r.points.map{P2(it.x,it.y)}},color)
private fun floorShape(s:FloorShape,color:Int)=FaceShape((listOf(s.shell)+s.holes).map{r->r.map{P2(it.x,it.y)}},color)
private fun paperShape(s:PaperShape,color:Int)=FaceShape((listOf(s.shell)+s.holes).map{r->r.map{P2(it.x,it.y)}},color)
private fun paintShape(s:PaintShape,color:Int)=FaceShape((listOf(s.shell)+s.holes).map{r->r.map{P2(it.x,it.y)}},color)
private fun <T> safely(block:()->T):T?=try{block()}catch(e:InterruptedException){throw e}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){null}

/** Compact overview uses the same saved inputs and engines as the individual editor exports.
 * Conflicting or stale finishes are never presented as a single confirmed surface. */
private fun faces(context:Context,room:RoomSnapshot,plan:RoomPlan):Map<Int,Face>{
    fun label(id:Int)=context.getString(id)
    val hash=TileSavedCodec.fingerprint(plan)
    val layers=mutableMapOf<Int,MutableList<Pair<String,List<FaceShape>>>>()
    fun add(id:Int,name:String,shapes:List<FaceShape>){layers.getOrPut(id){mutableListOf()}.add(name to shapes)}
    for(entry in room.tiles){
        if(Thread.currentThread().isInterrupted)throw InterruptedException()
        safely{
            val s=TileSavedCodec.decode(entry.payload)
            if(s.planHash==hash){
                val g=if(entry.surface<0)TileSurface.floor(plan)else TileSurface.wall(plan,entry.surface)
                val r=TileEngine.layout(g,s.spec,s.placement)
                add(entry.surface,s.product?.name?.takeIf{it.isNotBlank()}?:label(R.string.tiles),geometryShapes(g,jointColor)+r.pieces.flatMap{p->p.shapes.map{tileShape(it,if(p.narrow)narrowColor else if(p.full)tileColor else 0xffe9cf9f.toInt())}})
            }
        }
    }
    for(entry in room.calculations){
        if(Thread.currentThread().isInterrupted)throw InterruptedException()
        safely{
            when(entry.kind){
                "flooring"->{
                    val s=FloorSavedCodec.decode(entry.payload)
                    if(s.planHash==hash){
                        val r=FloorEngine.layout(plan,s.spec)
                        val name=label(when(s.spec.material){FloorMaterial.PARQUET->R.string.floor_parquet;FloorMaterial.LAMINATE->R.string.floor_laminate;FloorMaterial.VINYL->R.string.floor_vinyl})
                        add(FLOOR,s.product?.name?.takeIf{it.isNotBlank()}?:name,r.pieces.map{p->floorShape(p.shape,if(p.short||p.narrow)narrowColor else if(p.row%2==0)0xffc7a781.toInt() else 0xffddc5a5.toInt())})
                    }
                }
                "wallpaper"->for(s in PaperSavedCodec.decodeAll(entry.payload)){
                    if(s.hash==hash){
                        val r=WallpaperEngine.calculate(plan,s.spec,s.walls)
                        val rolls=r.rolls.flatMap{it.cuts}.associateBy{it.piece}
                        for(w in r.walls)add(w.index,s.product?.name?.takeIf{it.isNotBlank()}?:label(R.string.wallpaper),r.pieces.filter{it.wall==w.index}.flatMap{p->p.shapes.map{paperShape(it,paperColors[(rolls.getValue(p.id).roll-1)%paperColors.size])}})
                    }
                }
                "paneling"->{
                    val s=PanelCodec.decode(entry.payload)
                    if(s.hash==hash){
                        for(face in PanelEngine.layout(plan,s.spec,s.surfaces).faces)
                            add(if(face.surface<0)CEILING else face.surface,label(R.string.panel_title),
                                face.pieces.mapIndexed{i,p->FaceShape(p.rings.map{r->r.map{P2(it.u,it.v)}},
                                    if(i%2==0)0xffdfc5a0.toInt()else 0xffefdcc2.toInt())})
                    }
                }
                "painting"->{
                    val s=PaintSavedCodec.decode(entry.payload)
                    if(s.hash==hash){
                        val r=PaintEngine.calculate(plan,s.coatings,s.excludeCeilingObstacles)
                        for(m in r.materials.filter{it.coating.kind==ProductKind.PAINT}){
                            for(v in r.surfaces.filter{it.id in m.coating.surfaces})add(if(v.id<0)CEILING else v.id,m.coating.displayName,v.shapes.map{paintShape(it,0xff000000.toInt() or m.coating.rgb)})
                        }
                    }
                }
            }
        }
    }
    val minX=plan.vertices.minOf{it.x}.toDouble();val minY=plan.vertices.minOf{it.y}.toDouble()
    val width=plan.vertices.maxOf{it.x}-minX;val depth=plan.vertices.maxOf{it.y}-minY
    val floor=RoomGeometry.usableFloor(plan)
    val ceiling=PaintEngine.surfaces(plan,false).first{it.id<0}.shapes.map{paintShape(it,neutral)}
    return (listOf(FLOOR,CEILING)+plan.vertices.indices).associateWith{id->
        val candidates=layers[id].orEmpty()
        val base=when(id){FLOOR->geometryShapes(floor,neutral);CEILING->ceiling;else->geometryShapes(TileSurface.wall(plan,id),neutral)}
        val horiz=id<0
        Face(id,if(horiz)width else RoomGeometry.edgeLength(plan,id),if(horiz)depth else plan.wallHeight.toDouble(),
            if(horiz)P2(minX,minY)else P2(0.0,0.0),
            if(candidates.size==1)base+candidates.single().second else base,
            if(candidates.size==1)candidates.single().first else if(candidates.size>1)label(R.string.shop_overlap)else "",
            candidates.size>1)
    }
}

private class OverviewDraw(val c:Canvas){
    private val p=Paint(Paint.ANTI_ALIAS_FLAG)
    fun text(s:String,x:Float,y:Float,size:Float=11f,max:Float=790f,center:Boolean=false,color:Int=Color.BLACK){
        p.style=Paint.Style.FILL;p.color=color;p.textSize=size;p.textAlign=if(center)Paint.Align.CENTER else Paint.Align.LEFT
        while(p.measureText(s)>max&&p.textSize>7f)p.textSize-=.5f
        c.save();c.clipRect(if(center)x-max/2 else x,y-size-3,if(center)x+max/2 else x+max,y+4);c.drawText(s,x,y,p);c.restore()
    }
    fun line(a:PointF,b:PointF,color:Int=0xff657783.toInt(),stroke:Float=.6f){
        p.color=color;p.style=Paint.Style.STROKE;p.strokeWidth=stroke;c.drawLine(a.x,a.y,b.x,b.y,p)
    }
    fun shape(s:FaceShape,project:(P2)->PointF,stroke:Float=.45f){
        val path=Path().apply{fillType=Path.FillType.EVEN_ODD
            for(r in s.rings){r.forEachIndexed{i,v->val a=project(v);if(i==0)moveTo(a.x,a.y)else lineTo(a.x,a.y)};close()}}
        p.style=Paint.Style.FILL;p.color=s.rgb;c.drawPath(path,p)
        p.style=Paint.Style.STROKE;p.strokeWidth=stroke;p.color=0xff7c8990.toInt();c.drawPath(path,p)
    }
    /** Engineering ticks and text are screen/page-sized, not world-sized. */
    fun dimension(a:PointF,b:PointF,label:String,vertical:Boolean=false){
        val color=0xff395467.toInt()
        line(a,b,color,.65f)
        for(v in listOf(a,b))line(PointF(v.x-3f,v.y+3f),PointF(v.x+3f,v.y-3f),color,.85f)
        val x=(a.x+b.x)/2;val y=(a.y+b.y)/2
        if(vertical){
            c.save();c.rotate(-90f,x,y)
            text(label,x,y-3f,8f,120f,true,color);c.restore()
        }else text(label,x,y-3f,8f,120f,true,color)
    }
    fun dashedOutline(points:List<PointF>){
        p.style=Paint.Style.STROKE;p.strokeWidth=1.5f;p.color=0xff147da3.toInt()
        p.pathEffect=android.graphics.DashPathEffect(floatArrayOf(5f,3f),0f)
        val path=Path().apply{points.forEachIndexed{i,a->if(i==0)moveTo(a.x,a.y)else lineTo(a.x,a.y)};close()}
        c.drawPath(path,p);p.pathEffect=null
    }
}
private val openingRed=0xffd00000.toInt()
private fun openingCorners(o:Opening,height:Double)=listOf(
    P2(o.offset.toDouble(),height-o.sill-o.height),P2((o.offset+o.width).toDouble(),height-o.sill-o.height),
    P2((o.offset+o.width).toDouble(),height-o.sill),P2(o.offset.toDouble(),height-o.sill))
private fun drawOpening(d:OverviewDraw,o:Opening,height:Double,project:(P2)->PointF){
    val pts=openingCorners(o,height).map(project)
    for(i in pts.indices)d.line(pts[i],pts[(i+1)%pts.size],openingRed,1.8f)
}
private fun drawPlanOpenings(d:OverviewDraw,plan:RoomPlan,project:(P2)->PointF){
    for(o in plan.openings){
        val a=plan.vertices[o.edge];val b=plan.vertices[(o.edge+1)%plan.vertices.size]
        val len=RoomGeometry.edgeLength(plan,o.edge)
        fun at(n:Long)=project(P2(a.x+(b.x-a.x)*n/len,a.y+(b.y-a.y)*n/len))
        d.line(at(o.offset),at(o.offset+o.width),openingRed,2.4f)
    }
}
private fun corners(f:Face)=listOf(f.origin,P2(f.origin.x+f.width,f.origin.y),P2(f.origin.x+f.width,f.origin.y+f.height),P2(f.origin.x,f.origin.y+f.height))
private fun title(context:Context,id:Int)=when(id){FLOOR->context.getString(R.string.tile_floor);CEILING->context.getString(R.string.paint_ceiling);else->context.getString(R.string.tile_wall,id+1)}
private fun dim(v:Double,units:UnitSystem):String=java.math.BigDecimal.valueOf(v/roomLengthFactor(units)).setScale(1,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
private fun overviewHeader(d:OverviewDraw,name:String,heading:String,note:String,page:Int){
    d.c.drawColor(Color.WHITE);d.text("RenovateIt — "+heading,24f,29f,17f)
    d.text(name,24f,48f,13f);d.text(note,24f,65f,10f)
    d.text(page.toString(),790f,576f,10f,40f)
}
private fun drawAxon(c:Canvas,context:Context,name:String,plan:RoomPlan,faces:Map<Int,Face>,units:UnitSystem,page:Int,opposite:Boolean,equipment:List<RoomEquipment>){
    val d=OverviewDraw(c)
    overviewHeader(d,name,context.getString(R.string.pdf_axon)+" · "+(if(opposite)"2/2"else"1/2"),context.getString(R.string.pdf_axon_note),page)
    // Elevated orthographic camera: floor at Z=0, full walls extend upward.
    // Use identical projection for the floor, wall surfaces, tiles and openings.
    val camera=RoomAxonometry(opposite)
    fun raw(x:Double,y:Double,z:Double):P2 {
        val v=camera.project(x,y,z);return P2(v.first,v.second)
    }
    val visible=camera.visibleWalls(plan)
    val bounds=plan.vertices.map{v->raw(v.x.toDouble(),v.y.toDouble(),0.0)}+
        visible.flatMap{i->listOf(plan.vertices[i],plan.vertices[(i+1)%plan.vertices.size]).map{v->raw(v.x.toDouble(),v.y.toDouble(),plan.wallHeight.toDouble())}}
    val x0=bounds.minOf{it.x};val y0=bounds.minOf{it.y};val bw=bounds.maxOf{it.x}-x0;val bh=bounds.maxOf{it.y}-y0
    val scale=minOf(574.0/bw,452.0/bh)
    fun project(v:P2)=PointF((25+(574-bw*scale)/2+(v.x-x0)*scale).toFloat(),(83+(452-bh*scale)/2+(v.y-y0)*scale).toFloat())
    fun floorPoint(v:P2)=project(raw(v.x,v.y,0.0))
    val floor=faces.getValue(FLOOR)
    // The top face of the floor is the visible surface. A narrow, schematic
    // shadow below the foreground edge clarifies that we look down onto it;
    // this is a graphic line weight, not a physical slab thickness.
    val foreground=plan.vertices.indices.filter{it !in visible}
    for(i in foreground){
        val a=plan.vertices[i];val b=plan.vertices[(i+1)%plan.vertices.size]
        val p=floorPoint(P2(a.x.toDouble(),a.y.toDouble()));val q=floorPoint(P2(b.x.toDouble(),b.y.toDouble()))
        d.line(PointF(p.x,p.y+3f),PointF(q.x,q.y+3f),0xff8a969d.toInt(),4f)
    }
    floor.shapes.forEachIndexed{index,shape->
        d.shape(if(index==0&&shape.rgb==neutral)shape.copy(rgb=0xffe6dfd1.toInt())else shape,::floorPoint)
    }
    for(obstacle in plan.obstacles){
        d.shape(FaceShape(listOf(obstacle.vertices().map{P2(it.x.toDouble(),it.y.toDouble())}),0xffbbc5c9.toInt()),::floorPoint)
    }
    for(i in visible){
        val face=faces.getValue(i);val a=plan.vertices[i];val b=plan.vertices[(i+1)%plan.vertices.size]
        fun wallPoint(v:P2):PointF{val t=v.x/face.width;return project(raw(a.x+(b.x-a.x)*t,a.y+(b.y-a.y)*t,plan.wallHeight-v.y))}
        face.shapes.forEachIndexed{index,shape->
            val wallTone=if(kotlin.math.abs(b.x-a.x)>=kotlin.math.abs(b.y-a.y))0xffe1e8ed.toInt()else 0xffcbd6df.toInt()
            d.shape(if(index==0&&shape.rgb==neutral)shape.copy(rgb=wallTone)else shape,::wallPoint)
        }
        // Emphasize the actual top edge, not the bottom of a shortened wall.
        // Use the real geometry's boundary so openings reaching the top are not bridged.
        face.shapes.firstOrNull()?.rings?.forEach{ring->
            for(j in ring.indices){
                val u=ring[j];val v=ring[(j+1)%ring.size]
                if(kotlin.math.abs(u.y)<1.0&&kotlin.math.abs(v.y)<1.0)d.line(wallPoint(u),wallPoint(v),0xff46545e.toInt(),1.7f)
            }
        }
        plan.openings.filter{it.edge==i}.forEach{drawOpening(d,it,face.height,::wallPoint)}
        val at=wallPoint(P2(face.width/2,0.0));d.text(title(context,i),at.x,at.y-6,10f,100f,true)
    }
    // Draw the cut-away floor perimeter and wall IDs without inventing obstacle height.
    for(i in plan.vertices.indices){
        val a=plan.vertices[i];val b=plan.vertices[(i+1)%plan.vertices.size]
        val p=floorPoint(P2(a.x.toDouble(),a.y.toDouble()));val q=floorPoint(P2(b.x.toDouble(),b.y.toDouble()))
        if(i !in visible){d.line(p,q,0xff46545e.toInt(),1.7f);d.text((i+1).toString(),(p.x+q.x)/2,(p.y+q.y)/2+14,10f,40f,true)}
    }
    drawPlanOpenings(d,plan,::floorPoint)
    // Wireframe volumes intentionally preserve the visible finish layout.
    for(item in equipment){
        for(stroke in EquipmentDrawing.volume(item,plan)){
            stroke.zipWithNext().forEach{(u,v)->
                d.line(project(raw(u.x,u.y,u.z)),project(raw(v.x,v.y,v.z)),0xff235c78.toInt(),1.1f)
            }
        }
    }
    val unit=roomLengthUnit(units)
    d.text(context.getString(R.string.wall_height)+": "+dim(plan.wallHeight.toDouble(),units)+" "+unit,615f,97f,11f,200f)
    d.text(context.getString(R.string.pdf_surface_key),615f,118f,12f,200f)
    // Full list is provided on the following elevations, so large polygons do not overflow the legend.
    for((j,f) in faces.values.take(15).withIndex()){
        d.text(title(context,f.id)+(if(f.finish.isNotEmpty())" · "+f.finish else ""),615f,138f+j*24,10f,200f)
    }
}
private fun drawFlat(d:OverviewDraw,context:Context,f:Face,rect:RectF,units:UnitSystem,openings:List<Opening> = emptyList(),plan:RoomPlan?=null,equipment:List<RoomEquipment> = emptyList(),equipmentPlan:RoomPlan?=plan,showDimensions:Boolean=false,fixedScale:Double?=null){
    val unit=roomLengthUnit(units)
    d.text(title(context,f.id)+(if(f.finish.isNotEmpty())" · "+f.finish else ""),rect.left,rect.top+13,12f,rect.width())
    d.text(dim(f.width,units)+" × "+dim(f.height,units)+" "+unit,rect.left,rect.top+28,10f,rect.width())
    val scale=fixedScale?:if(showDimensions)minOf((rect.width()-150)/f.width,(rect.height()-130)/f.height) else minOf((rect.width()-24)/f.width,(rect.height()-62)/f.height)
    fun project(v:P2)=PointF((rect.centerX()+(v.x-f.origin.x-f.width/2)*scale).toFloat(),(rect.top+40+(rect.height()-60-f.height*scale)/2+(v.y-f.origin.y)*scale).toFloat())
    f.shapes.forEach{d.shape(it,::project)}
    if(plan!=null)drawPlanOpenings(d,plan,::project)
    for(o in openings){
        drawOpening(d,o,f.height,::project)
        val middle=project(P2(o.offset+o.width/2.0,f.height-o.sill-o.height/2.0))
        val available=(o.width*scale).toFloat()-4f
        if(available>=25f && o.height*scale>=20){
            d.text(roomLengthText(o.width,units)+" × "+roomLengthText(o.height,units)+" "+unit,middle.x,middle.y,9f,available,center=true)
        }
    }
    if(equipmentPlan!=null && f.id!=CEILING){
        for(item in equipment){
            val strokes=if(f.id==FLOOR)EquipmentDrawing.plan(item,equipmentPlan)else EquipmentDrawing.elevation(item,equipmentPlan,f.id)
            for(stroke in strokes)stroke.zipWithNext().forEach{(u,v)->
                d.line(project(P2(u.u,u.v)),project(P2(v.u,v.v)),0xff235c78.toInt(),1.0f)
            }
        }
        if(showDimensions && f.id>=0){
            val p0=project(P2(0.0,0.0));val p1=project(P2(f.width,f.height))
            fun measure(v:Long)=roomLengthText(v,units)+" "+unit
            d.dimension(PointF(p0.x,p0.y-16f),PointF(p1.x,p0.y-16f),dim(f.width,units)+" "+unit)
            d.dimension(PointF(p0.x-20f,p0.y),PointF(p0.x-20f,p1.y),dim(f.height,units)+" "+unit,true)
            val attached=equipment.mapNotNull{item->EquipmentDimensioning.onWall(item,equipmentPlan,f.id)?.let{item to it}}
            // Label non-overlapping spans; the complete equipment schedule retains
            // all dimensions when a congested drawing cannot show every label.
            val occupied=mutableListOf<RectF>()
            for((_,v) in attached){
                val tl=project(P2(v.left.toDouble(),v.top.toDouble()))
                val br=project(P2(v.right.toDouble(),v.bottom.toDouble()))
                val labelWidth=measure(v.width).length*4f
                val center=(tl.x+br.x)/2
                val box=RectF(minOf(tl.x,center-labelWidth/2)-3f,tl.y-22f,maxOf(br.x,center+labelWidth/2)+3f,tl.y+2f)
                if(box.top>=p0.y && occupied.none{RectF.intersects(it,box)}){
                    d.dimension(PointF(tl.x,tl.y-7f),PointF(br.x,tl.y-7f),measure(v.width));occupied.add(box)
                }
                if(v.mountingHeight>0){
                    val bx=br.x+9f;val mid=(br.y+p1.y)/2
                    val heightBox=RectF(bx-12f,minOf(br.y,mid-35f),bx+4f,maxOf(p1.y,mid+35f))
                    if(heightBox.right<=rect.right-5f && heightBox.top>=rect.top+38f && heightBox.bottom<=rect.bottom-4f && occupied.none{RectF.intersects(it,heightBox)}){
                        d.dimension(PointF(bx,br.y),PointF(bx,p1.y),measure(v.mountingHeight),true);occupied.add(heightBox)
                    }
                }
            }
        }
    }
}

internal fun appendRoomOverview(doc:PdfDocument,context:Context,name:String,room:RoomSnapshot,plan:RoomPlan,units:UnitSystem){
    val f=faces(context,room,plan)
    val equipment=room.calculations.firstOrNull{it.kind==EquipmentCodec.KIND}?.payload?.let(EquipmentCodec::decode).orEmpty()
    fun page(draw:(Canvas,Int)->Unit){
        val number=doc.pages.size+1
        val p=doc.startPage(PdfDocument.PageInfo.Builder(842,595,number).create())
        try{draw(p.canvas,number)}finally{doc.finishPage(p)}
    }
    page{c,n->drawAxon(c,context,name,plan,f,units,n,false,equipment)}
    page{c,n->drawAxon(c,context,name,plan,f,units,n,true,equipment)}
    page{c,n->
        val d=OverviewDraw(c);overviewHeader(d,name,context.getString(R.string.pdf_plan_views),context.getString(R.string.pdf_elevation_note),n)
        val ceiling=f.getValue(CEILING)
        if(ceiling.finish.isNotBlank()||ceiling.conflict){
            drawFlat(d,context,f.getValue(FLOOR),RectF(24f,82f,410f,548f),units,plan=plan,equipment=equipment)
            drawFlat(d,context,ceiling,RectF(432f,82f,818f,548f),units)
        }else drawFlat(d,context,f.getValue(FLOOR),RectF(24f,82f,818f,548f),units,plan=plan,equipment=equipment)
    }
    // Ordered wall elevations, four per page, never omit walls of L/U-shaped rooms.
    for(group in plan.vertices.indices.toList().chunked(4)){
        page{c,n->
            val d=OverviewDraw(c);overviewHeader(d,name,context.getString(R.string.pdf_elevations),context.getString(R.string.pdf_elevation_note),n)
            for((j,id) in group.withIndex()){
                val x=24f+(j%2)*408f;val y=83f+(j/2)*234f
                drawFlat(d,context,f.getValue(id),RectF(x,y,x+386f,y+224f),units,plan.openings.filter{it.edge==id},equipment=equipment,equipmentPlan=plan)
            }
        }
    }
    // Keep the compact combined elevations and add one large drawing per wall.
    // Reuse the same computed faces: no second material calculation or repeated tables.
    for(id in plan.vertices.indices){
        page{c,n->
            val d=OverviewDraw(c)
            overviewHeader(d,name,title(context,id),context.getString(R.string.pdf_elevation_note),n)
            drawFlat(d,context,f.getValue(id),RectF(24f,82f,818f,548f),units,plan.openings.filter{it.edge==id},equipment=equipment,equipmentPlan=plan,showDimensions=true)
        }
    }
    // A paginated equipment schedule preserves every dimension, including stale
    // wall attachments. Unattached objects are explicitly flagged, not rendered.
    for(group in equipment.chunked(13)){
        page{c,n->
            val d=OverviewDraw(c)
            overviewHeader(d,name,context.getString(R.string.eq_title),roomLengthUnit(units),n)
            val headers=listOf(R.string.eq_title,R.string.eq_width,R.string.eq_depth,R.string.eq_height,R.string.eq_bottom,R.string.eq_offset)
            val xs=listOf(24f,250f,340f,430f,520f,665f)
            val widths=listOf(220f,85f,85f,85f,140f,150f)
            headers.forEachIndexed{i,h->d.text(context.getString(h),xs[i],91f,10f,widths[i])}
            group.forEachIndexed{i,item->
                val y=112f+i*33f
                val edge=item.edge(plan)
                d.text(context.getString(equipmentLabel(item.kind)),xs[0],y,10f,widths[0])
                d.text(when{
                    item.footprint(plan)==null->context.getString(R.string.eq_invalid)
                    item.freeCenter!=null->context.getString(R.string.eq_free_mode)
                    else->context.getString(R.string.tile_wall,requireNotNull(edge)+1)
                },xs[0],y+12f,8f,widths[0])
                listOf(item.width,item.depth,item.height,item.bottom,item.offset).forEachIndexed{j,value->
                    d.text(if(j==4&&item.freeCenter!=null)"—" else roomLengthText(value,units),xs[j+1],y,10f,widths[j+1])
                }
                d.line(PointF(24f,y+17f),PointF(818f,y+17f))
            }
        }
    }

}

/** A separate technical PDF: one elevation per sheet at the requested physical
 * scale. Reuses the same saved finish engine and equipment geometry as the
 * ordinary project overview, without changing the existing export. */
internal fun writeTechnicalElevationsPdf(context:Context,uri:android.net.Uri,project:ProjectSnapshot,
    units:UnitSystem,paper:DrawingPaper,scale:DrawingScale){
    val rooms=project.rooms.mapNotNull{room->room.plan?.let{room to PlanCodec.decode(it)}}
    require(TechnicalPrint.elevationsFit(rooms.map{it.second},paper,scale))
    val factor=TechnicalPrint.pointsPerMicrometre(scale)
    val pw=paper.widthPt;val ph=paper.heightPt
    val doc=PdfDocument()
    try{
        for((room,plan) in rooms){
            if(Thread.currentThread().isInterrupted)throw InterruptedException()
            val f=faces(context,room,plan)
            val equipment=room.calculations.firstOrNull{it.kind==EquipmentCodec.KIND}?.payload?.let(EquipmentCodec::decode).orEmpty()
            for(edge in plan.vertices.indices){
                if(Thread.currentThread().isInterrupted)throw InterruptedException()
                val number=doc.pages.size+1
                val page=doc.startPage(PdfDocument.PageInfo.Builder(pw,ph,number).create())
                try{
                    val d=OverviewDraw(page.canvas)
                    d.c.drawColor(Color.WHITE)
                    d.text("RenovateIt — "+context.getString(R.string.pdf_elevations),24f,29f,17f,pw-48f)
                    d.text(project.project.name+" · "+room.room.name,24f,49f,13f,pw-48f)
                    d.text(paper.name+"   1:"+scale.denominator+"   ·   "+context.getString(R.string.technical_actual_size),24f,65f,10f,pw-48f)
                    drawFlat(d,context,f.getValue(edge),RectF(24f,80f,pw-24f,ph-45f),units,
                        plan.openings.filter{it.edge==edge},equipment=equipment,equipmentPlan=plan,
                        showDimensions=true,fixedScale=factor)
                    val x=24f;val end=x+(1000000*factor).toFloat();val y=ph-22f
                    d.line(PointF(x,y),PointF(end,y),Color.BLACK,1.3f)
                    d.line(PointF(x,y-4),PointF(x,y+4),Color.BLACK)
                    d.line(PointF(end,y-4),PointF(end,y+4),Color.BLACK)
                    d.text("1 m",(x+end)/2,y-7,9f,120f,true)
                    d.text(number.toString(),pw-52f,ph-19f,10f,40f)
                }finally{doc.finishPage(page)}
            }
        }
        requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).use{doc.writeTo(it)}
    }finally{doc.close()}
}
