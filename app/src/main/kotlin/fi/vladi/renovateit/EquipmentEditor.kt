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
}

@Composable internal fun EquipmentEditor(plan:RoomPlan,items:List<RoomEquipment>,units:UnitSystem,
    busy:Boolean,close:()->Unit,save:(List<RoomEquipment>)->Unit){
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
    fun fmt(v:Long)=roomLengthText(v,units)
    fun start(k:EquipmentKind,i:Int?=null){
        val item=i?.let(items::get)
        editing=i;kind=k;wall=item?.edge(plan)?:0
        width=fmt(item?.width?:k.widthMm*1000);depth=fmt(item?.depth?:k.depthMm*1000)
        height=fmt(item?.height?:k.heightMm*1000);bottom=fmt(item?.bottom?:k.bottomMm*1000)
        offset=fmt(item?.offset?:0);adding=true
    }
    val draft=if(adding)runCatching{
        RoomEquipment.onWall(plan,wall,kind,roomLength(offset,units),roomLength(width,units),roomLength(depth,units),
            roomLength(height,units),roomLength(bottom,units))
    }.getOrNull() else null
    val valid=draft?.footprint(plan)!=null
    AlertDialog(onDismissRequest={if(!busy)close()},title={Text(stringResource(R.string.eq_title))},
        text={
            Column(Modifier.heightIn(max=if(compactWindow())230.dp else 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement=Arrangement.spacedBy(6.dp)){
                if(!adding){
                    EquipmentPlanPreview(plan,items,null,false){_,_->}
                    for((i,item) in items.withIndex()){
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                            TextButton(enabled=!busy,onClick={start(item.kind,i)},modifier=Modifier.weight(1f)){
                                Text(stringResource(equipmentLabel(item.kind))+
                                    if(item.footprint(plan)==null)" — "+stringResource(R.string.eq_reattach) else "")
                            }
                            TextButton(enabled=!busy,onClick={deleting=i}){Text(stringResource(R.string.delete))}
                        }
                    }
                    Text(stringResource(R.string.eq_add))
                    EquipmentKind.entries.forEach{k->
                        OutlinedButton(enabled=!busy&&items.size<128,onClick={start(k)},modifier=Modifier.fillMaxWidth()){
                            Text(stringResource(equipmentLabel(k)))
                        }
                    }
                }else{
                    Text(stringResource(equipmentLabel(kind)),style=MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.eq_touch_wall))
                    EquipmentPlanPreview(plan,items.filterIndexed{i,_->i!=editing},draft,!busy){edge,distance->
                        wall=edge;offset=fmt(distance)
                    }
                    Text(stringResource(R.string.tile_wall,wall+1))
                    DimensionField(offset,{offset=it},R.string.eq_offset,units,350,!busy,allowZero=true,roomDimension=true)
                    DimensionField(width,{width=it},R.string.eq_width,units,800,!busy,roomDimension=true)
                    DimensionField(depth,{depth=it},R.string.eq_depth,units,450,!busy,roomDimension=true)
                    DimensionField(height,{height=it},R.string.eq_height,units,600,!busy,roomDimension=true)
                    DimensionField(bottom,{bottom=it},R.string.eq_bottom,units,250,!busy,allowZero=true,roomDimension=true)
                    if(!valid)Text(stringResource(R.string.eq_invalid),color=MaterialTheme.colorScheme.error)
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
    enabled:Boolean,move:(Int,Long)->Unit){
    val latestMove by rememberUpdatedState(move)
    val width by rememberUpdatedState(draft?.width?:0)
    val primary=MaterialTheme.colorScheme.primary;val fill=MaterialTheme.colorScheme.surfaceVariant
    val onSurface=MaterialTheme.colorScheme.onSurface;val accent=MaterialTheme.colorScheme.tertiary
    val labels=EquipmentKind.entries.associateWith{stringResource(equipmentLabel(it))}
    fun target(t:EqViewport,touch:Offset){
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
    val gestures=if(!enabled)Modifier else Modifier.pointerInput(plan){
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
            drawPath(path(points),c.copy(alpha=.30f));drawPath(path(points),c,style=Stroke(1.5.dp.toPx()))
            val mid=(t.p(points[0])+t.p(points[2]))/2f
            val label=labels.getValue(item.kind)
            if((t.p(points[0])-t.p(points[1])).getDistance()>=textPaint.measureText(label))
                drawContext.canvas.nativeCanvas.drawText(label,mid.x,mid.y,textPaint)
        }
    }
}
