package fi.vladi.renovateit

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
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
import fi.vladi.renovateit.database.ProjectRepository
import fi.vladi.renovateit.database.ProjectSnapshot
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.settings.UnitSystem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

internal data class CombinedEntry(val name:String,val room:PositionedRoom,val equipment:List<RoomEquipment>)
internal fun combinedEntries(project:ProjectSnapshot,includeUnplaced:Boolean):List<CombinedEntry>{
    val result=mutableListOf<CombinedEntry>()
    var next=0L
    for(r in project.rooms){
        val plan=r.plan?.let(PlanCodec::decode)?:continue
        val saved=r.calculations.firstOrNull{it.kind==RoomPositionCodec.KIND}?.payload?.let(RoomPositionCodec::decode)
        if(saved==null&&!includeUnplaced)continue
        val pos=saved?:RoomPosition(next,0)
        val room=PositionedRoom(r.room.id,plan,pos)
        val eq=r.calculations.firstOrNull{it.kind==EquipmentCodec.KIND}?.payload?.let(EquipmentCodec::decode).orEmpty()
        result.add(CombinedEntry(r.room.name,room,eq))
        next=maxOf(next,pos.left+room.width+100000).coerceAtMost(MAX_COORD)
    }
    return result
}

@Composable internal fun CombinedPlanDialog(repository:ProjectRepository,id:String,units:UnitSystem,close:()->Unit){
    var entries by remember(id){mutableStateOf<List<CombinedEntry>>(emptyList())}
    var loaded by remember(id){mutableStateOf(false)}
    var failed by remember(id){mutableStateOf(false)}
    var busy by remember(id){mutableStateOf(false)}
    var selected by remember(id){mutableStateOf<String?>(null)}
    var anchor by remember(id){mutableStateOf<String?>(null)}
    var gap by remember(id){mutableStateOf(roomLengthText(100000,units))}
    var alignDoors by remember(id){mutableStateOf(false)}
    var doorFailed by remember(id){mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val context=LocalContext.current
    var projectName by remember(id){mutableStateOf("")}
    var sourceProject by remember(id){mutableStateOf<ProjectSnapshot?>(null)}
    var exportWalls by remember(id){mutableStateOf(false)}
    var paper by remember(id){mutableStateOf(DrawingPaper.A4)}
    var printScale by remember(id){mutableStateOf(DrawingScale.S25)}
    var exportOptions by remember(id){mutableStateOf(false)}
    data class PendingPrint(val name:String,val entries:List<CombinedEntry>,val paper:DrawingPaper,val scale:DrawingScale,val walls:ProjectSnapshot?)
    var pending by remember(id){mutableStateOf<PendingPrint?>(null)}
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")){uri->
        val request=pending;pending=null
        if(uri!=null&&request!=null){
            busy=true;scope.launch{
                try{runInterruptible(Dispatchers.IO){
                    val walls=request.walls
                    if(walls!=null)writeTechnicalElevationsPdf(context,uri,walls,units,request.paper,request.scale)
                    else writeTechnicalCombinedPdf(context,uri,request.name,request.entries,request.paper,request.scale)
                };exportOptions=false}
                catch(e:CancellationException){throw e}catch(_:Exception){failed=true;exportOptions=false}finally{busy=false}
            }
        }
    }
    LaunchedEffect(id){
        try{
            val snapshot=repository.snapshot(id)
            sourceProject=snapshot
            projectName=snapshot.project.name
            entries=combinedEntries(snapshot,true)
            selected=entries.firstOrNull()?.room?.id
            anchor=entries.getOrNull(1)?.room?.id
            loaded=true
        }catch(e:CancellationException){throw e}catch(_:Exception){failed=true}
    }
    fun move(roomId:String,p:RoomPosition){entries=entries.map{if(it.room.id==roomId)it.copy(room=it.room.copy(position=p))else it}}
    val overlaps=remember(entries){CombinedRoomPlan.overlaps(entries.map{it.room})}
    val chosen=entries.firstOrNull{it.room.id==selected}
    val ref=entries.firstOrNull{it.room.id==anchor&&it.room.id!=selected}
    val distance=runCatching{roomLength(gap,units).also{require(it in 0..1000000)}}.getOrNull()
    AlertDialog(onDismissRequest={if(!busy)close()},title={Text(stringResource(R.string.combined_plan))},
        text={Column(Modifier.heightIn(max=if(compactWindow())230.dp else 520.dp).verticalScroll(rememberScrollState()),
            verticalArrangement=Arrangement.spacedBy(6.dp)){
            if(!loaded&&!failed)CircularProgressIndicator()
            if(failed)Text(stringResource(R.string.operation_failed),color=MaterialTheme.colorScheme.error)
            if(loaded&&entries.isEmpty())Text(stringResource(R.string.no_plan))
            if(entries.isNotEmpty()){
                CombinedPreview(entries,selected,!busy,overlaps){rid,p->move(rid,p)}
                Text(stringResource(R.string.combined_select))
                for(e in entries)FilterChip(selected=selected==e.room.id,onClick={
                    selected=e.room.id
                    if(anchor==selected)anchor=entries.firstOrNull{it.room.id!=selected}?.room?.id
                },label={Text(e.name)},enabled=!busy)
                OutlinedButton(enabled=!busy&&chosen!=null,onClick={
                    val room=chosen?.room
                    if(room!=null)runCatching{room.rotatedPosition()}.onSuccess{move(room.id,it);doorFailed=false}.onFailure{failed=true}
                },modifier=Modifier.fillMaxWidth()){
                    Text(stringResource(R.string.eq_rotate)+" · "+((chosen?.room?.position?.quarterTurns?:0)*90)+"°")
                }
                if(entries.size>1){
                    Text(stringResource(R.string.combined_anchor))
                    for(e in entries.filter{it.room.id!=selected})FilterChip(selected=anchor==e.room.id,onClick={anchor=e.room.id},label={Text(e.name)},enabled=!busy)
                    DimensionField(gap,{gap=it},R.string.combined_gap,units,100,!busy,allowZero=true,roomDimension=true)
                    Row{
                        Checkbox(checked=alignDoors,onCheckedChange={alignDoors=it;doorFailed=false},enabled=!busy)
                        Text(stringResource(R.string.combined_align_doors),modifier=Modifier.padding(top=12.dp))
                    }
                    if(doorFailed)Text(stringResource(R.string.combined_door_failed),color=MaterialTheme.colorScheme.error)
                    Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        for((side,arrow) in listOf(RoomSide.LEFT to "←",RoomSide.ABOVE to "↑",RoomSide.BELOW to "↓",RoomSide.RIGHT to "→")){
                            OutlinedButton(enabled=!busy&&chosen!=null&&ref!=null&&distance!=null,onClick={
                                doorFailed=false
                                runCatching{
                                    val moving=requireNotNull(chosen).room;val fixed=requireNotNull(ref).room
                                    if(alignDoors)RoomPartitions.alignDoors(moving,fixed,side,requireNotNull(distance))
                                    else CombinedRoomPlan.adjacent(moving,fixed,side,requireNotNull(distance))
                                }.onSuccess{p->if(p==null)doorFailed=true else move(requireNotNull(chosen).room.id,p)}
                                    .onFailure{failed=true}
                            },contentPadding=PaddingValues(8.dp),modifier=Modifier.weight(1f)){Text(arrow)}
                        }
                    }
                }
                if(overlaps.isNotEmpty())Text(stringResource(R.string.combined_overlap),color=MaterialTheme.colorScheme.error)
                OutlinedButton(enabled=!busy,onClick={exportWalls=overlaps.isNotEmpty();exportOptions=true},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.technical_pdf))}
            }
        }},confirmButton={TextButton(enabled=loaded&&entries.isNotEmpty()&&overlaps.isEmpty()&&!busy,onClick={
            busy=true;scope.launch{
                try{repository.saveProjectPositions(id,entries.associate{it.room.id to it.room.position});close()}
                catch(e:CancellationException){throw e}catch(_:Exception){failed=true}finally{busy=false}
            }
        }){Text(stringResource(R.string.save))}},dismissButton={TextButton(enabled=!busy,onClick=close){Text(stringResource(R.string.cancel))}})
    if(exportOptions&&entries.isNotEmpty()){
        val (w,h)=TechnicalPrint.bounds(entries.map{it.room})
        val fits=if(exportWalls)TechnicalPrint.elevationsFit(entries.map{it.room.plan},paper,printScale) else TechnicalPrint.fits(w,h,paper,printScale)
        val canPrint=fits&&(if(exportWalls)sourceProject!=null else overlaps.isEmpty())
        AlertDialog(onDismissRequest={if(!busy&&pending==null)exportOptions=false},
            title={Text(stringResource(R.string.technical_pdf))},text={
                Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                    FilterChip(selected=!exportWalls,onClick={exportWalls=false},label={Text(stringResource(R.string.combined_plan))},enabled=!busy&&pending==null)
                    FilterChip(selected=exportWalls,onClick={exportWalls=true},label={Text(stringResource(R.string.pdf_elevations))},enabled=!busy&&pending==null)
                    if(!exportWalls&&overlaps.isNotEmpty())Text(stringResource(R.string.combined_overlap),color=MaterialTheme.colorScheme.error)
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        for(p in DrawingPaper.entries)FilterChip(selected=paper==p,onClick={paper=p},label={Text(p.name)},enabled=!busy&&pending==null)
                    }
                    Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        for(s in DrawingScale.entries)FilterChip(selected=printScale==s,onClick={printScale=s},label={Text("1:"+s.denominator)},enabled=!busy&&pending==null)
                    }
                    Text(stringResource(R.string.technical_actual_size))
                    if(!fits)Text(stringResource(R.string.technical_too_large),color=MaterialTheme.colorScheme.error)
                    if(busy)CircularProgressIndicator()
                }
            },confirmButton={TextButton(enabled=canPrint&&!busy&&pending==null,onClick={
                pending=PendingPrint(projectName,entries,paper,printScale,if(exportWalls)requireNotNull(sourceProject)else null)
                try{export.launch("RenovateIt_"+(if(exportWalls)"walls_" else "plan_")+paper.name+"_1-"+printScale.denominator+".pdf")}
                catch(_:Exception){pending=null;failed=true;exportOptions=false}
            }){Text("PDF")}},dismissButton={TextButton(enabled=!busy&&pending==null,onClick={exportOptions=false}){Text(stringResource(R.string.cancel))}})
    }
}

