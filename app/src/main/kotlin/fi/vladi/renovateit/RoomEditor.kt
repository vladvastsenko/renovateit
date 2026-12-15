package fi.vladi.renovateit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.roundToLong
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.database.ProjectRepository
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.settings.UnitSystem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import androidx.compose.ui.platform.LocalConfiguration

private fun factor(units: UnitSystem)=roomLengthFactor(units)
private fun readLength(value: String, units: UnitSystem)=roomLength(value,units)
private fun writeLength(value: Long, units: UnitSystem)=roomLengthText(value,units)

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun RoomEditor(repository: ProjectRepository, roomId: String, name: String, units: UnitSystem, onBusy: (Boolean) -> Unit, onTiles: () -> Unit, onFlooring: () -> Unit, onWallpaper: () -> Unit, onPaint: () -> Unit) {
    var plan by remember(roomId) { mutableStateOf<RoomPlan?>(null) }
    var equipment by remember(roomId){mutableStateOf<List<RoomEquipment>>(emptyList())}
    var equipmentOpen by remember(roomId){mutableStateOf(false)}
    var equipmentEditIndex by remember(roomId){mutableStateOf<Int?>(null)}
    var panelOpen by remember(roomId){mutableStateOf(false)}
    var loaded by remember(roomId) { mutableStateOf(false) }
    var failed by remember(roomId) { mutableStateOf(false) }
    var vertexMode by rememberSaveable(roomId) { mutableStateOf(false) }
    var toolGroup by rememberSaveable(roomId) { mutableIntStateOf(0) }
    var viewReset by remember(roomId) { mutableIntStateOf(0) }
    var heightOpen by remember(roomId) { mutableStateOf(false) }
    var snap by rememberSaveable(roomId) { mutableStateOf(true) }
    var busy by remember(roomId) { mutableStateOf(false) }
    var invalid by remember(roomId) { mutableStateOf(false) }
    var history by remember(roomId) { mutableStateOf(listOf<RoomPlan>()) }
    var future by remember(roomId) { mutableStateOf(listOf<RoomPlan>()) }
    val scope = rememberCoroutineScope()
    var addKind by rememberSaveable(roomId) { mutableIntStateOf(0) }
    var edit by rememberSaveable(roomId) { mutableStateOf(false) }
    var shape by rememberSaveable(roomId){mutableIntStateOf(0)}
    var vertices by rememberSaveable(roomId) { mutableStateOf("") }
    var height by rememberSaveable(roomId) { mutableStateOf("") }
    var obstacles by rememberSaveable(roomId) { mutableStateOf("") }
    var openings by rememberSaveable(roomId) { mutableStateOf("") }
    LaunchedEffect(roomId) {
        try { plan = repository.loadPlan(roomId); equipment=repository.loadEquipment(roomId); loaded = true }
        catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true }
    }
    DisposableEffect(roomId) { onDispose { onBusy(false) } }
    fun persist(next: RoomPlan, action: Int = 0) {
        if (busy) return
        busy = true; onBusy(true); invalid = false; failed = false
        scope.launch {
            try {
                try{withContext(Dispatchers.Default){RoomGeometry.metrics(next)}}catch(e:CancellationException){throw e}catch(_:Exception){invalid=true;return@launch}
                repository.savePlanRefreshingOpenings(roomId, plan, next)
                val old = plan
                when (action) {
                    -1 -> { history = history.dropLast(1); if(old != null) future = (future + old).takeLast(50) }
                    1 -> { future = future.dropLast(1); if(old != null) history = (history + old).takeLast(50) }
                    else -> { if(old != null) history = (history + old).takeLast(50); future = emptyList() }
                }
                plan = next; edit = false
            } catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true }
            finally { busy = false; onBusy(false) }
        }
    }
    fun editPlan(p: RoomPlan) {
        fun f(n: Long) = writeLength(n,units)
        vertices = p.vertices.joinToString("\n") { "${f(it.x)} ${f(it.y)}" }
        height = f(p.wallHeight)
        obstacles = p.obstacles.joinToString("\n") { "${f(it.x)} ${f(it.y)} ${f(it.width)} ${f(it.depth)}" }
        openings = p.openings.joinToString("\n") { "${it.edge+1} ${f(it.offset)} ${f(it.width)} ${f(it.sill)} ${f(it.height)} ${it.kind.name}" }
        invalid = false; edit = true
    }
    fun parse(): RoomPlan {
        fun lines(s: String) = s.lineSequence().filter { it.isNotBlank() }.map { it.trim().split(Regex("\\s+")) }.toList()
        fun n(s: String) = readLength(s,units)
        return RoomPlan(lines(vertices).map { require(it.size==2); Point(n(it[0]),n(it[1])) },n(height),
            lines(obstacles).map { require(it.size==4); Obstacle(n(it[0]),n(it[1]),n(it[2]),n(it[3])) },
            lines(openings).map { require(it.size==6); Opening(it[0].toInt()-1,n(it[1]),n(it[2]),n(it[3]),n(it[4]),OpeningKind.valueOf(it[5].uppercase(java.util.Locale.ROOT))) })
    }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Text(name, style = MaterialTheme.typography.titleLarge)
        if(failed) Text(stringResource(R.string.operation_failed), color=MaterialTheme.colorScheme.error)
        if(!loaded) { if(!failed) CircularProgressIndicator(); return@Column }
        val current = plan
        if(current != null) {
            val metrics = remember(current) { RoomGeometry.metrics(current) }
            val locale = LocalConfiguration.current.locales[0]
            val nf = remember(locale) { NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 3 } }
            val imperial = units == UnitSystem.IMPERIAL
            val areaFactor = if(imperial) 10.7639104167 else 1.0
            val areaUnit = if(imperial) "ft²" else "m²"
            Text(stringResource(R.string.floor_area)+": "+nf.format(metrics.netFloorM2*areaFactor)+" "+areaUnit+" · "+stringResource(R.string.wall_area)+": "+nf.format(metrics.netWallM2*areaFactor)+" "+areaUnit,style=MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                FilterChip(selected=!vertexMode,onClick={vertexMode=false},enabled=!busy,label={Text(stringResource(R.string.pan_mode))},modifier=Modifier.weight(1f))
                FilterChip(selected=vertexMode,onClick={vertexMode=true},enabled=!busy,label={Text(stringResource(R.string.vertex_mode))},modifier=Modifier.weight(1f))
                OutlinedButton(enabled=!busy,onClick={viewReset++}){Text("⌂")}
            }
            key(viewReset){
                PlanCanvas(current,units,vertexMode,snap,!busy,Modifier.weight(1f).fillMaxWidth(),equipment,{i->equipmentEditIndex=i;equipmentOpen=true}) { index, point ->
                    val updated = current.vertices.toMutableList()
                    updated[index] = point
                    persist(current.copy(vertices=updated.toList()))
                }
            }
            if(invalid && !edit) Text(stringResource(R.string.invalid_plan),color=MaterialTheme.colorScheme.error)
            if(vertexMode) Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                Checkbox(checked=snap,onCheckedChange={snap=it},enabled=!busy)
                Text(stringResource(R.string.snap_grid))
            }
        } else { Box(Modifier.weight(1f)) { Text(stringResource(R.string.no_plan)) } }
        if(current!=null){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                FilterChip(selected=toolGroup==0,onClick={toolGroup=0},label={Text(stringResource(R.string.room_editor))},modifier=Modifier.weight(1f))
                FilterChip(selected=toolGroup==1,onClick={toolGroup=1},label={Text(stringResource(R.string.eq_title))},modifier=Modifier.weight(1f))
                FilterChip(selected=toolGroup==2,onClick={toolGroup=2},label={Text(stringResource(R.string.repair_finishes))},modifier=Modifier.weight(1f))
            }
        }
        Column(Modifier.heightIn(max=if(compactWindow())72.dp else 150.dp).verticalScroll(rememberScrollState())){
            LayoutActions {
                if(current==null||toolGroup==0){
                    if(current!=null){
                        OpeningManager(current,units,!busy,0){persist(it)}
                        OutlinedButton(enabled=!busy,onClick={heightOpen=true}){Text(stringResource(R.string.wall_height))}
                        OutlinedButton(enabled=!busy,onClick={addKind=3}){Text(stringResource(R.string.room_add_obstacle))}
                    }
                    OutlinedButton(enabled=!busy,onClick={shape=1}){Text(stringResource(R.string.rectangle))}
                    OutlinedButton(enabled=!busy,onClick={shape=2}){Text(stringResource(R.string.l_shape))}
                    OutlinedButton(enabled=!busy,onClick={shape=3}){Text(stringResource(R.string.u_shape))}
                    if(current!=null){
                        TextButton(enabled=!busy,onClick={editPlan(current)}){Text(stringResource(R.string.edit_plan))}
                        TextButton(enabled=!busy&&history.isNotEmpty(),onClick={persist(history.last(),-1)}){Text(stringResource(R.string.undo))}
                        TextButton(enabled=!busy&&future.isNotEmpty(),onClick={persist(future.last(),1)}){Text(stringResource(R.string.redo))}
                    }
                }else if(toolGroup==1){
                    Button(enabled=!busy,onClick={equipmentEditIndex=null;equipmentOpen=true}){Text(stringResource(R.string.eq_add))}
                    Text(stringResource(R.string.eq_title)+" · "+equipment.size,modifier=Modifier.padding(8.dp))
                }else{
                    Button(enabled=!busy,onClick=onTiles){Text(stringResource(R.string.tiles))}
                    Button(enabled=!busy,onClick=onFlooring){Text(stringResource(R.string.flooring))}
                    Button(enabled=!busy,onClick=onWallpaper){Text(stringResource(R.string.wallpaper))}
                    Button(enabled=!busy,onClick=onPaint){Text(stringResource(R.string.paint))}
                    Button(enabled=!busy,onClick={panelOpen=true}){Text(stringResource(R.string.panel_title))}
                }
            }
        }
    }
    val currentPlan=plan
    if(heightOpen&&currentPlan!=null){
        var newHeight by remember(currentPlan){mutableStateOf(writeLength(currentPlan.wallHeight,units))}
        AlertDialog(onDismissRequest={heightOpen=false},title={Text(stringResource(R.string.wall_height))},text={
            DimensionField(newHeight,{newHeight=it},R.string.wall_height,units,2500,!busy,roomDimension=true)
        },confirmButton={TextButton(enabled=!busy&&dimensionValid(newHeight,units,roomDimension=true),onClick={
            val next=runCatching{currentPlan.copy(wallHeight=readLength(newHeight,units))}.getOrNull()
            if(next!=null){heightOpen=false;persist(next)}
        }){Text(stringResource(R.string.save))}},dismissButton={TextButton(onClick={heightOpen=false}){Text(stringResource(R.string.cancel))}})
    }
    if(panelOpen && currentPlan!=null)PanelDialog(repository,roomId,currentPlan,units,onBusy){panelOpen=false}
    if(equipmentOpen && currentPlan!=null)EquipmentEditor(currentPlan,equipment,units,busy,{equipmentOpen=false;equipmentEditIndex=null},initialIndex=equipmentEditIndex){next->
        if(!busy){busy=true;onBusy(true);failed=false
            scope.launch{
                try{repository.saveEquipment(roomId,next);equipment=next;equipmentOpen=false}
                catch(e:CancellationException){throw e}catch(_:Exception){failed=true;equipmentOpen=false}
                finally{busy=false;onBusy(false)}
            }
        }
    }
    if(addKind!=0 && currentPlan!=null) {
        AddRoomElement(currentPlan,units,addKind,{addKind=0}) { next -> addKind=0;persist(next) }
    }
    if(shape!=0)key(shape){RoomShapeDimensions(shape,units,{shape=0}){next->shape=0;if(currentPlan==null)persist(next)else editPlan(next)}}
    if(edit) {
        AlertDialog(onDismissRequest={if(!busy) edit=false},title={Text(stringResource(R.string.edit_plan))},
            text={
                Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.plan_format,roomLengthUnit(units)))
                    if(invalid) Text(stringResource(R.string.invalid_plan),color=MaterialTheme.colorScheme.error)
                    if(failed) Text(stringResource(R.string.operation_failed),color=MaterialTheme.colorScheme.error)
                    DimensionField(height,{height=it},R.string.wall_height,units,2500,!busy,roomDimension=true)
                    OutlinedTextField(vertices,{vertices=it},label={Text(stringResource(R.string.vertices))},supportingText=if(vertices.isBlank()){{Text(stringResource(R.string.dimension_enter,stringResource(R.string.vertices)))}}else null,minLines=3,enabled=!busy)
                    OutlinedTextField(obstacles,{obstacles=it},label={Text(stringResource(R.string.obstacles))},minLines=2,enabled=!busy)
                    OutlinedTextField(openings,{openings=it},label={Text(stringResource(R.string.openings))},minLines=2,enabled=!busy)
                }
            },
            confirmButton={TextButton(enabled=!busy&&dimensionValid(height,units,roomDimension=true)&&vertices.isNotBlank(),onClick={
                try { persist(parse()) } catch (_: Exception) { invalid=true }
            }) { Text(stringResource(R.string.save)) }},
            dismissButton={TextButton(enabled=!busy,onClick={edit=false}) { Text(stringResource(R.string.cancel)) }})
    }
}
private data class Viewport(val cx: Double,val cy: Double,val scale: Float,val center: Offset,val pan: Offset) {
    fun point(x: Double,y: Double)=Offset((x-cx).toFloat()*scale+center.x+pan.x,(y-cy).toFloat()*scale+center.y+pan.y)
    fun world(p: Offset,step: Long): Point {
        fun snapped(v: Double)=(v/step).roundToLong()*step
        return Point(snapped((p.x-center.x-pan.x)/scale+cx),snapped((p.y-center.y-pan.y)/scale+cy))
    }
}
private fun viewport(plan: RoomPlan,width: Float,height: Float,margin: Float,zoom: Float,pan: Offset): Viewport {
    val minX=plan.vertices.minOf { it.x }; val maxX=plan.vertices.maxOf { it.x }
    val minY=plan.vertices.minOf { it.y }; val maxY=plan.vertices.maxOf { it.y }
    val scale=minOf((width-margin).coerceAtLeast(1f)/(maxX-minX).toFloat(),
        (height-margin).coerceAtLeast(1f)/(maxY-minY).toFloat())*zoom
    return Viewport((minX+maxX)/2.0,(minY+maxY)/2.0,scale,Offset(width/2,height/2),pan)
}
@Composable private fun PlanCanvas(plan: RoomPlan, units: UnitSystem, vertexMode: Boolean, snap: Boolean, enabled: Boolean,
    modifier: Modifier, equipment:List<RoomEquipment>, onEquipment:(Int)->Unit, onMove: (Int, Point) -> Unit) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var active by remember(plan) { mutableIntStateOf(-1) }
    var preview by remember(plan) { mutableStateOf<Point?>(null) }
    val latestMove by rememberUpdatedState(onMove)
    val latestEquipment by rememberUpdatedState(equipment)
    val latestEquipmentTap by rememberUpdatedState(onEquipment)
    val outlineColor = MaterialTheme.colorScheme.primary
    val fillColor = MaterialTheme.colorScheme.surface
    val obstacleColor = MaterialTheme.colorScheme.tertiary
    val openingColor = MaterialTheme.colorScheme.primary
    val labelColor=MaterialTheme.colorScheme.onSurface
    val gestures=if(!enabled) Modifier else if(vertexMode) Modifier.pointerInput(plan,units,snap) {
        var finger=Offset.Zero
        var transform: Viewport?=null
        detectDragGestures(onDragStart={start ->
            val t=viewport(plan,size.width.toFloat(),size.height.toFloat(),48.dp.toPx(),zoom,pan)
            transform=t
            active=plan.vertices.indices.minByOrNull { (t.point(plan.vertices[it].x.toDouble(),plan.vertices[it].y.toDouble())-start).getDistance() } ?: -1
            if(active>=0) {
                val v=plan.vertices[active]
                finger=t.point(v.x.toDouble(),v.y.toDouble())
                if((finger-start).getDistance()>36.dp.toPx()) active=-1
            }
        },onDragCancel={active=-1;preview=null},onDragEnd={
            val i=active;val target=preview
            active=-1;preview=null
            if(i>=0 && target!=null && target!=plan.vertices[i]) latestMove(i,target)
        }) { change,delta ->
            if(active>=0) {
                change.consume();finger+=delta
                val step=if(!snap) 1L else if(units==UnitSystem.METRIC) 1000L else 1588L
                preview=runCatching { transform?.world(finger,step) }.getOrNull()
            }
        }
    } else Modifier.pointerInput(plan) {
        detectTapGestures{touch->
            val t=viewport(plan,size.width.toFloat(),size.height.toFloat(),48.dp.toPx(),zoom,pan)
            equipmentAtTouch(plan,latestEquipment,touch,12.dp.toPx()){v->t.point(v.x.toDouble(),v.y.toDouble())}?.let(latestEquipmentTap)
        }
    }.pointerInput(plan) {
        detectTransformGestures { centroid,delta,scale,_ ->
            val old=zoom;zoom=(zoom*scale).coerceIn(0.5f,12f)
            val center=Offset(size.width/2f,size.height/2f)
            pan=(pan+center-centroid)*(zoom/old)+centroid-center+delta
        }
    }
    Canvas(modifier.then(gestures)) {
        val t=viewport(plan,size.width,size.height,48.dp.toPx(),zoom,pan)
        fun p(x: Double,y: Double)=t.point(x,y)
        fun path(points: List<Point>)=Path().apply {
            points.forEachIndexed { i,v -> val a=p(v.x.toDouble(),v.y.toDouble()); if(i==0) moveTo(a.x,a.y) else lineTo(a.x,a.y) }; close()
        }
        val points=plan.vertices.mapIndexed { i,v -> if(i==active) preview ?: v else v }
        val boundary=path(points)
        drawPath(boundary,fillColor)
        drawPath(boundary,labelColor,style=Stroke(6.dp.toPx()))
        for(o in plan.obstacles) drawPath(path(o.vertices()),obstacleColor.copy(alpha=.65f))
        for(item in equipment){
            item.footprint(plan)?.let{drawPath(path(it),obstacleColor.copy(alpha=.12f))}
            for(stroke in EquipmentDrawing.plan(item,plan)){
                stroke.zipWithNext().forEach{(u,v)->drawLine(obstacleColor,p(u.u,u.v),p(v.u,v.v),1.5.dp.toPx())}
            }
        }
        for(o in plan.openings) {
            val a=plan.vertices[o.edge]; val b=plan.vertices[(o.edge+1)%plan.vertices.size]; val len=RoomGeometry.edgeLength(plan,o.edge)
            fun along(d: Long)=p(a.x+(b.x-a.x)*d.toDouble()/len,a.y+(b.y-a.y)*d.toDouble()/len)
            val from=along(o.offset);val to=along(o.offset+o.width)
            drawLine(fillColor,from,to,7.dp.toPx())
            if(o.kind==OpeningKind.WINDOW)drawLine(openingColor,from,to,3.dp.toPx())
            else drawLine(openingColor,from,to,1.dp.toPx())
        }
        val textPaint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color=labelColor.toArgb();textSize=12.dp.toPx();textAlign=android.graphics.Paint.Align.CENTER
        }
        for(i in points.indices) {
            val v=points[i];val b=points[(i+1)%points.size]
            val a=p(v.x.toDouble(),v.y.toDouble());val end=p(b.x.toDouble(),b.y.toDouble())
            if(vertexMode){drawCircle(outlineColor,7.dp.toPx(),a);drawCircle(fillColor,3.dp.toPx(),a)}
            val len=kotlin.math.hypot((b.x-v.x).toDouble(),(b.y-v.y).toDouble())
            val label="${i+1}: "+BigDecimal.valueOf(len/factor(units)).setScale(if(units==UnitSystem.METRIC) 1 else 2,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()+" "+roomLengthUnit(units)
            if((end-a).getDistance()>textPaint.measureText(label)+10.dp.toPx()) {
                val mid=(a+end)/2f
                drawContext.canvas.nativeCanvas.drawText(label,mid.x,mid.y-7.dp.toPx(),textPaint)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun AddRoomElement(plan:RoomPlan,units:UnitSystem,kind:Int,onDismiss:()->Unit,initialEdge:Int=0,editIndex:Int?=null,onAdd:(RoomPlan)->Unit) {
    val old=editIndex?.let{plan.openings.getOrNull(it)}
    var edge by rememberSaveable { mutableIntStateOf((old?.edge?:initialEdge).coerceIn(plan.vertices.indices)) }
    var a by rememberSaveable { mutableStateOf(old?.offset?.let{writeLength(it,units)}.orEmpty()) }
    var b by rememberSaveable { mutableStateOf(old?.width?.let{writeLength(it,units)}.orEmpty()) }
    var c by rememberSaveable { mutableStateOf(old?.sill?.let{writeLength(it,units)}.orEmpty()) }
    var d by rememberSaveable { mutableStateOf(old?.height?.let{writeLength(it,units)}.orEmpty()) }
    var invalid by remember { mutableStateOf(false) }
    val title=if(editIndex!=null)R.string.room_edit_opening else when(kind){1->R.string.room_add_door;2->R.string.room_add_window;else->R.string.room_add_obstacle}
    AlertDialog(onDismissRequest=onDismiss,title={Text(stringResource(title))},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.units)+": "+roomLengthUnit(units))
            if(invalid) Text(stringResource(R.string.invalid_plan),color=MaterialTheme.colorScheme.error)
            if(kind!=3){
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    for(i in plan.vertices.indices) FilterChip(selected=edge==i,onClick={edge=i},label={Text(stringResource(R.string.tile_wall,i+1))})
                }
                Text(stringResource(R.string.tile_wall,edge+1)+" · "+writeLength(RoomGeometry.edgeLength(plan,edge).toLong(),units)+" × "+writeLength(plan.wallHeight,units)+" "+roomLengthUnit(units),style=MaterialTheme.typography.bodySmall)
            }
            DimensionField(a,{a=it},if(kind==3)R.string.dimension_x else R.string.room_offset,units,if(kind==3)500 else 100,allowZero=true,allowNegative=kind==3,roomDimension=true)
            DimensionField(b,{b=it},if(kind==3)R.string.dimension_y else R.string.tile_surface_w,units,if(kind==3)500 else 900,allowZero=kind==3,allowNegative=kind==3,roomDimension=true)
            if(kind!=1) DimensionField(c,{c=it},if(kind==3)R.string.tile_surface_w else R.string.room_sill,units,if(kind==3)300 else 900,allowZero=kind!=3,roomDimension=true)
            DimensionField(d,{d=it},if(kind==3)R.string.paint_depth else R.string.tile_surface_h,units,if(kind==3)300 else if(kind==1)2100 else 1000,roomDimension=true)
        }
    },confirmButton={TextButton(enabled=dimensionValid(a,units,true,kind==3,roomDimension=true)&&dimensionValid(b,units,kind==3,kind==3,roomDimension=true)&&(kind==1||dimensionValid(c,units,kind!=3,roomDimension=true))&&dimensionValid(d,units,roomDimension=true),onClick={
        try {
            fun n(v:String)=readLength(v,units)
            val next=if(kind==3) plan.copy(obstacles=plan.obstacles+Obstacle(n(a),n(b),n(c),n(d))) else
                OpeningEdits.put(plan,editIndex,Opening(edge,n(a),n(b),if(kind==1) 0 else n(c),n(d),if(kind==1) OpeningKind.DOOR else OpeningKind.WINDOW))
            RoomGeometry.metrics(next);onAdd(next)
        } catch(_:Exception){invalid=true}
    }){Text(stringResource(R.string.save))}},dismissButton={TextButton(onClick=onDismiss){Text(stringResource(R.string.cancel))}})
}

