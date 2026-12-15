package fi.vladi.renovateit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.settings.UnitSystem
import kotlin.math.roundToLong

internal fun equipmentLabel(kind:EquipmentKind):Int=when(kind){
    EquipmentKind.VANITY->R.string.eq_vanity
    EquipmentKind.TOILET->R.string.eq_toilet
    EquipmentKind.SHOWER->R.string.eq_shower
    EquipmentKind.WASHER->R.string.eq_washer
    EquipmentKind.DRYER->R.string.eq_dryer
    EquipmentKind.CABINET->R.string.eq_cabinet
    EquipmentKind.MIRROR->R.string.eq_mirror
    EquipmentKind.RADIATOR->R.string.eq_radiator
    EquipmentKind.SAUNA_BENCH->R.string.eq_bench
    EquipmentKind.SAUNA_HEATER->R.string.eq_heater
    EquipmentKind.SOCKET->R.string.eq_socket
    EquipmentKind.SWITCH->R.string.eq_switch
    EquipmentKind.CUSTOM->R.string.eq_custom
    EquipmentKind.SOFA->R.string.eq_sofa
    EquipmentKind.ARMCHAIR->R.string.eq_armchair
    EquipmentKind.BED->R.string.eq_bed
    EquipmentKind.TABLE->R.string.eq_table
    EquipmentKind.CHAIR->R.string.eq_chair
    EquipmentKind.DESK->R.string.eq_desk
    EquipmentKind.FRIDGE->R.string.eq_fridge
    EquipmentKind.STOVE->R.string.eq_stove
    EquipmentKind.DISHWASHER->R.string.eq_dishwasher
    EquipmentKind.BATHTUB->R.string.eq_bathtub
    EquipmentKind.WARDROBE->R.string.eq_wardrobe
}

private val equipmentCategories=listOf(
    R.string.eq_cat_bath to listOf(EquipmentKind.VANITY,EquipmentKind.TOILET,EquipmentKind.SHOWER,EquipmentKind.BATHTUB,EquipmentKind.MIRROR),
    R.string.eq_cat_kitchen to listOf(EquipmentKind.FRIDGE,EquipmentKind.STOVE,EquipmentKind.DISHWASHER,EquipmentKind.TABLE,EquipmentKind.CHAIR,EquipmentKind.CABINET),
    R.string.eq_cat_living to listOf(EquipmentKind.SOFA,EquipmentKind.ARMCHAIR,EquipmentKind.TABLE,EquipmentKind.CHAIR,EquipmentKind.DESK),
    R.string.eq_cat_bed to listOf(EquipmentKind.BED,EquipmentKind.WARDROBE,EquipmentKind.DESK),
    R.string.eq_cat_utility to listOf(EquipmentKind.WASHER,EquipmentKind.DRYER,EquipmentKind.SAUNA_BENCH,EquipmentKind.SAUNA_HEATER),
    R.string.eq_cat_other to listOf(EquipmentKind.RADIATOR,EquipmentKind.SOCKET,EquipmentKind.SWITCH,EquipmentKind.CUSTOM)
)
private val freestandingFurniture=setOf(EquipmentKind.SOFA,EquipmentKind.ARMCHAIR,EquipmentKind.BED,EquipmentKind.TABLE,EquipmentKind.CHAIR,EquipmentKind.DESK)

