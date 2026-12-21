package fi.vladi.renovateit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import fi.vladi.renovateit.painting.PaintSavedCodec
import fi.vladi.renovateit.painting.PaintAssignments
import fi.vladi.renovateit.painting.ProductKind
import fi.vladi.renovateit.flooring.FloorSavedCodec
import fi.vladi.renovateit.flooring.FloorMaterial
import fi.vladi.renovateit.flooring.FloorEngine
import fi.vladi.renovateit.wallpaper.PaperSavedCodec
import fi.vladi.renovateit.tiles.TileSavedCodec
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.database.ProjectRepository
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.settings.UnitSystem
import fi.vladi.renovateit.shopping.*
import fi.vladi.renovateit.database.CalculationHistoryEntity
import kotlinx.coroutines.*
import java.math.BigDecimal
import kotlin.math.roundToLong

private fun readDim(s:String,u:UnitSystem)=roomLength(s,u)
private fun writeDim(n:Long,u:UnitSystem)=roomLengthText(n,u)

private fun homeRoomLabel(kind:RoomKind)=when(kind){
    RoomKind.BATHROOM->R.string.room_bathroom
    RoomKind.TOILET->R.string.room_toilet
    RoomKind.KITCHEN->R.string.room_kitchen
    RoomKind.ROOM->R.string.room_living
    RoomKind.CORRIDOR->R.string.room_corridor
    RoomKind.OTHER->R.string.room_other
}
@Composable private fun HomeRoomCard(kind:RoomKind,art:Int,modifier:Modifier,onClick:()->Unit){
    val compact=compactWindow()
    OutlinedCard(onClick=onClick,modifier=modifier.height(if(compact)100.dp else 132.dp),
        colors=CardDefaults.outlinedCardColors(containerColor=MaterialTheme.colorScheme.surface.copy(alpha=.92f))){
        Column(Modifier.fillMaxSize().padding(8.dp),horizontalAlignment=Alignment.CenterHorizontally,
            verticalArrangement=Arrangement.Center){
            Image(painterResource(art),contentDescription=null,modifier=Modifier.size(if(compact)56.dp else 80.dp))
            Spacer(Modifier.height(4.dp))
            Text(stringResource(homeRoomLabel(kind)),style=MaterialTheme.typography.titleMedium,
                textAlign=androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}
@Composable internal fun RepairHome(start:(RoomKind)->Unit,projects:()->Unit,advanced:()->Unit,materials:()->Unit,design:()->Unit){
    val gap=if(compactWindow())8.dp else 12.dp
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(gap)){
        Text(stringResource(R.string.repair_question),style=MaterialTheme.typography.titleLarge)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(gap)){
            HomeRoomCard(RoomKind.BATHROOM,R.drawable.home_bathroom,Modifier.weight(1f)){start(RoomKind.BATHROOM)}
            HomeRoomCard(RoomKind.TOILET,R.drawable.home_toilet,Modifier.weight(1f)){start(RoomKind.TOILET)}
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(gap)){
            HomeRoomCard(RoomKind.KITCHEN,R.drawable.home_kitchen,Modifier.weight(1f)){start(RoomKind.KITCHEN)}
            HomeRoomCard(RoomKind.ROOM,R.drawable.home_living,Modifier.weight(1f)){start(RoomKind.ROOM)}
        }
        Button(onClick={start(RoomKind.OTHER)},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.repair_choose_other))}
        Button(onClick=design,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.room_design))}
        OutlinedButton(onClick=projects,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.projects))}
        OutlinedButton(onClick=materials,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.catalog_title))}
        OutlinedButton(onClick=advanced,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.repair_advanced))}
    }
}
@Composable internal fun NewRepair(repo:ProjectRepository,units:UnitSystem,initialKind:RoomKind,onBusy:(Boolean)->Unit,done:(String,String,String,String)->Unit){
    val scope=rememberCoroutineScope()
    val defaultProject=stringResource(R.string.repair_title)
    val defaultRoom=stringResource(homeRoomLabel(initialKind))
    var roomKind by rememberSaveable(initialKind){mutableStateOf(initialKind.name)}
    var projectName by rememberSaveable{mutableStateOf(defaultProject)}
    var roomName by rememberSaveable(initialKind){mutableStateOf(if(initialKind==RoomKind.OTHER)"" else defaultRoom)}
    var raw by rememberSaveable{mutableStateOf("")}
    var w by rememberSaveable{mutableStateOf("")}
    var d by rememberSaveable{mutableStateOf("")}
    var h by rememberSaveable{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var failed by remember{mutableStateOf(false)}
    val p=remember(raw){raw.takeIf{it.isNotEmpty()}?.let{runCatching{PlanCodec.decode(it)}.getOrNull()}}
    val suffix=roomLengthUnit(units)
    fun model():RoomPlan{
        val width=readDim(w,units);val depth=readDim(d,units);val height=readDim(h,units)
        require(width in 1..MAX_COORD&&depth in 1..MAX_COORD)
        val old=p?:return RoomPlan.rectangle(width,depth,height)
        val minX=old.vertices.minOf{it.x};val minY=old.vertices.minOf{it.y}
        val oldW=old.vertices.maxOf{it.x}-minX;val oldD=old.vertices.maxOf{it.y}-minY
        require(oldW>0&&oldD>0)
        return RoomPlan(old.vertices.map{Point(((it.x-minX)*width.toDouble()/oldW).roundToLong(),((it.y-minY)*depth.toDouble()/oldD).roundToLong())},height)
    }
    DisposableEffect(Unit){onDispose{onBusy(false)}}
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        RoomKindDropdown(RoomKind.valueOf(roomKind),!busy){kind,label->roomKind=kind.name;roomName=if(kind==RoomKind.OTHER)"" else label}
        Text(stringResource(R.string.repair_dimensions),style=MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.repair_verify))
        if(p!=null){
            PlanPick(p,-3,p.vertices.indices.toSet(),Modifier.fillMaxWidth().height(170.dp)){}
            TextButton(enabled=!busy,onClick={raw=""}){Text(stringResource(R.string.rectangle))}
        }
        DimensionField(w,{w=it},R.string.room_dimension_width,units,4000,!busy,roomDimension=true)
        DimensionField(d,{d=it},R.string.photo_known_depth,units,3000,!busy,roomDimension=true)
        DimensionField(h,{h=it},R.string.wall_height,units,2500,!busy,roomDimension=true)
        val preview=remember(w,d,h,raw,units){if(listOf(w,d,h).all{dimensionValid(it,units,roomDimension=true)})runCatching{model().also{RoomGeometry.metrics(it)}}.getOrNull()else null}
        if(preview!=null){
            val metrics=remember(preview){RoomGeometry.metrics(preview)}
            val area=if(units==UnitSystem.METRIC)metrics.netFloorM2 else metrics.netFloorM2*10.7639104167
            Text(stringResource(R.string.floor_area)+": "+java.text.DecimalFormat("0.##").format(area)+if(units==UnitSystem.METRIC)" m²" else " ft²")
            PlanPick(preview,-3,emptySet(),Modifier.fillMaxWidth().height(170.dp)){}
            for(i in preview.vertices.indices)Text(stringResource(R.string.tile_wall,i+1)+": "+writeDim(RoomGeometry.edgeLength(preview,i).roundToLong(),units)+" "+suffix,style=MaterialTheme.typography.bodySmall)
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun FinishRoom(repo:ProjectRepository,roomId:String,name:String,units:UnitSystem,editPlan:()->Unit,onFinish:(String,Int,String,List<Int>)->Unit,onShopping:()->Unit,onBusy:(Boolean)->Unit){
    var plan by remember(roomId){mutableStateOf<RoomPlan?>(null)}
    var loaded by remember(roomId){mutableStateOf(false)}
    var failed by remember(roomId){mutableStateOf(false)}
    var selected by rememberSaveable(roomId){mutableIntStateOf(-4)}
    var walls by rememberSaveable(roomId){mutableStateOf<List<Int>>(arrayListOf())}
    var openingKind by rememberSaveable(roomId){mutableIntStateOf(0)}
    var panelOpen by rememberSaveable(roomId){mutableStateOf(false)}
    var roomKind by remember(roomId){mutableStateOf(RoomKind.OTHER)}
    var typeBusy by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val context=androidx.compose.ui.platform.LocalContext.current
    var recorded by remember(roomId){mutableStateOf<List<fi.vladi.renovateit.database.CalculationHistoryEntity>>(emptyList())}
    LaunchedEffect(roomId){try{
        plan=repo.loadPlan(roomId);recorded=repo.currentCalculations(roomId);roomKind=repo.roomKind(roomId)
        if(selected==-4){selected=-3;walls=arrayListOf()}
        walls=ArrayList(walls.filter{it in (plan?.vertices?.indices?:IntRange.EMPTY)})
        if(selected>=0){walls=ArrayList(listOf(selected).filter{it in (plan?.vertices?.indices?:IntRange.EMPTY)});selected=-3}
        loaded=true
    }catch(e:CancellationException){throw e}catch(_:Exception){failed=true;loaded=true}}
    DisposableEffect(roomId){onDispose{onBusy(false)}}
    val p=plan
    var remove by remember(roomId){mutableStateOf<SurfaceFinish?>(null)}
    var removing by remember{mutableStateOf(false)}
    val chosenWalls=if(selected==-3)walls else emptyList()
    fun toggleWall(i:Int){walls=ArrayList(if(selected!=-3)listOf(i)else if(i in walls)walls.filter{it!=i}else (walls+i).sorted());selected=-3}
    fun chooseSpecial(i:Int){selected=i;walls=arrayListOf()}
    var compareMode by rememberSaveable(roomId){mutableIntStateOf(0)}
    val sourceRecords=remember(recorded){recorded.map{SavedCalculation(roomId,name,it.kind,it.surface,it.payload)}}
    var previews by remember(p,sourceRecords){mutableStateOf<List<LayoutPreview>>(emptyList())}
    LaunchedEffect(p,sourceRecords){if(p!=null)previews=runInterruptible(Dispatchers.Default){RoomMaterialComparison.savedPreviews(p,sourceRecords)}}
    val targetSurfaces=if(selected==-3)chosenWalls else listOf(selected).filter{it>=-2}
    val finishes=remember(p,recorded){if(p==null)emptyList()else surfaceFinishes(p,recorded)}
    val stale=remember(p,recorded){
        if(p==null)false else {
            val hash=PaintSavedCodec.fingerprint(p)
            recorded.any{r->runCatching{when(r.kind){
                "tiles"->TileSavedCodec.decode(r.payload).planHash!=hash
                "flooring"->FloorSavedCodec.decode(r.payload).planHash!=hash
                "wallpaper"->PaperSavedCodec.decodeAll(r.payload).any{it.hash!=hash}
                "painting"->PaintSavedCodec.decode(r.payload).hash!=hash
                else->false
            }}.getOrDefault(true)}
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text(name,style=MaterialTheme.typography.titleLarge)
        if(!loaded)CircularProgressIndicator()
        if(failed)Text(stringResource(R.string.operation_failed),color=MaterialTheme.colorScheme.error)
        if(loaded)RoomKindDropdown(roomKind,!typeBusy&&!removing){kind,_->
            typeBusy=true
            scope.launch{try{repo.setRoomKind(roomId,kind);roomKind=kind
                // Changing the room type does not change the selected wall group.
            }catch(e:CancellationException){throw e}catch(_:Exception){failed=true}finally{typeBusy=false}}
        }
        if(loaded&&p==null)Text(stringResource(R.string.no_plan))
        if(p!=null){
            val metrics=remember(p){RoomGeometry.metrics(p)}
            Text(stringResource(R.string.floor_area)+": "+helperNum(BigDecimal.valueOf(metrics.netFloorM2))+" m² · "+stringResource(R.string.wall_area)+": "+helperNum(BigDecimal.valueOf(metrics.netWallM2))+" m²",style=MaterialTheme.typography.bodyMedium)
            RoomProgress(roomId,true,finishes.isNotEmpty())
            Text(stringResource(R.string.repair_choose_surface))
            PlanPick(p,selected,chosenWalls.toSet(),Modifier.fillMaxWidth().height(if(compactWindow())120.dp else 230.dp),finishes.mapNotNull{f->f.rgb?.let{f.surface to Color(0xff000000.toInt() or it)}}.toMap(),previews){if(!removing){if(it>=0)toggleWall(it)else chooseSpecial(it)}}
            previews.firstOrNull{it.surface==(if(selected==-2)-2 else -1)}?.let{PreviewLimit(it)}
            val savedFloor=remember(p,recorded){
                recorded.firstOrNull{it.kind=="flooring"}?.let{record->
                    runCatching{FloorSavedCodec.decode(record.payload)}.getOrNull()?.takeIf{it.planHash==FloorSavedCodec.fingerprint(p)}
                }
            }
            if(savedFloor!=null&&selected!=-2){
                OutlinedButton(enabled=!removing&&!typeBusy,onClick={
                    removing=true;failed=false;onBusy(true)
                    scope.launch{try{
                        val rotated=savedFloor.spec.quarterTurn()
                        runInterruptible(Dispatchers.Default){FloorEngine.layout(p,rotated)}
                        repo.saveRoomCalculation(roomId,"flooring",FloorSavedCodec.encode(savedFloor.copy(spec=rotated)))
                        recorded=repo.currentCalculations(roomId)
                    }catch(e:CancellationException){throw e}catch(_:Exception){failed=true}finally{removing=false;onBusy(false)}}
                },modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.flooring)+" · ↻ "+stringResource(R.string.eq_rotate)+" · "+savedFloor.spec.angle+"°")}
            }
            FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                FilterChip(selected=selected==-1,onClick={chooseSpecial(-1)},label={Text(stringResource(R.string.tile_floor))},enabled=!removing)
                FilterChip(selected=selected==-3&&walls.size==p.vertices.size,onClick={
                    walls=ArrayList(if(selected==-3&&walls.size==p.vertices.size)emptyList()else p.vertices.indices.toList());selected=-3
                },label={Text(stringResource(R.string.room_all_walls))},enabled=!removing)
                for(i in p.vertices.indices)FilterChip(selected=i in chosenWalls,onClick={toggleWall(i)},label={Text(stringResource(R.string.tile_wall,i+1))},enabled=!removing)
                FilterChip(selected=selected==-2,onClick={chooseSpecial(-2)},label={Text(stringResource(R.string.paint_ceiling))},enabled=!removing)
            }
            if(selected==-3)Text(stringResource(R.string.room_selected_walls,chosenWalls.size),style=MaterialTheme.typography.bodyMedium)
            if(selected==-3&&chosenWalls.isNotEmpty())TextButton(enabled=!removing,onClick={walls=arrayListOf()}){Text(stringResource(R.string.room_clear_walls))}
            if(targetSurfaces.isNotEmpty()){
                val selectedPreviews=previews.filter{it.surface in targetSurfaces&&it.surface!=-1}.distinctBy{it.surface}
                var previewIndex by remember(targetSurfaces,selectedPreviews){mutableIntStateOf(0)}
                if(selectedPreviews.size>1)FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){for(i in selectedPreviews.indices)FilterChip(selected=previewIndex==i,onClick={previewIndex=i},label={Text(helperSurface(selectedPreviews[i].surface))})}
                selectedPreviews.getOrNull(previewIndex)?.let{LayoutMiniature(p,it);PreviewLimit(it)}
                Button(enabled=!removing,onClick={compareMode=1},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.helper_store))}
                OutlinedButton(enabled=!removing,onClick={compareMode=2},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.helper_compare))}
            }
            Text(stringResource(R.string.repair_choose_finish),style=MaterialTheme.typography.titleMedium)
            val wallTarget=chosenWalls.singleOrNull()?:-3
            if(selected==-3&&chosenWalls.isEmpty()){
                Text(stringResource(R.string.room_select_walls))
            }else if(selected==-1){
                Button(enabled=!removing,onClick={onFinish("tiles",-1,"LAMINATE",emptyList())},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.tiles))}
                for((id,label) in listOf("PARQUET" to R.string.floor_parquet,"LAMINATE" to R.string.floor_laminate,"VINYL" to R.string.floor_vinyl))
                    OutlinedButton(enabled=!removing,onClick={onFinish("flooring",-1,id,emptyList())},modifier=Modifier.fillMaxWidth()){Text(stringResource(label))}
            }else if(roomKind==RoomKind.BATHROOM&&(selected>=0||selected==-3)){
                Button(enabled=!removing,onClick={onFinish("tiles",wallTarget,"LAMINATE",chosenWalls)},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.tiles))}
                OutlinedButton(enabled=!removing,onClick={onFinish("painting",wallTarget,"LAMINATE",chosenWalls)},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.paint))}
                OutlinedButton(enabled=!removing,onClick={onFinish("wallpaper",wallTarget,"LAMINATE",chosenWalls)},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.wallpaper))}
                PanelFinishButton(!removing){panelOpen=true}
            }else{
                Button(enabled=!removing,onClick={onFinish("painting",if(selected==-2)-1 else wallTarget,"LAMINATE",chosenWalls)},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.paint))}
                if(selected>=0||selected==-3){
                    OutlinedButton(enabled=!removing,onClick={onFinish("wallpaper",wallTarget,"LAMINATE",chosenWalls)},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.wallpaper))}
                    PanelFinishButton(!removing){panelOpen=true}
                    OutlinedButton(enabled=!removing,onClick={onFinish("tiles",wallTarget,"LAMINATE",chosenWalls)},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.tiles))}
                }
            }
            OpeningManager(p,units,!removing,chosenWalls.firstOrNull()?:0){next->
                removing=true;failed=false;onBusy(true)
                scope.launch{try{
                    repo.savePlanRefreshingOpenings(roomId,p,next);plan=next;recorded=repo.currentCalculations(roomId)
                }catch(e:CancellationException){throw e}catch(_:Exception){failed=true}finally{removing=false;onBusy(false)}}
            }
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedButton(enabled=!removing,onClick={openingKind=1},modifier=Modifier.weight(1f)){Text(stringResource(R.string.room_add_door))}
                OutlinedButton(enabled=!removing,onClick={openingKind=2},modifier=Modifier.weight(1f)){Text(stringResource(R.string.room_add_window))}
            }
            if(stale){
                Text(stringResource(R.string.tile_stale),color=MaterialTheme.colorScheme.error)
                OutlinedButton(enabled=!removing,onClick={
                    removing=true;failed=false;onBusy(true)
                    scope.launch{try{
                        repo.refreshRoomMaterials(roomId,p);recorded=repo.currentCalculations(roomId)
                    }catch(e:CancellationException){throw e}catch(_:Exception){failed=true}finally{removing=false;onBusy(false)}}
                },modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.recalculate_materials))}
            }
            if(roomKind in setOf(RoomKind.BATHROOM,RoomKind.TOILET))Text(stringResource(R.string.waterproof_reminder),style=MaterialTheme.typography.bodyMedium)
            for(f in finishes.filter{it.surface==selected||it.surface in chosenWalls}.distinctBy{it.surface to it.label}) Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                f.rgb?.let{rgb->Canvas(Modifier.size(24.dp)){drawRect(Color(0xff000000.toInt() or rgb))}}
                Text((if(chosenWalls.size>1)stringResource(R.string.tile_wall,f.surface+1)+" · " else "")+stringResource(f.label)+(if(f.name.isBlank())"" else " · "+f.name),style=MaterialTheme.typography.bodyMedium,modifier=Modifier.weight(1f))
                if(selected!=-3||chosenWalls.size==1)TextButton(onClick={remove=f},enabled=!removing&&!typeBusy){Text(stringResource(R.string.delete))}
            }
            if(removing)LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(R.string.repair_saved)+": "+recorded.count{it.kind !in setOf("room_type","waterproofing")})
            Button(enabled=!removing,onClick=onShopping,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.shopping))}
        }
        OutlinedButton(onClick=editPlan,enabled=loaded&&!removing,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.edit_plan))}
    }
    if(panelOpen&&p!=null&&chosenWalls.isNotEmpty()){
        PanelDialog(repo,roomId,p,units,onBusy,initialSurfaces=chosenWalls.toSet(),
            onSaved={recorded=repo.currentCalculations(roomId)}){panelOpen=false}
    }
    if(compareMode!=0&&p!=null&&targetSurfaces.isNotEmpty())key(compareMode,targetSurfaces){
        val exclude=remember(recorded){recorded.firstOrNull{it.kind=="painting"}?.let{runCatching{PaintSavedCodec.decode(it.payload).excludeCeilingObstacles}.getOrDefault(false)}?:false}
        CompareRoomMaterials(p,targetSurfaces,compareMode==1,removing,exclude,{compareMode=0}){candidate->
            removing=true;failed=false;onBusy(true)
            scope.launch{try{
                val changes=runInterruptible(Dispatchers.Default){RoomMaterialComparison.assignmentChanges(p,sourceRecords,candidate)}
                val updates=changes.filter{it.payload!=null}.map{CalculationHistoryEntity("",roomId,it.kind,it.surface,it.payload!!,0)}
                val deletions=changes.filter{it.payload==null}.map{v->recorded.single{it.kind==v.kind&&it.surface==v.surface}}
                repo.applyFinishAssignments(roomId,p,recorded,updates,deletions)
                recorded=repo.currentCalculations(roomId);compareMode=0
                (context.applicationContext as RenovateApplication).completedAdEvent()
            }catch(e:CancellationException){throw e}catch(_:Exception){failed=true;compareMode=0}finally{removing=false;onBusy(false)}}
        }
    }
    if(openingKind!=0&&p!=null)key(openingKind){
        AddRoomElement(p,units,openingKind,{openingKind=0},initialEdge=chosenWalls.firstOrNull()?:0){next->
            openingKind=0;removing=true;failed=false;onBusy(true)
            scope.launch{try{
                repo.savePlanRefreshingOpenings(roomId,p,next);plan=next;recorded=repo.currentCalculations(roomId)
            }catch(e:CancellationException){throw e}catch(_:Exception){failed=true}finally{removing=false;onBusy(false)}}
        }
    }
    remove?.let{f->
        val surfaceLabel=when(f.surface){-2->stringResource(R.string.paint_ceiling);-1->stringResource(R.string.tile_floor);else->stringResource(R.string.tile_wall,f.surface+1)}
        AlertDialog(onDismissRequest={remove=null},title={Text(stringResource(R.string.delete))},text={
            Text(surfaceLabel+" · "+stringResource(f.label)+(if(f.name.isBlank())""else " · "+f.name))
        },confirmButton={TextButton(onClick={
            remove=null;removing=true;failed=false;onBusy(true)
            scope.launch{try{
                when(f.kind){
                    "tiles","flooring"->repo.archiveCalculation(roomId,f.kind,f.surface)
                    "wallpaper"->repo.loadRoomCalculation(roomId,"wallpaper")?.let{raw->
                        val groups=PaperSavedCodec.removeSurface(PaperSavedCodec.decodeAll(raw),f.surface)
                        if(groups.isEmpty())repo.archiveCalculation(roomId,"wallpaper",-1)
                        else repo.saveRoomCalculation(roomId,"wallpaper",PaperSavedCodec.encodeAll(groups))
                    }
                    PanelCodec.KIND->repo.loadRoomCalculation(roomId,PanelCodec.KIND)?.let{raw->
                        val saved=PanelCodec.decode(raw)
                        val remaining=saved.surfaces-(if(f.surface==-2)-1 else f.surface)
                        if(remaining.isEmpty())repo.archiveCalculation(roomId,PanelCodec.KIND,-1)
                        else repo.saveRoomCalculation(roomId,PanelCodec.KIND,PanelCodec.encode(saved.copy(surfaces=remaining)))
                    }
                    "painting"->repo.loadRoomCalculation(roomId,"painting")?.let{raw->
                        val saved=PaintSavedCodec.decode(raw)
                        val groups=PaintAssignments.removeFinish(saved.coatings,if(f.surface==-2)-1 else f.surface)
                        if(groups.isEmpty())repo.archiveCalculation(roomId,"painting",-1)
                        else repo.saveRoomCalculation(roomId,"painting",PaintSavedCodec.encode(saved.copy(coatings=groups)))
                    }
                }
                recorded=repo.currentCalculations(roomId)
            }catch(e:CancellationException){throw e}catch(_:Exception){failed=true}finally{removing=false;onBusy(false)}}
        }){Text(stringResource(R.string.delete))}},dismissButton={TextButton(onClick={remove=null}){Text(stringResource(R.string.cancel))}})
    }
}
@Composable private fun PanelFinishButton(enabled:Boolean,onClick:()->Unit){
    OutlinedButton(enabled=enabled,onClick=onClick,modifier=Modifier.fillMaxWidth().testTag("roomFinishPaneling")){
        Text(stringResource(R.string.panel_title))
    }
}
private data class SurfaceFinish(val surface:Int,val label:Int,val name:String="",val rgb:Int?=null,val kind:String)
private fun surfaceFinishes(plan:RoomPlan,records:List<fi.vladi.renovateit.database.CalculationHistoryEntity>):List<SurfaceFinish>{
    val hash=PaintSavedCodec.fingerprint(plan)
    return records.flatMap{r->runCatching{
        when(r.kind){
            "tiles"->TileSavedCodec.decode(r.payload).let{s->if(s.planHash!=hash)emptyList()else listOf(SurfaceFinish(r.surface,R.string.tiles,s.product?.name?:s.grout?.colour.orEmpty(),kind=r.kind))}
            "flooring"->FloorSavedCodec.decode(r.payload).let{s->if(s.planHash!=hash)emptyList()else listOf(SurfaceFinish(-1,when(s.spec.material){
                FloorMaterial.PARQUET->R.string.floor_parquet;FloorMaterial.LAMINATE->R.string.floor_laminate;FloorMaterial.VINYL->R.string.floor_vinyl
            },s.product?.name.orEmpty(),kind=r.kind))}
            "wallpaper"->PaperSavedCodec.decodeAll(r.payload).filter{it.hash==hash}.flatMap{s->s.walls.map{SurfaceFinish(it,R.string.wallpaper,s.product?.name.orEmpty(),kind=r.kind)}}
            PanelCodec.KIND->PanelCodec.decode(r.payload).let{s->
                s.surfaces.filter{it==-1||it in plan.vertices.indices}.map{
                    SurfaceFinish(if(it==-1)-2 else it,R.string.panel_title,kind=r.kind)
                }
            }
            "painting"->PaintSavedCodec.decode(r.payload).let{s->if(s.hash!=hash)emptyList()else s.coatings.filter{it.kind==ProductKind.PAINT}.flatMap{c->
                c.surfaces.map{SurfaceFinish(if(it==-1)-2 else it,R.string.paint,c.product?.name?:c.displayName,c.rgb,kind=r.kind)}
            }}
            else->emptyList()
        }
    }.getOrDefault(emptyList())}
}
@Composable private fun PlanPick(plan:RoomPlan,selected:Int,walls:Set<Int>,modifier:Modifier,paintColours:Map<Int,Color> = emptyMap(),previews:List<LayoutPreview> = emptyList(),onSelect:(Int)->Unit){
    val primary=MaterialTheme.colorScheme.primary;val neutral=MaterialTheme.colorScheme.outline
    val fill=MaterialTheme.colorScheme.surfaceVariant;val accent=MaterialTheme.colorScheme.primaryContainer
    val minX=plan.vertices.minOf{it.x};val minY=plan.vertices.minOf{it.y}
    val spanX=(plan.vertices.maxOf{it.x}-minX).coerceAtLeast(1);val spanY=(plan.vertices.maxOf{it.y}-minY).coerceAtLeast(1)
    fun points(w:Float,h:Float,margin:Float):List<Offset>{
        val s=minOf((w-margin).coerceAtLeast(1f)/spanX,(h-margin).coerceAtLeast(1f)/spanY)
        return plan.vertices.map{Offset((w-spanX*s)/2+(it.x-minX)*s,(h-spanY*s)/2+(it.y-minY)*s)}
    }
    val openingColor=Color(0xffD00000)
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
        val preview=previews.firstOrNull{it.surface==(if(selected==-2)-2 else -1)}
        if(preview!=null){
            val scale=minOf((size.width-40.dp.toPx()).coerceAtLeast(1f)/spanX,(size.height-40.dp.toPx()).coerceAtLeast(1f)/spanY)
            fun pt(x:Double,y:Double)=Offset(((size.width-spanX*scale)/2+(x-minX)*scale).toFloat(),((size.height-spanY*scale)/2+(y-minY)*scale).toFloat())
            for(poly in preview.polygons){val shape=previewPath(poly,::pt);drawPath(shape,preview.rgb?.let{Color(0xff000000.toInt() or it)}?:accent);drawPath(shape,neutral,style=Stroke(.7.dp.toPx()))}
        }
        drawPath(boundary,neutral,style=Stroke(2.dp.toPx()))
        pts.forEachIndexed{i,a->val b=pts[(i+1)%pts.size]
            drawLine(if(i in walls)primary else neutral,a,b,if(i in walls)9.dp.toPx() else 5.dp.toPx())
            paintColours[i]?.let{drawLine(it,a,b,if(i in walls)5.dp.toPx() else 3.dp.toPx())}
            drawCircle(if(i in walls)primary else neutral,3.dp.toPx(),a)
        }
        for(o in plan.openings){
            val a=pts[o.edge];val b=pts[(o.edge+1)%pts.size]
            val length=RoomGeometry.edgeLength(plan,o.edge).toDouble()
            fun along(d:Long)=a+(b-a)*(d/length).toFloat()
            drawLine(openingColor,along(o.offset),along(o.offset+o.width),4.dp.toPx())
        }
    }
}