/** A single entry point for doors/windows in both room screens. */
@Composable internal fun OpeningManager(plan:RoomPlan,units:UnitSystem,enabled:Boolean,initialEdge:Int,onChange:(RoomPlan)->Unit){
    var open by rememberSaveable{mutableStateOf(false)}
    var kind by rememberSaveable{mutableIntStateOf(0)}
    var editIndex by rememberSaveable{mutableIntStateOf(-1)}
    var deleteIndex by rememberSaveable{mutableIntStateOf(-1)}
    val unit=roomLengthUnit(units)
    fun closeEdit(){kind=0;editIndex=-1}
    OutlinedButton(enabled=enabled,onClick={open=true},modifier=Modifier.fillMaxWidth()){
        Text(stringResource(R.string.openings)+" · "+plan.openings.size)
    }
    if(open&&kind==0&&deleteIndex<0)AlertDialog(onDismissRequest={open=false},title={Text(stringResource(R.string.openings))},text={
        Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                Button(enabled=enabled&&plan.openings.size<128,onClick={editIndex=-1;kind=1},modifier=Modifier.weight(1f)){Text(stringResource(R.string.room_add_door))}
                Button(enabled=enabled&&plan.openings.size<128,onClick={editIndex=-1;kind=2},modifier=Modifier.weight(1f)){Text(stringResource(R.string.room_add_window))}
            }
            if(plan.openings.isEmpty())Text(stringResource(R.string.room_no_openings))
            for((i,o) in plan.openings.withIndex()){
                OutlinedCard(Modifier.fillMaxWidth()){
                    Column(Modifier.padding(8.dp)){
                        Text(stringResource(if(o.kind==OpeningKind.DOOR)R.string.room_door else R.string.room_window)+" "+(i+1)+" · "+stringResource(R.string.tile_wall,o.edge+1),style=MaterialTheme.typography.titleMedium)
                        Text(writeLength(o.width,units)+" × "+writeLength(o.height,units)+" "+unit)
                        Text(stringResource(R.string.room_offset)+": "+writeLength(o.offset,units)+" "+unit)
                        if(o.kind==OpeningKind.WINDOW)Text(stringResource(R.string.room_sill)+": "+writeLength(o.sill,units)+" "+unit)
                        Row{
                            TextButton(enabled=enabled,onClick={editIndex=i;kind=if(o.kind==OpeningKind.DOOR)1 else 2}){Text(stringResource(R.string.room_edit_opening))}
                            TextButton(enabled=enabled,onClick={deleteIndex=i}){Text(stringResource(R.string.delete))}
                        }
                    }
                }
            }
        }
    },confirmButton={TextButton(onClick={open=false}){Text(stringResource(R.string.back))}})
    if(open&&kind!=0)key(kind,editIndex){
        AddRoomElement(plan,units,kind,{closeEdit()},initialEdge=initialEdge,editIndex=editIndex.takeIf{it>=0}){next->
            closeEdit();onChange(next)
        }
    }
    if(open&&deleteIndex>=0){
        val o=plan.openings.getOrNull(deleteIndex)
        if(o!=null)AlertDialog(onDismissRequest={deleteIndex=-1},title={Text(stringResource(R.string.delete))},text={
            Text(stringResource(if(o.kind==OpeningKind.DOOR)R.string.room_door else R.string.room_window)+" "+(deleteIndex+1)+" · "+stringResource(R.string.tile_wall,o.edge+1))
        },confirmButton={TextButton(enabled=enabled,onClick={
            val next=OpeningEdits.remove(plan,deleteIndex);deleteIndex=-1;onChange(next)
        }){Text(stringResource(R.string.delete))}},dismissButton={TextButton(onClick={deleteIndex=-1}){Text(stringResource(R.string.cancel))}})
        else LaunchedEffect(deleteIndex){deleteIndex=-1}
    }
}