@Composable internal fun EquipmentEditor(plan:RoomPlan,items:List<RoomEquipment>,units:UnitSystem,
    busy:Boolean,close:()->Unit,initialIndex:Int?=null,save:(List<RoomEquipment>)->Unit){
    var category by remember{mutableStateOf<Int?>(null)}
    var editing by remember{mutableStateOf<Int?>(null)}
    var adding by remember{mutableStateOf(false)}
    var kind by remember{mutableStateOf(EquipmentKind.VANITY)}
    var wall by remember{mutableIntStateOf(0)}
    var width by remember{mutableStateOf("")}
    var depth by remember{mutableStateOf("")}
    var height by remember{mutableStateOf("")}
    var bottom by remember{mutableStateOf("")}
    var offset by remember{mutableStateOf("")}
    var deleting by remember{mutableStateOf<Int?>(null)}
    var elevation by remember{mutableStateOf(false)}
    var free by remember{mutableStateOf(false)}
    var center by remember{mutableStateOf(Point(0,0))}
    var turns by remember{mutableIntStateOf(0)}
    fun fmt(v:Long)=roomLengthText(v,units)
    fun start(k:EquipmentKind,i:Int?=null){
        val item=i?.let(items::get)
        editing=i;kind=k;wall=item?.edge(plan)?:0
        width=fmt(item?.width?:k.widthMm*1000);depth=fmt(item?.depth?:k.depthMm*1000)
        height=fmt(item?.height?:k.heightMm*1000);bottom=fmt(item?.bottom?:k.bottomMm*1000)
        offset=fmt(item?.offset?:0);elevation=false;adding=true
        free=if(item!=null)item.freeCenter!=null else k in freestandingFurniture;turns=item?.quarterTurns?:0
        center=item?.freeCenter?:item?.footprint(plan)?.let{p->Point((p[0].x+p[2].x)/2,(p[0].y+p[2].y)/2)}
            ?:Point((plan.vertices.minOf{it.x}+plan.vertices.maxOf{it.x})/2,(plan.vertices.minOf{it.y}+plan.vertices.maxOf{it.y})/2)
    }
    val scroll=rememberScrollState()
    LaunchedEffect(initialIndex){initialIndex?.let{ i->items.getOrNull(i)?.let{start(it.kind,i)} }}
    LaunchedEffect(adding){scroll.scrollTo(0)}
    val draft=if(adding)runCatching{
        if(free)RoomEquipment.free(kind,center,turns,roomLength(width,units),roomLength(depth,units),
            roomLength(height,units),roomLength(bottom,units))
        else RoomEquipment.onWall(plan,wall,kind,roomLength(offset,units),roomLength(width,units),roomLength(depth,units),
            roomLength(height,units),roomLength(bottom,units))
    }.getOrNull() else null
    val valid=draft?.footprint(plan)!=null
    AlertDialog(onDismissRequest={if(!busy)close()},title={Text(stringResource(R.string.eq_title))},
        text={
            Column(Modifier.heightIn(max=if(compactWindow())230.dp else 520.dp).verticalScroll(scroll),
                verticalArrangement=Arrangement.spacedBy(6.dp)){
                if(!adding){
                    EquipmentPlanPreview(plan,items,null,!busy,select={i->items.getOrNull(i)?.let{start(it.kind,i)}}){_,_->}
                    for((i,item) in items.withIndex()){
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                            TextButton(enabled=!busy,onClick={start(item.kind,i)},modifier=Modifier.weight(1f)){
                                Text("✎  "+(i+1)+". "+stringResource(equipmentLabel(item.kind))+
                                    if(item.footprint(plan)==null)" — "+stringResource(R.string.eq_invalid) else "")
                            }
                            TextButton(enabled=!busy,onClick={deleting=i}){Text(stringResource(R.string.delete))}
                        }
                    }
                    Text(stringResource(R.string.eq_layout_note),style=MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.eq_add),style=MaterialTheme.typography.titleMedium)
                    equipmentCategories.forEach{(label,kinds)->
                        OutlinedButton(enabled=!busy,onClick={category=if(category==label)null else label},modifier=Modifier.fillMaxWidth()){
                            Text(stringResource(label)+if(category==label)"  −" else "  +")
                        }
                        if(category==label)kinds.forEach{k->
                            OutlinedButton(enabled=!busy&&items.size<128,onClick={start(k)},modifier=Modifier.fillMaxWidth().padding(start=12.dp)){
                                Text(stringResource(equipmentLabel(k)))
                            }
                        }
                    }
                }else{
                    Text(stringResource(equipmentLabel(kind)),style=MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        FilterChip(selected=!free,onClick={free=false},label={Text(stringResource(R.string.eq_wall_mode))})
                        FilterChip(selected=free,onClick={
                            draft?.footprint(plan)?.let{p->center=Point((p[0].x+p[2].x)/2,(p[0].y+p[2].y)/2)}
                            free=true;elevation=false
                        },label={Text(stringResource(R.string.eq_free_mode))})
                    }
                    if(!free)Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        FilterChip(selected=!elevation,onClick={elevation=false},label={Text(stringResource(R.string.pdf_plan_views))})
                        FilterChip(selected=elevation,onClick={elevation=true},label={Text(stringResource(R.string.pdf_elevations))})
                    }
                    val others=items.filterIndexed{i,_->i!=editing}
                    if(!elevation){
                        Text(stringResource(if(free)R.string.eq_touch_free else R.string.eq_touch_wall))
                        EquipmentPlanPreview(plan,others,draft,!busy,if(free)({p:Point->center=p})else null){edge,distance->wall=edge;offset=fmt(distance)}
                        if(free)OutlinedButton(enabled=!busy,onClick={turns=(turns+1)%4}){
                            Text(stringResource(R.string.eq_rotate)+" · "+(turns*90)+"°")
                        }
                    }else{
                        EquipmentElevationPreview(plan,wall,others,draft,!busy){distance,fromFloor->
                            offset=fmt(distance);bottom=fmt(fromFloor)
                        }
                    }
                    if(!free)Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        OutlinedButton(enabled=!busy,onClick={wall=(wall+plan.vertices.size-1)%plan.vertices.size;offset=fmt(0)}){Text("‹")}
                        Text(stringResource(R.string.tile_wall,wall+1),modifier=Modifier.weight(1f).padding(top=12.dp))
                        OutlinedButton(enabled=!busy,onClick={wall=(wall+1)%plan.vertices.size;offset=fmt(0)}){Text("›")}
                    }
                    if(!free)DimensionField(offset,{offset=it},R.string.eq_offset,units,350,!busy,allowZero=true,roomDimension=true)
                    DimensionField(width,{width=it},R.string.eq_width,units,800,!busy,roomDimension=true)
                    DimensionField(depth,{depth=it},R.string.eq_depth,units,450,!busy,roomDimension=true)
                    DimensionField(height,{height=it},R.string.eq_height,units,600,!busy,roomDimension=true)
                    DimensionField(bottom,{bottom=it},R.string.eq_bottom,units,250,!busy,allowZero=true,roomDimension=true)
                    if(!valid)Text(stringResource(if(free)R.string.eq_free_invalid else R.string.eq_invalid),color=MaterialTheme.colorScheme.error)
                }
            }
        },confirmButton={
            if(adding)TextButton(enabled=valid&&!busy,onClick={
                val item=requireNotNull(draft);val updated=items.toMutableList()
                val i=editing;if(i==null)updated.add(item)else updated[i]=item
                save(updated)
            }){Text(stringResource(R.string.save))}
            else TextButton(enabled=!busy,onClick=close){Text(stringResource(R.string.cancel))}
        },dismissButton={if(adding)TextButton(enabled=!busy,onClick={adding=false}){Text(stringResource(R.string.cancel))}})
    deleting?.let{i->
        AlertDialog(onDismissRequest={deleting=null},title={Text(stringResource(R.string.delete_confirm))},
            confirmButton={TextButton(enabled=!busy,onClick={deleting=null;save(items.filterIndexed{j,_->j!=i})}){Text(stringResource(R.string.delete))}},
            dismissButton={TextButton(onClick={deleting=null}){Text(stringResource(R.string.cancel))}})
    }
}

