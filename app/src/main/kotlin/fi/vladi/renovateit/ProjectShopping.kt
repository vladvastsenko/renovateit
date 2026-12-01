package fi.vladi.renovateit

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fi.vladi.renovateit.database.*
import fi.vladi.renovateit.shopping.*
import kotlinx.coroutines.*
import fi.vladi.renovateit.math.DecimalInput
import java.math.BigDecimal
import java.util.UUID
import java.text.DateFormat

private fun mat(m:Material)=when(m){
    Material.TILE->R.string.tiles;Material.BOARD->R.string.flooring;Material.UNDERLAY->R.string.floor_underlay
    Material.SKIRTING->R.string.floor_skirting;Material.PAPER->R.string.wallpaper;Material.GLUE->R.string.paper_glue
    Material.PAINT->R.string.paint_finish;Material.PRIMER->R.string.paint_primer;Material.EXTRA->R.string.shop_extra;Material.WET_COMPONENT->R.string.wet_title
}
private fun unit(m:Measure)=when(m){Measure.PIECE->"×";Measure.M2->"m²";Measure.KG->"kg";Measure.L->"L";Measure.M->"m"}
private fun num(v:BigDecimal)=v.stripTrailingZeros().toPlainString()
private fun parse(v:String)=DecimalInput.parse(v)
private fun issue(i:Issue)=when(i){
    Issue.STALE->R.string.shop_stale;Issue.INVALID->R.string.shop_invalid;Issue.LOCAL_REMNANTS->R.string.shop_remnants
    Issue.UNKNOWN->R.string.shop_invalid;Issue.INCOMPATIBLE->R.string.shop_conflict;Issue.PURCHASE_LIMIT->R.string.shop_invalid;Issue.NO_CALCULATIONS->R.string.shop_no_calculations;Issue.OVERLAP->R.string.shop_overlap;Issue.WET_MIX->R.string.wet_mix;Issue.WET_REVIEW->R.string.wet_purchase_review
}
@Composable internal fun ShoppingProjects(repo:ProjectRepository,open:(String,String)->Unit){
    val projects by repo.projects.collectAsStateWithLifecycle(initialValue=emptyList())
    LazyColumn(Modifier.fillMaxSize().padding(12.dp)){
        items(projects.filter{!it.template},key={it.id}){p->TextButton(onClick={open(p.id,p.name)}){Text(p.name)}}
        if(projects.none{!it.template})item{Text(stringResource(R.string.no_projects))}
    }
}
@Composable internal fun HistoryButton(repo:ProjectRepository,roomId:String,onError:()->Unit){
    val scope=rememberCoroutineScope()
    var entries by remember{mutableStateOf<List<CalculationHistoryEntity>?>(null)}
    var current by remember{mutableStateOf<List<CalculationHistoryEntity>>(emptyList())}
    var pending by remember{mutableStateOf<CalculationHistoryEntity?>(null)}
    var busy by remember{mutableStateOf(false)}
    fun run(action:suspend ()->Unit){
        if(busy)return
        busy=true
        scope.launch{try{action();current=repo.currentCalculations(roomId).filter{it.kind !in setOf("room_type","waterproofing")};entries=repo.history(roomId).filter{it.kind !in setOf("room_type","waterproofing")}}
            catch(e:CancellationException){throw e}catch(_:Exception){onError()}finally{busy=false}}
    }
    @Composable fun label(v:CalculationHistoryEntity):String{
        val id=when(v.kind){"tiles"->R.string.tiles;"flooring"->R.string.flooring;"wallpaper"->R.string.wallpaper;"painting"->R.string.paint;"waterproofing"->R.string.room_waterproof;else->R.string.calculators}
        return stringResource(id)+(if(v.kind=="tiles")" · "+if(v.surface<0)stringResource(R.string.tile_floor)else stringResource(R.string.tile_wall,v.surface+1)else "")
    }
    TextButton(onClick={run{}},enabled=!busy){Text(stringResource(R.string.shop_history))}
    entries?.let{values->
        AlertDialog(onDismissRequest={if(!busy)entries=null},title={Text(stringResource(R.string.shop_history))},text={
            Column(Modifier.heightIn(max=400.dp).verticalScroll(rememberScrollState())){
                Text(stringResource(R.string.shop_current),style=MaterialTheme.typography.titleMedium)
                if(current.isEmpty())Text(stringResource(R.string.shop_empty))
                for(v in current){
                    Text(label(v))
                    TextButton(enabled=!busy,onClick={pending=v}){Text(stringResource(R.string.delete))}
                }
                HorizontalDivider()
                Text(stringResource(R.string.shop_history),style=MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.shop_history_note))
                if(values.isEmpty())Text(stringResource(R.string.shop_empty))
                for(v in values){
                    Text(label(v)+" · "+DateFormat.getDateTimeInstance().format(java.util.Date(v.savedAt)))
                    TextButton(enabled=!busy,onClick={pending=v}){Text(stringResource(R.string.tile_restore_saved))}
                    HorizontalDivider()
                }
            }
        },confirmButton={RenovateBackButton(enabled=!busy,onClick={entries=null})})
    }
    pending?.let{v->
        AlertDialog(onDismissRequest={pending=null},title={Text(label(v))},text={Text(stringResource(if(v.id.isEmpty())R.string.shop_archive_note else R.string.shop_restore_note))},
            confirmButton={TextButton(onClick={pending=null;run{if(v.id.isEmpty())repo.archiveCalculation(roomId,v.kind,v.surface)else repo.restoreHistory(v.id)}}){Text(stringResource(if(v.id.isEmpty())R.string.delete else R.string.tile_restore_saved))}},
            dismissButton={TextButton(onClick={pending=null}){Text(stringResource(R.string.cancel))}})
    }
}
@Composable internal fun ProjectShopping(repo:ProjectRepository,projectId:String,units:fi.vladi.renovateit.settings.UnitSystem){
    val scope=rememberCoroutineScope();val context=LocalContext.current
    var snapshot by remember(projectId){mutableStateOf<ProjectSnapshot?>(null)}
    var source by remember(projectId){mutableStateOf<SourceResult?>(null)}
    var state by remember(projectId){mutableStateOf(ShoppingState())}
    var result by remember(projectId){mutableStateOf<ShoppingResult?>(null)}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf(false)}
    var editSource by remember{mutableStateOf<Demand?>(null)}
    var editRow by remember{mutableStateOf<ShoppingRow?>(null)}
    var extraDialog by remember{mutableStateOf(false)}
    var editExtra by remember{mutableStateOf<Extra?>(null)}
    var showSources by remember{mutableStateOf(false)}
    var accessories by remember(projectId){mutableStateOf<List<RoomAccessory>>(emptyList())}
    fun refresh(){
        if(busy)return
        busy=true;error=false
        scope.launch{try{
            val p=repo.snapshot(projectId)
            val s=p.shopping?.let(ShoppingCodec::decode)?:ShoppingState()
            val collected=runInterruptible(Dispatchers.Default){DemandEngine.collect(p.rooms.map{r->
                SourceRoom(r.room.id,r.room.name,r.plan,r.tiles.map{SavedCalculation(r.room.id,r.room.name,"tiles",it.surface,it.payload)}+
                    r.calculations.map{SavedCalculation(r.room.id,r.room.name,it.kind,-1,it.payload)})
            })}
            val suggested=runInterruptible(Dispatchers.Default){p.rooms.flatMap{r->
                val plan=r.plan?.let{raw->runCatching{fi.vladi.renovateit.geometry.PlanCodec.decode(raw)}.getOrNull()}?:return@flatMap emptyList()
                val records=r.tiles.map{SavedCalculation(r.room.id,r.room.name,"tiles",it.surface,it.payload)}+r.calculations.map{SavedCalculation(r.room.id,r.room.name,it.kind,-1,it.payload)}
                AccessoryEngine.suggest(plan,records).map{RoomAccessory(r.room.id,r.room.name,it,AccessoryIdentity.key(r.room.id,it,plan,records))}
            }}
            val next=runInterruptible(Dispatchers.Default){ShoppingEngine.calculate(collected,s)}
            val clean=ShoppingEngine.prune(collected,next,s)
            if(clean!=s)repo.saveShopping(projectId,ShoppingCodec.encode(clean))
            snapshot=p;source=collected;state=clean;result=next;accessories=suggested
        }catch(e:CancellationException){throw e}catch(_:Exception){error=true;result=null}finally{busy=false}}
    }
    fun update(next:ShoppingState){
        if(busy)return
        val src=source?:return
        busy=true;error=false
        scope.launch{try{
            val calculated=runInterruptible(Dispatchers.Default){ShoppingEngine.calculate(src,next)}
            val clean=ShoppingEngine.prune(src,calculated,next)
            repo.saveShopping(projectId,ShoppingCodec.encode(clean))
            state=clean;result=calculated
        }catch(e:CancellationException){throw e}catch(_:Exception){error=true}finally{busy=false}}
    }
    LaunchedEffect(projectId){refresh()}
    val title=stringResource(R.string.shopping)
    val needLabel=stringResource(R.string.shop_need)
    val stockLabel=stringResource(R.string.shop_inventory)
    val buyLabel=stringResource(R.string.shop_buy)
    val skuLabel=stringResource(R.string.shop_sku)
    val acquiredLabel=stringResource(R.string.shop_acquired)
    val totalLabel=stringResource(R.string.tile_total)
    val remainingLabel=stringResource(R.string.shop_remaining_cost)
    val nameLabel=stringResource(R.string.name)
    val warningLabel=stringResource(R.string.shop_incomplete)
    val r=result
    val p=snapshot
    val names=r?.rows?.associate{it.id to (it.name.ifBlank{stringResource(mat(it.material))})}?:emptyMap()
    val activeAccessoryKeys=accessories.map{it.key}.toSet()
    val staleAccessories=state.extras.filter{e->AccessoryIdentity.outdated(e.id,activeAccessoryKeys)||accessories.any{it.matches(e.id)&&it.key!=e.id}}
    val warnings=(r?.warnings?.map{w->stringResource(issue(w.issue))+" · "+(p?.rooms?.firstOrNull{w.source==it.room.id||w.source.startsWith(it.room.id+"/")}?.room?.name?:w.source)}?:emptyList())+staleAccessories.map{stringResource(R.string.tile_stale)+" · "+it.name}
    val header=listOf(nameLabel,skuLabel,needLabel,stockLabel,buyLabel,stringResource(R.string.shop_package_size),stringResource(R.string.tile_price),totalLabel,acquiredLabel,stringResource(R.string.rooms))
    val lines=r?.rows?.flatMap{row->listOf(names.getValue(row.id)+"  "+row.sku+" · "+row.rooms.joinToString(", "),
        needLabel+": "+num(row.need)+" "+unit(row.unit)+" · "+stockLabel+": "+num(row.inventory),
        buyLabel+": "+row.orders.joinToString(" + "){it.count.toString()+" × "+num(it.pack.size)}+" · "+totalLabel+": "+num(row.cost)+(if(row.acquired)" ✓" else ""))}?:emptyList()
    fun export(uri:android.net.Uri?,pdf:Boolean){
        if(uri==null||r==null||p==null||busy)return
        busy=true;error=false
        scope.launch{try{runInterruptible(Dispatchers.IO){
            if(pdf)writeProjectPdf(context,uri,p,r,units)
            else context.contentResolver.openOutputStream(uri,"wt")?.use{out->
                out.write(("\uFEFF"+ShoppingCsv.encode(ShoppingCsv.report(r,names,header,totalLabel,remainingLabel,warningLabel,warnings))).toByteArray(Charsets.UTF_8))
            }?:kotlin.error("No stream")
        };if(pdf)(context.applicationContext as RenovateApplication).completedAdEvent()}catch(e:CancellationException){throw e}catch(_:Exception){error=true}finally{busy=false}}
    }
    val pdf=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")){export(it,true)}
    val csv=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")){export(it,false)}
    Column(Modifier.fillMaxSize().padding(12.dp)){
        Text(p?.project?.name?:title,style=MaterialTheme.typography.titleLarge)
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(error)Text(stringResource(R.string.operation_failed),color=MaterialTheme.colorScheme.error)
        Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
            OutlinedButton(onClick={refresh()},enabled=!busy){Text(stringResource(R.string.shop_refresh))}
            OutlinedButton(onClick={showSources=!showSources},enabled=!busy&&source!=null){Text(stringResource(R.string.shop_sources))}
        }
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)){
            if(r!=null){
                item{Text(totalLabel+": "+num(r.total),style=MaterialTheme.typography.titleLarge);Text(remainingLabel+": "+num(r.remainingCost))}
                if(warnings.isNotEmpty())item{Text(warningLabel,color=MaterialTheme.colorScheme.error);warnings.forEach{Text(it,style=MaterialTheme.typography.bodySmall)}}
                if(!showSources&&accessories.isNotEmpty())item{AccessorySuggestions(accessories,state.extras,!busy){v->update(state.copy(extras=state.extras.filterNot{old->accessories.firstOrNull{it.key==v.id}?.matches(old.id)==true}+v))}}
                if(showSources){
                    item{Text(stringResource(R.string.shop_merge_note))}
                    items(source?.demands?:emptyList(),key={it.id}){d->
                        OutlinedCard(Modifier.fillMaxWidth()){Column(Modifier.padding(8.dp)){
                            Text(d.room+" · "+stringResource(mat(d.material))+" · "+d.name)
                            d.surface?.let{Text(if(it<0)stringResource(R.string.tile_floor)else stringResource(R.string.tile_wall,it+1))}
                            Text(num(d.need)+" "+unit(d.unit)+" · "+(state.edits[d.id]?.sku?:""))
                            TextButton(onClick={editSource=d},enabled=!busy){Text(stringResource(R.string.edit_plan))}
                        }}
                    }
                }else{
                    if(r.rows.isEmpty())item{Text(stringResource(R.string.shop_empty))}
                    items(r.rows,key={it.id}){row->
                        OutlinedCard(Modifier.fillMaxWidth()){Column(Modifier.padding(8.dp)){
                            Row{Checkbox(row.acquired,onCheckedChange={checked->
                                if(row.material==Material.EXTRA)update(state.copy(extras=state.extras.map{if("extra:"+it.id==row.id)it.copy(acquired=checked)else it}))
                                else update(state.copy(rows=state.rows+(row.id to RowEdit(row.inventory,checked))))
                            },enabled=!busy);Column(Modifier.weight(1f)){Text(names.getValue(row.id),style=MaterialTheme.typography.titleMedium);Text(row.sku+" · "+row.rooms.joinToString(", "))}}
                            Text(needLabel+": "+num(row.need)+" "+unit(row.unit)+" · "+stockLabel+": "+num(row.inventory))
                            Text(buyLabel+": "+row.orders.joinToString(" + "){it.count.toString()+" × "+num(it.pack.size)}+" · "+totalLabel+": "+num(row.cost))
                            Row{
                                TextButton(enabled=!busy,onClick={
                                    if(row.material==Material.EXTRA){editExtra=state.extras.first{ "extra:"+it.id==row.id };extraDialog=true}else editRow=row
                                }){Text(stringResource(R.string.edit_plan))}
                                if(row.material==Material.EXTRA)TextButton(enabled=!busy,onClick={update(state.copy(extras=state.extras.filter{"extra:"+it.id!=row.id}))}){Text(stringResource(R.string.delete))}
                            }
                        }}
                    }
                }
            }
        }
        Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
            Button(enabled=!busy&&r!=null,onClick={editExtra=null;extraDialog=true}){Text(stringResource(R.string.shop_extra))}
            Button(enabled=!busy&&r!=null,onClick={pdf.launch("renovateit-project.pdf")}){Text(stringResource(R.string.create_project_pdf))}
            OutlinedButton(enabled=!busy&&r!=null,onClick={csv.launch("renovateit-shopping.csv")}){Text("CSV")}
        }
    }
    editSource?.let{d->
        var name by remember(d.id){mutableStateOf(state.edits[d.id]?.name?:d.name)}
        var sku by remember(d.id){mutableStateOf(state.edits[d.id]?.sku?:"")}
        AlertDialog(onDismissRequest={editSource=null},title={Text(stringResource(R.string.edit_plan))},text={Column{
            Text(stringResource(R.string.shop_merge_note))
            OutlinedTextField(name,{name=it},label={Text(nameLabel)})
            OutlinedTextField(sku,{sku=it},label={Text(skuLabel)})
        }},confirmButton={TextButton(enabled=name.length<=120&&sku.length<=120,onClick={editSource=null;update(state.copy(edits=state.edits+(d.id to ItemEdit(name.trim(),sku.trim()))))}){Text(stringResource(R.string.save))}},dismissButton={TextButton(onClick={editSource=null}){Text(stringResource(R.string.cancel))}})
    }
    editRow?.let{row->
        var inventory by remember(row.id){mutableStateOf(num(row.inventory))}
        var invalid by remember{mutableStateOf(false)}
        AlertDialog(onDismissRequest={editRow=null},title={Text(stockLabel)},text={Column{
            Text(stringResource(R.string.shop_inventory_note))
            OutlinedTextField(inventory,{inventory=it},label={Text(stockLabel+" ("+unit(row.unit)+")")},isError=invalid)
        }},confirmButton={TextButton(onClick={
            try{val v=parse(inventory);require(row.unit!=Measure.PIECE||v.stripTrailingZeros().scale()<=0);val edit=RowEdit(v,false);editRow=null;update(state.copy(rows=state.rows+(row.id to edit)))}catch(_:Exception){invalid=true}
        }){Text(stringResource(R.string.save))}},dismissButton={TextButton(onClick={editRow=null}){Text(stringResource(R.string.cancel))}})
    }
    if(extraDialog){
        var name by remember{mutableStateOf(editExtra?.name?:"")}
        var count by remember{mutableStateOf(editExtra?.count?.toString()?:"1")}
        var price by remember{mutableStateOf(editExtra?.price?.let(::num)?:"0")}
        var invalid by remember{mutableStateOf(false)}
        AlertDialog(onDismissRequest={extraDialog=false},title={Text(stringResource(R.string.shop_extra))},text={Column{
            if(invalid)Text(stringResource(R.string.invalid_plan))
            OutlinedTextField(name,{name=it},label={Text(nameLabel)})
            OutlinedTextField(count,{count=it},label={Text(buyLabel)})
            OutlinedTextField(price,{price=it},label={Text(stringResource(R.string.tile_price))})
        }},confirmButton={TextButton(onClick={try{
            val v=Extra(editExtra?.id?:UUID.randomUUID().toString(),name.trim(),count.toLong(),parse(price))
            extraDialog=false;update(state.copy(extras=state.extras.filter{it.id!=v.id}+v))
        }catch(_:Exception){invalid=true}}){Text(stringResource(R.string.save))}},dismissButton={TextButton(onClick={extraDialog=false}){Text(stringResource(R.string.cancel))}})
    }
}