@Composable private fun CombinedPreview(entries:List<CombinedEntry>,selected:String?,enabled:Boolean,overlap:Set<String>,move:(String,RoomPosition)->Unit){
    val latestEntries by rememberUpdatedState(entries)
    val latestSelected by rememberUpdatedState(selected)
    val latestMove by rememberUpdatedState(move)
    val normal=MaterialTheme.colorScheme.primary;val active=MaterialTheme.colorScheme.tertiary;val error=MaterialTheme.colorScheme.error
    val label=MaterialTheme.colorScheme.onSurface
    fun bounds(e:List<CombinedEntry>,w:Float,h:Float):Triple<Double,Double,Double>{
        val left=e.minOf{it.room.position.left}.toDouble();val top=e.minOf{it.room.position.top}.toDouble()
        val width=e.maxOf{it.room.position.left+it.room.width}-left;val height=e.maxOf{it.room.position.top+it.room.height}-top
        return Triple(left,top,minOf((w*.85)/width,(h*.85)/height))
    }
    var frozen by remember{mutableStateOf<Triple<Double,Double,Double>?>(null)}
    Canvas(Modifier.fillMaxWidth().height(220.dp).pointerInput(enabled){
        if(!enabled)return@pointerInput
        var item:CombinedEntry?=null;var delta=Offset.Zero
        detectDragGestures(onDragStart={
            val e=latestEntries
            item=e.firstOrNull{it.room.id==latestSelected}
            if(item!=null&&e.isNotEmpty()){frozen=bounds(e,size.width.toFloat(),size.height.toFloat());delta=Offset.Zero}
        },onDragEnd={frozen=null;item=null},onDragCancel={frozen=null;item=null}){change,d->
            val entry=item;val scale=frozen?.third
            if(entry!=null&&scale!=null){
                change.consume();delta+=d
                val p=entry.room.position
                runCatching{p.copy(left=p.left+(delta.x/scale).roundToLong(),top=p.top+(delta.y/scale).roundToLong())}.getOrNull()?.let{latestMove(entry.room.id,it)}
            }
        }
    }){
        if(entries.isEmpty())return@Canvas
        val (left,top,scale)=frozen?:bounds(entries,size.width,size.height)
        fun p(v:SymbolPoint)=Offset((size.width*.075+(v.u-left)*scale).toFloat(),(size.height*.075+(v.v-top)*scale).toFloat())
        val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=label.toArgb();textAlign=android.graphics.Paint.Align.CENTER;textSize=12.dp.toPx()}
        for(wall in RoomPartitions.build(entries.map{it.room})){
            for(rect in wall.solids){
                val pts=rect.points().map(::p)
                val path=Path().apply{pts.forEachIndexed{i,v->if(i==0)moveTo(v.x,v.y)else lineTo(v.x,v.y)};close()}
                drawPath(path,label.copy(alpha=.45f))
            }
        }
        for(e in entries){
            val room=e.room;val color=if(room.id in overlap)error else if(room.id==selected)active else normal
            val path=Path().apply{room.outline().forEachIndexed{i,v->val q=p(v);if(i==0)moveTo(q.x,q.y)else lineTo(q.x,q.y)};close()}
            drawPath(path,color.copy(alpha=.12f));drawPath(path,color,style=Stroke(2.dp.toPx()))
            for(o in room.plan.openings){
                val a=room.plan.vertices[o.edge];val b=room.plan.vertices[(o.edge+1)%room.plan.vertices.size];val l=RoomGeometry.edgeLength(room.plan,o.edge)
                fun at(n:Long)=p(room.world(a.x+(b.x-a.x)*n/l,a.y+(b.y-a.y)*n/l))
                drawLine(label,at(o.offset),at(o.offset+o.width),4.dp.toPx())
            }
            for(item in e.equipment)for(stroke in EquipmentDrawing.plan(item,room.plan))stroke.zipWithNext().forEach{(u,v)->
                drawLine(color,p(room.world(u.u,u.v)),p(room.world(v.u,v.v)),1.dp.toPx())
            }
            val mid=p(SymbolPoint(room.position.left+room.width/2.0,room.position.top+room.height/2.0))
            drawContext.canvas.nativeCanvas.drawText(e.name,mid.x,mid.y,paint)
        }
    }
}