/** Hit-test the actual rotated footprint in screen space, independent of zoom.
 * Prefer an exact hit, then the nearest edge within the touch tolerance. */
internal fun equipmentAtTouch(plan:RoomPlan,items:List<RoomEquipment>,touch:Offset,
    tolerance:Float,project:(Point)->Offset):Int?{
    var nearest:Int?=null
    var best=tolerance
    for(i in items.indices.reversed()){
        val corners=items[i].footprint(plan)?.map(project)?:continue
        if(corners.size<3)continue
        var inside=false
        var edgeDistance=Float.POSITIVE_INFINITY
        for(j in corners.indices){
            val a=corners[j];val b=corners[(j+1)%corners.size]
            if((a.y>touch.y)!=(b.y>touch.y) &&
                touch.x<(b.x-a.x)*(touch.y-a.y)/(b.y-a.y)+a.x)inside=!inside
            val v=b-a
            val lengthSquared=v.x*v.x+v.y*v.y
            val ratio=if(lengthSquared>0f)(((touch.x-a.x)*v.x+(touch.y-a.y)*v.y)/lengthSquared).coerceIn(0f,1f)else 0f
            edgeDistance=minOf(edgeDistance,(touch-(a+v*ratio)).getDistance())
        }
        if(inside || edgeDistance<0.01f)return i
        if(edgeDistance<best){best=edgeDistance;nearest=i}
    }
    return nearest
}