// The same report is used by the direct button and the shopping screen.
internal fun writeProjectPdf(context:android.content.Context,uri:android.net.Uri,p:ProjectSnapshot,r:ShoppingResult,units:fi.vladi.renovateit.settings.UnitSystem){
    fun label(id:Int)=context.getString(id)
    val title=label(R.string.shopping)
    val needLabel=label(R.string.shop_need)
    val buyLabel=label(R.string.shop_buy)
    val warningLabel=label(R.string.shop_incomplete)
    val warnings=r.warnings.map{w->label(issue(w.issue))+" · "+(p.rooms.firstOrNull{w.source==it.room.id||w.source.startsWith(it.room.id+"/")}?.room?.name?:w.source)}.distinct()
    // One concise line per material (wrap only when required). No repeated
    // cost breakdowns, source lists, installation notes or wet-system tables.
    val lines=r.rows.map{row->
        val name=row.name.ifBlank{label(mat(row.material))}
        val quantity=num(row.need)+" "+unit(row.unit)
        val packs=row.orders.joinToString(" + "){it.count.toString()+" × "+num(it.pack.size)+" "+unit(row.unit)}
        name+" — "+needLabel+": "+quantity+(if(packs.isNotBlank())" · "+buyLabel+": "+packs else "")
    }
    val doc=PdfDocument()
    try{
        val reminder=if(p.rooms.any{room->room.tiles.isNotEmpty()||room.calculations.any{it.kind=="room_type"&&it.payload in setOf("BATHROOM","TOILET")}})listOf("",label(R.string.waterproof_reminder))else emptyList()
        val all=lines+(if(warnings.isEmpty())emptyList()else listOf("",warningLabel)+warnings)+reminder
        val measure=Paint(Paint.ANTI_ALIAS_FLAG).apply{textSize=11f}
        fun wrap(value:String):List<String>{
            val result=mutableListOf<String>()
            for(line in value.lines()){
                var rest=line
                if(rest.isEmpty())result.add("")
                while(rest.isNotEmpty()){
                    var n=measure.breakText(rest,true,547f,null).coerceIn(1,rest.length)
                    if(n<rest.length){
                        val space=rest.lastIndexOf(' ',n-1)
                        if(space>0)n=space+1
                        if(n<rest.length && Character.isHighSurrogate(rest[n-1]))n=(n-1).coerceAtLeast(1)
                    }
                    result.add(rest.take(n).trimEnd());rest=rest.drop(n).trimStart()
                }
            }
            return result
        }
        val content=wrap(p.project.name)+listOf("")+all.flatMap(::wrap)
        for(group in content.chunked(49)){
            val number=doc.pages.size+1
            val page=doc.startPage(PdfDocument.PageInfo.Builder(595,842,number).create())
            try{
                val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.BLACK;textSize=16f}
                page.canvas.drawText("RenovateIt — "+title,24f,29f,paint)
                paint.textSize=10f;page.canvas.drawText(number.toString(),550f,47f,paint)
                paint.textSize=11f;group.forEachIndexed{j,line->page.canvas.drawText(line,24f,55f+j*15f,paint)}
            }finally{doc.finishPage(page)}
        }
        appendProjectLayouts(doc,context,p,units)
        context.contentResolver.openOutputStream(uri,"wt")?.use{doc.writeTo(it)} ?: kotlin.error("No stream")
    }finally{doc.close()}
}
internal suspend fun exportSavedProjectPdf(repo:ProjectRepository,projectId:String,context:android.content.Context,uri:android.net.Uri,units:fi.vladi.renovateit.settings.UnitSystem){
    val p=repo.snapshot(projectId)
    runInterruptible(Dispatchers.IO){
        val source=DemandEngine.collect(p.rooms.map{r->SourceRoom(r.room.id,r.room.name,r.plan,
            r.tiles.map{SavedCalculation(r.room.id,r.room.name,"tiles",it.surface,it.payload)}+
                r.calculations.map{SavedCalculation(r.room.id,r.room.name,it.kind,-1,it.payload)})})
        val result=ShoppingEngine.calculate(source,p.shopping?.let(ShoppingCodec::decode)?:ShoppingState())
        writeProjectPdf(context,uri,p,result,units)
    }
}
