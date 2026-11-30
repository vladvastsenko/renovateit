package fi.vladi.renovateit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import fi.vladi.renovateit.painting.PaintSavedCodec
import fi.vladi.renovateit.painting.ProductKind
import fi.vladi.renovateit.flooring.FloorSavedCodec
import fi.vladi.renovateit.flooring.FloorMaterial
import fi.vladi.renovateit.wallpaper.PaperSavedCodec
import fi.vladi.renovateit.tiles.TileSavedCodec
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.database.ProjectRepository
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.math.DecimalInput
import fi.vladi.renovateit.settings.UnitSystem
import kotlinx.coroutines.*
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.roundToLong

private fun scale(u:UnitSystem)=if(u==UnitSystem.METRIC)1000L else 25400L
private fun readDim(s:String,u:UnitSystem)=DecimalInput.parse(s).multiply(BigDecimal.valueOf(scale(u))).setScale(0,RoundingMode.HALF_UP).longValueExact()
private fun writeDim(n:Long,u:UnitSystem)=BigDecimal.valueOf(n).divide(BigDecimal.valueOf(scale(u)),3,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
@Composable internal fun RepairHome(start:(Boolean)->Unit,projects:()->Unit,advanced:()->Unit,language:@Composable ()->Unit){
    Column(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(if(compactWindow())4.dp else 12.dp)){
        Text(stringResource(R.string.repair_hello),style=MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.repair_question),style=MaterialTheme.typography.titleLarge)
        Button(onClick={start(true)},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.photo_capture))}
        OutlinedButton(onClick={start(false)},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.repair_manual))}
        OutlinedButton(onClick=projects,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.projects))}
        OutlinedButton(onClick=advanced,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.repair_advanced))}
        Spacer(Modifier.weight(1f))
        language()
    }
}
@Composable internal fun NewRepair(repo:ProjectRepository,units:UnitSystem,photoStart:Boolean,onBusy:(Boolean)->Unit,done:(String,String,String,String)->Unit){
    val scope=rememberCoroutineScope()
    val defaultProject=stringResource(R.string.repair_title)
    val defaultRoom=stringResource(R.string.room_other)
    var roomKind by rememberSaveable{mutableStateOf(RoomKind.OTHER.name)}
    var projectName by rememberSaveable{mutableStateOf(defaultProject)}
    var roomName by rememberSaveable{mutableStateOf(defaultRoom)}
    var raw by rememberSaveable{mutableStateOf("")}
    var photoOpen by rememberSaveable{mutableStateOf(photoStart)}
    var autoCamera by rememberSaveable{mutableStateOf(photoStart)}
    var w by rememberSaveable{mutableStateOf(writeDim(4_000_000,units))}
    var d by rememberSaveable{mutableStateOf(writeDim(3_000_000,units))}
    var h by rememberSaveable{mutableStateOf(writeDim(2_500_000,units))}
    var busy by remember{mutableStateOf(false)}
    var failed by remember{mutableStateOf(false)}
    val p=remember(raw){raw.takeIf{it.isNotEmpty()}?.let{runCatching{PlanCodec.decode(it)}.getOrNull()}}
    val suffix=if(units==UnitSystem.METRIC)"mm" else "in"
    fun model():RoomPlan{
        val width=readDim(w,units);val depth=readDim(d,units);val height=readDim(h,units)
        require(width in 1..MAX_COORD&&depth in 1..MAX_COORD)
        val old=p?:return RoomPlan.rectangle(width,depth,height)
        val minX=old.vertices.minOf{it.x};val minY=old.vertices.minOf{it.y}
        val oldW=old.vertices.maxOf{it.x}-minX;val oldD=old.vertices.maxOf{it.y}-minY
        require(oldW>0&&oldD>0)
        return RoomPlan(old.vertices.map{Point(((it.x-minX)*width.toDouble()/oldW).roundToLong(),((it.y-minY)*depth.toDouble()/oldD).roundToLong())},height)
    }
    fun applyPhoto(next:RoomPlan){
        raw=PlanCodec.encode(next)
        w=writeDim(next.vertices.maxOf{it.x}-next.vertices.minOf{it.x},units)
        d=writeDim(next.vertices.maxOf{it.y}-next.vertices.minOf{it.y},units)
        h=writeDim(next.wallHeight,units);photoOpen=false;autoCamera=false;failed=false
    }
    DisposableEffect(Unit){onDispose{onBusy(false)}}
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        RoomKindDropdown(RoomKind.valueOf(roomKind),!busy){kind,label->roomKind=kind.name;roomName=if(kind==RoomKind.OTHER)"" else label}
        Text(stringResource(R.string.repair_dimensions),style=MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.repair_verify))
        OutlinedButton(enabled=!busy,onClick={photoOpen=true}){Text(stringResource(R.string.photo_plan))}
        if(p!=null){
            PlanPick(p,-3,Modifier.fillMaxWidth().height(170.dp)){}
            TextButton(enabled=!busy,onClick={raw=""}){Text(stringResource(R.string.rectangle))}
        }
        OutlinedTextField(w,{w=it},label={Text(stringResource(R.string.tile_surface_w)+" ("+suffix+")")},singleLine=true,enabled=!busy)
        OutlinedTextField(d,{d=it},label={Text(stringResource(R.string.photo_known_depth)+" ("+suffix+")")},singleLine=true,enabled=!busy)
        OutlinedTextField(h,{h=it},label={Text(stringResource(R.string.wall_height)+" ("+suffix+")")},singleLine=true,enabled=!busy)
        val preview=remember(w,d,h,raw,units){runCatching{model().also{RoomGeometry.metrics(it)}}.getOrNull()}
        if(preview!=null){
            val metrics=remember(preview){RoomGeometry.metrics(preview)}
            val area=if(units==UnitSystem.METRIC)metrics.netFloorM2 else metrics.netFloorM2*10.7639104167
            Text(stringResource(R.string.floor_area)+": "+java.text.DecimalFormat("0.##").format(area)+if(units==UnitSystem.METRIC)" m²" else " ft²")
            if(p!=null)for(i in preview.vertices.indices)Text(stringResource(R.string.tile_wall,i+1)+": "+writeDim(RoomGeometry.edgeLength(preview,i).roundToLong(),units)+" "+suffix,style=MaterialTheme.typography.bodySmall)
        }
        OutlinedTextField(projectName,{projectName=it},label={Text(stringResource(R.string.projects))},singleLine=true,enabled=!busy)
        OutlinedTextField(roomName,{roomName=it},label={Text(stringResource(R.string.rooms))},singleLine=true,enabled=!busy)
        if(failed)Text(stringResource(R.string.operation_failed),color=MaterialTheme.colorScheme.error)
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        Button(enabled=!busy&&preview!=null&&projectName.isNotBlank()&&roomName.isNotBlank()&&projectName.trim().length<=120&&roomName.trim().length<=120,onClick={
            val next=preview?:return@Button
            busy=true;onBusy(true);failed=false
            scope.launch{try{val (pid,rid)=repo.createWithPlan(projectName,roomName,next,RoomKind.valueOf(roomKind));done(pid,rid,projectName.trim(),roomName.trim())}
                catch(e:CancellationException){throw e}catch(_:Exception){failed=true}finally{busy=false;onBusy(false)}}
        },modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.repair_finishes))}
    }
    if(photoOpen)PhotoPlanDialog(units,p!=null,{photoOpen=false;autoCamera=false},autoCapture=autoCamera,onAutoCapture={autoCamera=false},accept=::applyPhoto)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun FinishRoom(repo:ProjectRepository,roomId:String,name:String,units:UnitSystem,editPlan:()->Unit,onFinish:(String,Int,String)->Unit,onShopping:()->Unit){
    var plan by remember(roomId){mutableStateOf<RoomPlan?>(null)}
    var loaded by remember(roomId){mutableStateOf(false)}
    var failed by remember(roomId){mutableStateOf(false)}
    var selected by rememberSaveable(roomId){mutableIntStateOf(-1)}
    var roomKind by remember(roomId){mutableStateOf(RoomKind.OTHER)}
    var waterproofOpen by rememberSaveable(roomId){mutableStateOf(false)}
    var wetBusy by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    var recorded by remember(roomId){mutableStateOf<List<fi.vladi.renovateit.database.CalculationHistoryEntity>>(emptyList())}
    LaunchedEffect(roomId){try{
        plan=repo.loadPlan(roomId);recorded=repo.currentCalculations(roomId);roomKind=repo.roomKind(roomId)
        if(selected>=0 && selected !in (plan?.vertices?.indices?:IntRange.EMPTY))selected=-1
        loaded=true
    }catch(e:CancellationException){throw e}catch(_:Exception){failed=true;loaded=true}}
    val p=plan
    val finishes=remember(p,recorded){if(p==null)emptyList()else surfaceFinishes(p,recorded)}
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text(name,style=MaterialTheme.typography.titleLarge)
        if(!loaded)CircularProgressIndicator()
        if(failed)Text(stringResource(R.string.operation_failed),color=MaterialTheme.colorScheme.error)
        if(loaded)RoomKindDropdown(roomKind,!wetBusy){kind,_->scope.launch{try{repo.setRoomKind(roomId,kind);roomKind=kind}catch(e:CancellationException){throw e}catch(_:Exception){failed=true}}}
        if(loaded&&p==null)Text(stringResource(R.string.no_plan))
        if(p!=null){
            val savedWet=recorded.firstOrNull{it.kind=="waterproofing"}
            if(roomKind==RoomKind.BATHROOM||savedWet!=null){
                val legacyWet=recorded.any{it.kind=="tiles"&&runCatching{TileSavedCodec.decode(it.payload).wet!=null}.getOrDefault(true)}
                val wet=remember(savedWet){savedWet?.let{runCatching{fi.vladi.renovateit.tiles.WaterproofCodec.decode(it.payload)}.getOrNull()}}
                Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                    Checkbox(checked=savedWet!=null||waterproofOpen,onCheckedChange={checked->
                        if(checked)waterproofOpen=true
                        else if(savedWet==null)waterproofOpen=false
                        else if(!wetBusy){wetBusy=true;scope.launch{try{repo.archiveCalculation(roomId,"waterproofing",-1);recorded=repo.currentCalculations(roomId)}catch(e:CancellationException){throw e}catch(_:Exception){failed=true}finally{wetBusy=false}}}
                    },enabled=!wetBusy&&(!legacyWet||savedWet!=null))
                    Text(stringResource(R.string.room_waterproof))
                }
                if(savedWet==null) Button(enabled=!wetBusy&&!legacyWet,onClick={waterproofOpen=true},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.room_wet_brand))}
                if(legacyWet)Text(stringResource(R.string.room_wet_conflict),color=MaterialTheme.colorScheme.error)
                if(savedWet!=null){
                    wet?.let{Text(it.brand+" · "+fi.vladi.renovateit.tiles.WetCatalogue.family(it.brand).name)}
                    if(wet?.hash!=TileSavedCodec.fingerprint(p))Text(stringResource(R.string.shop_stale),color=MaterialTheme.colorScheme.error)
                    OutlinedButton(enabled=!wetBusy&&!legacyWet,onClick={waterproofOpen=true}){Text(stringResource(R.string.edit_plan))}
                }
                if(waterproofOpen&&!legacyWet)WaterproofDialog(p,wet,{waterproofOpen=false}){value->
                    wetBusy=true;scope.launch{try{
                        repo.saveRoomCalculation(roomId,"waterproofing",fi.vladi.renovateit.tiles.WaterproofCodec.encode(value))
                        recorded=repo.currentCalculations(roomId);waterproofOpen=false
                    }catch(e:CancellationException){throw e}catch(_:Exception){failed=true}finally{wetBusy=false}}
                }
            }
            Text(stringResource(R.string.repair_choose_surface))
            PlanPick(p,selected,Modifier.fillMaxWidth().height(if(compactWindow())120.dp else 230.dp),finishes.mapNotNull{f->f.rgb?.let{f.surface to Color(0xff000000.toInt() or it)}}.toMap()){selected=it}
            FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                FilterChip(selected=selected==-1,onClick={selected=-1},label={Text(stringResource(R.string.tile_floor))})
                if(roomKind==RoomKind.BATHROOM)FilterChip(selected=selected==-3,onClick={selected=-3},label={Text(stringResource(R.string.room_all_walls))})
                for(i in p.vertices.indices)FilterChip(selected=selected==i,onClick={selected=i},label={Text(stringResource(R.string.tile_wall,i+1))})
                FilterChip(selected=selected==-2,onClick={selected=-2},label={Text(stringResource(R.string.paint_ceiling))})
            }
            for(f in finishes.filter{it.surface==selected||(selected==-3&&it.surface>=0)}.distinctBy{it.label to it.name}) Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                f.rgb?.let{rgb->Canvas(Modifier.size(24.dp)){drawRect(Color(0xff000000.toInt() or rgb))}}
                Text(stringResource(f.label)+(if(f.name.isBlank())"" else " · "+f.name),style=MaterialTheme.typography.bodyMedium)
            }
            Text(stringResource(R.string.repair_choose_finish),style=MaterialTheme.typography.titleMedium)
            if(selected==-1){
                Button(onClick={onFinish("tiles",-1,"LAMINATE")},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.tiles))}
                for((id,label) in listOf("PARQUET" to R.string.floor_parquet,"LAMINATE" to R.string.floor_laminate,"VINYL" to R.string.floor_vinyl))
                    OutlinedButton(onClick={onFinish("flooring",-1,id)},modifier=Modifier.fillMaxWidth()){Text(stringResource(label))}
            }else{
                Button(onClick={onFinish("painting",if(selected==-2)-1 else selected,"LAMINATE")},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.paint))}
                if(selected>=0||selected==-3){
                    OutlinedButton(onClick={onFinish("wallpaper",selected,"LAMINATE")},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.wallpaper))}
                    OutlinedButton(onClick={onFinish("tiles",selected,"LAMINATE")},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.tiles))}
                }
            }
            Text(stringResource(R.string.repair_saved)+": "+recorded.count{it.kind!="room_type"})
            Button(onClick=onShopping,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.shopping))}
        }
        OutlinedButton(onClick=editPlan,enabled=loaded,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.edit_plan))}
    }
}
private data class SurfaceFinish(val surface:Int,val label:Int,val name:String="",val rgb:Int?=null)
private fun surfaceFinishes(plan:RoomPlan,records:List<fi.vladi.renovateit.database.CalculationHistoryEntity>):List<SurfaceFinish>{
    val hash=PaintSavedCodec.fingerprint(plan)
    return records.flatMap{r->runCatching{
        when(r.kind){
            "tiles"->TileSavedCodec.decode(r.payload).let{s->if(s.planHash!=hash)emptyList()else listOf(SurfaceFinish(r.surface,R.string.tiles,s.grout?.colour.orEmpty()))}
            "flooring"->FloorSavedCodec.decode(r.payload).let{s->if(s.planHash!=hash)emptyList()else listOf(SurfaceFinish(-1,when(s.spec.material){
                FloorMaterial.PARQUET->R.string.floor_parquet;FloorMaterial.LAMINATE->R.string.floor_laminate;FloorMaterial.VINYL->R.string.floor_vinyl
            }))}
            "wallpaper"->PaperSavedCodec.decode(r.payload).let{s->if(s.hash!=hash)emptyList()else s.walls.map{SurfaceFinish(it,R.string.wallpaper)}}
            "painting"->PaintSavedCodec.decode(r.payload).let{s->if(s.hash!=hash)emptyList()else s.coatings.filter{it.kind==ProductKind.PAINT}.flatMap{c->
                c.surfaces.map{SurfaceFinish(if(it==-1)-2 else it,R.string.paint,c.displayName,c.rgb)}
            }}
            else->emptyList()
        }
    }.getOrDefault(emptyList())}
}
@Composable private fun PlanPick(plan:RoomPlan,selected:Int,modifier:Modifier,paintColours:Map<Int,Color> = emptyMap(),onSelect:(Int)->Unit){
    val primary=MaterialTheme.colorScheme.primary;val neutral=MaterialTheme.colorScheme.outline
    val fill=MaterialTheme.colorScheme.surfaceVariant;val accent=MaterialTheme.colorScheme.primaryContainer
    val minX=plan.vertices.minOf{it.x};val minY=plan.vertices.minOf{it.y}
    val spanX=(plan.vertices.maxOf{it.x}-minX).coerceAtLeast(1);val spanY=(plan.vertices.maxOf{it.y}-minY).coerceAtLeast(1)
    fun points(w:Float,h:Float,margin:Float):List<Offset>{
        val s=minOf((w-margin).coerceAtLeast(1f)/spanX,(h-margin).coerceAtLeast(1f)/spanY)
        return plan.vertices.map{Offset((w-spanX*s)/2+(it.x-minX)*s,(h-spanY*s)/2+(it.y-minY)*s)}
    }
    val latest by rememberUpdatedState(onSelect)
    Canvas(modifier.pointerInput(plan){detectTapGestures{tap->
        val pts=points(size.width.toFloat(),size.height.toFloat(),40.dp.toPx())
        fun distance(i:Int):Float{
            val a=pts[i];val b=pts[(i+1)%pts.size];val v=b-a;val q=tap-a
            val t=((q.x*v.x+q.y*v.y)/(v.x*v.x+v.y*v.y).coerceAtLeast(.0001f)).coerceIn(0f,1f)
            return (tap-(a+v*t)).getDistance()
        }
        val edge=pts.indices.minByOrNull(::distance)
        if(edge!=null&&distance(edge)<20.dp.toPx())latest(edge)
        else{
            var inside=false
            for(i in pts.indices){val a=pts[i];val b=pts[(i+1)%pts.size]
                if((a.y>tap.y)!=(b.y>tap.y)&&tap.x<(b.x-a.x)*(tap.y-a.y)/(b.y-a.y)+a.x)inside=!inside
            }
            if(inside)latest(-1)
        }
    }}){
        val pts=points(size.width,size.height,40.dp.toPx())
        val boundary=Path().apply{pts.forEachIndexed{i,p->if(i==0)moveTo(p.x,p.y)else lineTo(p.x,p.y)};close()}
        drawPath(boundary,if(selected==-2)paintColours[-2]?:accent else if(selected==-1)accent else fill)
        drawPath(boundary,neutral,style=Stroke(2.dp.toPx()))
        pts.forEachIndexed{i,a->val b=pts[(i+1)%pts.size]
            drawLine(if(i==selected||selected==-3)primary else neutral,a,b,if(i==selected||selected==-3)9.dp.toPx() else 5.dp.toPx())
            paintColours[i]?.let{drawLine(it,a,b,if(i==selected)5.dp.toPx() else 3.dp.toPx())}
            drawCircle(if(i==selected)primary else neutral,3.dp.toPx(),a)
        }
    }
}