private data class EqViewport(val left:Double,val top:Double,val scale:Double,val origin:Offset){
    fun p(v:Point)=origin+Offset(((v.x-left)*scale).toFloat(),((v.y-top)*scale).toFloat())
}
private fun eqViewport(plan:RoomPlan,w:Float,h:Float,pad:Float):EqViewport{
    val x=plan.vertices.minOf{it.x}.toDouble();val y=plan.vertices.minOf{it.y}.toDouble()
    val width=plan.vertices.maxOf{it.x}-x;val height=plan.vertices.maxOf{it.y}-y
    val scale=minOf((w-pad).coerceAtLeast(1f)/width,(h-pad).coerceAtLeast(1f)/height)
    return EqViewport(x,y,scale,Offset(((w-width*scale)/2).toFloat(),((h-height*scale)/2).toFloat()))
}

@Composable private fun EquipmentPlanPreview(plan:RoomPlan,items:List<RoomEquipment>,draft:RoomEquipment?,
    enabled:Boolean,freeMove:((Point)->Unit)?=null,select:((Int)->Unit)?=null,move:(Int,Long)->Unit){
    val latestMove by rememberUpdatedState(move)
    val latestFreeMove by rememberUpdatedState(freeMove)
    val latestSelect by rememberUpdatedState(select)
    val latestItems by rememberUpdatedState(items)
    val width by rememberUpdatedState(draft?.width?:0)
    val primary=MaterialTheme.colorScheme.primary;val fill=MaterialTheme.colorScheme.surfaceVariant
    val onSurface=MaterialTheme.colorScheme.onSurface;val accent=MaterialTheme.colorScheme.tertiary
    val labels=EquipmentKind.entries.associateWith{stringResource(equipmentLabel(it))}
    fun target(t:EqViewport,touch:Offset){
        latestFreeMove?.let{callback->
            runCatching{Point((t.left+(touch.x-t.origin.x)/t.scale).roundToLong(),
                (t.top+(touch.y-t.origin.y)/t.scale).roundToLong())}.getOrNull()?.let(callback)
            return
        }
        var best=Float.POSITIVE_INFINITY;var edge=0;var along=0L
        for(i in plan.vertices.indices){
            val a=t.p(plan.vertices[i]);val b=t.p(plan.vertices[(i+1)%plan.vertices.size]);val v=b-a
            val length=v.getDistance()
            if(length<=0)continue
            val ratio=(((touch.x-a.x)*v.x+(touch.y-a.y)*v.y)/(length*length)).coerceIn(0f,1f)
            val distance=(touch-(a+v*ratio)).getDistance()
            if(distance<best){
                best=distance;edge=i
                val wallLength=RoomGeometry.edgeLength(plan,i)
                along=(ratio*wallLength-width/2.0).roundToLong().coerceIn(0L,(wallLength-width).toLong().coerceAtLeast(0))
            }
        }
        latestMove(edge,along)
    }
    val gestures=if(!enabled)Modifier else if(select!=null)Modifier.pointerInput(plan){
        detectTapGestures{p->
            val t=eqViewport(plan,size.width.toFloat(),size.height.toFloat(),32.dp.toPx())
            equipmentAtTouch(plan,latestItems,p,12.dp.toPx(),t::p)?.let{latestSelect?.invoke(it)}
        }
    }else Modifier.pointerInput(plan){
        detectTapGestures{p->target(eqViewport(plan,size.width.toFloat(),size.height.toFloat(),32.dp.toPx()),p)}
    }.pointerInput(plan){
        detectDragGestures{change,_->
            change.consume()
            target(eqViewport(plan,size.width.toFloat(),size.height.toFloat(),32.dp.toPx()),change.position)
        }
    }
    Canvas(Modifier.fillMaxWidth().height(170.dp).then(gestures)){
        val t=eqViewport(plan,size.width,size.height,32.dp.toPx())
        fun path(points:List<Point>)=Path().apply{
            points.forEachIndexed{i,v->val p=t.p(v);if(i==0)moveTo(p.x,p.y)else lineTo(p.x,p.y)};close()
        }
        drawPath(path(plan.vertices),fill);drawPath(path(plan.vertices),primary,style=Stroke(2.dp.toPx()))
        for(o in plan.openings){
            val a=t.p(plan.vertices[o.edge]);val b=t.p(plan.vertices[(o.edge+1)%plan.vertices.size])
            val l=RoomGeometry.edgeLength(plan,o.edge)
            drawLine(onSurface,a+(b-a)*(o.offset/l).toFloat(),a+(b-a)*((o.offset+o.width)/l).toFloat(),4.dp.toPx())
        }
        val textPaint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{
            color=onSurface.toArgb();textSize=10.dp.toPx();textAlign=android.graphics.Paint.Align.CENTER
        }
        for((i,v) in plan.vertices.withIndex()){
            val mid=(t.p(v)+t.p(plan.vertices[(i+1)%plan.vertices.size]))/2f
            drawContext.canvas.nativeCanvas.drawText((i+1).toString(),mid.x,mid.y-4.dp.toPx(),textPaint)
        }
        for(item in items+listOfNotNull(draft)){
            val points=item.footprint(plan)?:continue
            val c=if(item===draft)primary else accent
            drawPath(path(points),c.copy(alpha=.12f))
            for(stroke in EquipmentDrawing.plan(item,plan))stroke.zipWithNext().forEach{(u,v)->
                drawLine(c,t.origin+Offset(((u.u-t.left)*t.scale).toFloat(),((u.v-t.top)*t.scale).toFloat()),
                    t.origin+Offset(((v.u-t.left)*t.scale).toFloat(),((v.v-t.top)*t.scale).toFloat()),1.5.dp.toPx())
            }
            val mid=(t.p(points[0])+t.p(points[2]))/2f
            val label=labels.getValue(item.kind)
            if((t.p(points[0])-t.p(points[1])).getDistance()>=textPaint.measureText(label))
                drawContext.canvas.nativeCanvas.drawText(label,mid.x,mid.y,textPaint)
        }
    }
}

/** Touch the desired center of the fixture on the wall; its physical dimensions
 * stay unchanged. Values are clamped at floor, ceiling and wall ends. */
@Composable private fun EquipmentElevationPreview(plan:RoomPlan,edge:Int,items:List<RoomEquipment>,
    draft:RoomEquipment?,enabled:Boolean,move:(Long,Long)->Unit){
    val latestMove by rememberUpdatedState(move)
    val latestDraft by rememberUpdatedState(draft)
    val length=RoomGeometry.edgeLength(plan,edge)
    val height=plan.wallHeight.toDouble()
    val color=MaterialTheme.colorScheme.onSurface
    val accent=MaterialTheme.colorScheme.primary
    val bg=MaterialTheme.colorScheme.surfaceVariant
    fun viewport(w:Float,h:Float,pad:Float):Triple<Double,Float,Float>{
        val scale=minOf((w-pad).coerceAtLeast(1f)/length,(h-pad).coerceAtLeast(1f)/height)
        return Triple(scale,((w-length*scale)/2).toFloat(),((h-height*scale)/2).toFloat())
    }
    fun target(touch:Offset,w:Float,h:Float,pad:Float){
        val item=latestDraft?:return
        val (s,x,y)=viewport(w,h,pad)
        val off=((touch.x-x)/s-item.width/2.0).roundToLong().coerceIn(0L,(length-item.width).toLong().coerceAtLeast(0))
        val bottom=(height-(touch.y-y)/s-item.height/2.0).roundToLong().coerceIn(0L,(plan.wallHeight-item.height).coerceAtLeast(0))
        latestMove(off,bottom)
    }
    val gestures=if(!enabled)Modifier else Modifier.pointerInput(plan,edge){
        detectTapGestures{p->target(p,size.width.toFloat(),size.height.toFloat(),32.dp.toPx())}
    }.pointerInput(plan,edge){
        detectDragGestures{change,_->change.consume();target(change.position,size.width.toFloat(),size.height.toFloat(),32.dp.toPx())}
    }
    Canvas(Modifier.fillMaxWidth().height(170.dp).then(gestures)){
        val (s,x,y)=viewport(size.width,size.height,32.dp.toPx())
        fun p(u:Double,v:Double)=Offset(x+(u*s).toFloat(),y+(v*s).toFloat())
        val dimensions=androidx.compose.ui.geometry.Size((length*s).toFloat(),(height*s).toFloat())
        drawRect(bg,Offset(x,y),dimensions)
        drawRect(color,Offset(x,y),dimensions,style=Stroke(1.dp.toPx()))
        for(o in plan.openings.filter{it.edge==edge}){
            val pos=p(o.offset.toDouble(),height-o.sill-o.height)
            val bounds=androidx.compose.ui.geometry.Size((o.width*s).toFloat(),(o.height*s).toFloat())
            drawRect(color,pos,bounds,style=Stroke(1.dp.toPx()))
        }
        for(item in items+listOfNotNull(draft)){
            for(stroke in EquipmentDrawing.elevation(item,plan,edge)){
                stroke.zipWithNext().forEach{(u,v)->drawLine(if(item===draft)accent else color,p(u.u,u.v),p(v.u,v.v),1.5.dp.toPx())}
            }
        }
    }
}
