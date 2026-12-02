package fi.vladi.renovateit

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectDragGestures
import kotlin.math.roundToLong
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.database.ProjectRepository
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.settings.UnitSystem
import fi.vladi.renovateit.wallpaper.*
import fi.vladi.renovateit.math.DecimalInput
import fi.vladi.renovateit.math.CatalogKind
import fi.vladi.renovateit.math.CatalogIdentity
import fi.vladi.renovateit.math.CatalogIdentityCodec
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import kotlinx.coroutines.*

private fun factor(u:UnitSystem)=if(u==UnitSystem.METRIC)1000L else 25400L
private fun dim(n:Long,u:UnitSystem)=BigDecimal.valueOf(n).divide(BigDecimal.valueOf(factor(u)),7,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
private fun d(s:String)=DecimalInput.parse(s)
private fun len(s:String,u:UnitSystem)=d(s).multiply(BigDecimal.valueOf(factor(u))).setScale(0,RoundingMode.HALF_UP).longValueExact()
private fun matchLabel(m:Match)=when(m){Match.FREE->R.string.paper_free;Match.STRAIGHT->R.string.paper_straight;Match.OFFSET->R.string.paper_offset}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun WallpaperEditor(repository:ProjectRepository,roomId:String?,units:UnitSystem,initialSurface:Int = -1,initialWalls:List<Int> = emptyList()) {
    val currency=LocalProjectMarket.current.currency
    var room by remember(roomId){mutableStateOf<RoomPlan?>(null)}
    var loaded by remember(roomId){mutableStateOf(roomId==null)}
    var busy by remember{mutableStateOf(false)}
    var failed by remember{mutableStateOf(false)}
    var notice by remember{mutableIntStateOf(0)}
    var productIdentity by rememberSaveable{mutableStateOf("")}
    var productKey by rememberSaveable{mutableStateOf("")}
    fun productKeyOf(s:PaperSpec)="${s.width}/${s.rollLength}/${s.repeat}/${s.offset}/${s.match}"
    fun identityFor(s:PaperSpec)=productIdentity.takeIf{it.isNotBlank()&&productKey==productKeyOf(s)}?.let(CatalogIdentityCodec::decode)
    var shiftMode by rememberSaveable{mutableStateOf(false)}
    var params by rememberSaveable{mutableStateOf(true)}
    var landscape by rememberSaveable{mutableStateOf(true)}
    var cutDialog by rememberSaveable{mutableStateOf(false)}
    var variants by remember{mutableStateOf<List<PaperResult>>(emptyList())}
    var index by remember{mutableIntStateOf(0)}
    var wallIndex by rememberSaveable{mutableIntStateOf(0)}
    var match by rememberSaveable{mutableStateOf(Match.FREE.name)}
    var reverse by rememberSaveable{mutableStateOf(false)}
    var selected by rememberSaveable(roomId){mutableStateOf<List<Int>>(arrayListOf())}
    var existing by rememberSaveable(units){mutableStateOf("")}
    var openings by rememberSaveable(units){mutableStateOf("")}
    var values by rememberSaveable(units){mutableStateOf<List<String>>(arrayListOf(
        "","","","",
        dim(640_000,units),dim(320_000,units),dim(50_000,units),dim(50_000,units),
        "0","0","0","10","0","0","0","0"))}
    val scope=rememberCoroutineScope()
    val context=LocalContext.current
    val locale=LocalConfiguration.current.locales[0]
    val nf=remember(locale){NumberFormat.getNumberInstance(locale).apply{maximumFractionDigits=3}}
    val r=variants.getOrNull(index)
    val wall=r?.walls?.getOrNull(wallIndex)
    val title=stringResource(R.string.wallpaper)
    val rollLabel=stringResource(R.string.paper_roll)
    val stripLabel=stringResource(R.string.paper_strip)
    val wallLabel=stringResource(R.string.tile_wall,1).substringBeforeLast('1').trim()
    val acrossLabel=stringResource(R.string.paper_across)
    val phaseLabel=stringResource(R.string.paper_phase)
    val remainingLabel=stringResource(R.string.paper_remaining)
    val existingLabel=stringResource(R.string.paper_existing)
    val newLabel=stringResource(R.string.paper_new)
    val skipLabel=stringResource(R.string.paper_skip)
    val unitLabel=if(units==UnitSystem.METRIC)"mm" else "in"
    val areaLabel=if(units==UnitSystem.METRIC)"m²" else "ft²"
    val areaFactor=if(units==UnitSystem.METRIC)1.0 else 0.09290304
    val legend=stringResource(R.string.paper_legend)+" · "+stringResource(R.string.paper_phase_marks)
    val variantRows=variants.map{q->listOf(
        stringResource(matchLabel(q.spec.match))+(if(q.spec.reverse)" · "+stringResource(R.string.paper_reverse) else ""),
        stringResource(R.string.paper_roll_width)+" × "+stringResource(R.string.paper_roll_length)+": "+dim(q.spec.width,units)+" × "+dim(q.spec.rollLength,units)+" "+unitLabel,
        stringResource(R.string.paper_repeat)+": "+dim(q.spec.repeat,units)+" · "+stringResource(R.string.paper_drop)+": "+dim(q.spec.offset,units),
        stringResource(R.string.paper_top_trim)+" / "+stringResource(R.string.paper_bottom_trim)+": "+dim(q.spec.topTrim,units)+" / "+dim(q.spec.bottomTrim,units),
        stringResource(R.string.paper_first_phase)+" / "+stringResource(R.string.paper_roll_phase)+": "+dim(q.spec.firstPhase,units)+" / "+dim(q.spec.rollPhase,units),
        stringResource(R.string.tile_shift_x)+": "+dim(q.spec.horizontalShift,units),
        stringResource(R.string.wall_area)+": "+nf.format(q.netM2/areaFactor)+" "+areaLabel,
        stringResource(R.string.paper_pieces)+": "+q.pieces.size,
        stringResource(R.string.paper_rolls_used)+": "+q.rolls.size+" · "+stringResource(R.string.paper_rolls_buy)+": "+q.purchasedRolls,
        existingLabel+": "+q.existingUsed+" · "+newLabel+": "+q.newRolls,
        skipLabel+": "+dim(q.phaseWaste,units)+" "+unitLabel,
        remainingLabel+": "+dim(q.remaining,units)+" "+unitLabel,
        stringResource(R.string.paper_glue)+": "+nf.format(q.glueKg)+" kg · "+q.gluePacks+" "+stringResource(R.string.tile_packs),
        stringResource(R.string.tile_total)+" ("+currency+"): "+nf.format(q.total)
    )}
    val summary=variantRows.getOrNull(index).orEmpty()
    fun export(uri:android.net.Uri?,format:String){
        val result=r?:return
        val chosenWall=wall?:return
        if(uri==null)return
        scope.launch{
            try{withContext(Dispatchers.IO){
                val w=if(landscape)842 else 595;val h=if(landscape)595 else 842
                val out=context.contentResolver.openOutputStream(uri)?:kotlin.error("No stream")
                out.use{stream->
                    if(format=="PDF"){
                        val doc=PdfDocument()
                        try{
                            for((variantIndex,variant) in variants.withIndex()){
                            val label=title+(if(variants.size>1)" · #"+(variantIndex+1)+(if(variantIndex==index)" ✓" else "") else "")
                            for(v in variant.walls){
                                val p=doc.startPage(PdfDocument.PageInfo.Builder(w,h,doc.pages.size+1).create())
                                drawPaperPage(p.canvas,variant,v,label,wallLabel,variantRows[variantIndex],legend,w,h,room.wallOpeningMarks(v.index))
                                doc.finishPage(p)
                            }
                            val perPage=((h-76)/16).coerceAtLeast(1)
                            val lines=variant.rolls.flatMap{roll->
                                listOf(rollLabel+" #"+roll.id+" ("+(if(roll.existing)existingLabel else newLabel)+") · "+remainingLabel+": "+dim(roll.remaining,units)+" "+unitLabel)+
                                    roll.cuts.map{c->val p=variant.pieces[c.piece-1]
                                        "#"+p.id+" · "+wallLabel+" "+(p.wall+1)+" / "+stripLabel+" "+p.strip+" · "+dim(c.start,units)+"–"+dim(c.end,units)+" ("+dim(c.end-c.start,units)+")"+" · "+acrossLabel+" "+dim(p.sourceAcross,units)+"+"+dim(p.visibleWidth,units)+" · "+phaseLabel+" "+dim(c.phase,units)+" · "+skipLabel+" "+dim(c.skipped,units)+(if(p.reversed)" ↓" else " ↑")
                                    }
                            }
                            for(group in lines.chunked(perPage)){
                                val p=doc.startPage(PdfDocument.PageInfo.Builder(w,h,doc.pages.size+1).create())
                                val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.BLACK;textSize=14f}
                                p.canvas.drawText(label+" · "+rollLabel+" · "+unitLabel,24f,28f,paint)
                                paint.textSize=10f
                                group.forEachIndexed{i,line->paint.textSize=10f;while(paint.measureText(line)>w-48&&paint.textSize>6)paint.textSize-=.5f;p.canvas.drawText(line,24f,48f+i*16f,paint)}
                                doc.finishPage(p)
                            }
                            }
                            doc.writeTo(stream)
                        }finally{doc.close()}
                    }else{
                        val bmp=Bitmap.createBitmap(w*2,h*2,Bitmap.Config.ARGB_8888)
                        try{val c=android.graphics.Canvas(bmp);c.scale(2f,2f);drawPaperPage(c,result,chosenWall,title,wallLabel,summary,legend,w,h,room.wallOpeningMarks(chosenWall.index))
                            check(bmp.compress(if(format=="PNG")Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG,95,stream))
                        }finally{bmp.recycle()}
                    }
                }
            };if(format=="PDF")(context.applicationContext as RenovateApplication).completedAdEvent()}catch(e:CancellationException){throw e}catch(_:Exception){failed=true}
        }
    }
    val pdf=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")){export(it,"PDF")}
    val png=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")){export(it,"PNG")}
    val jpg=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")){export(it,"JPG")}
    LaunchedEffect(roomId){if(roomId!=null)try{
        room=repository.loadPlan(roomId);if(selected.isEmpty())selected=ArrayList(if(initialWalls.isNotEmpty())initialWalls.filter{it in (room?.vertices?.indices?:IntRange.EMPTY)}else if(initialSurface>=0 && initialSurface in (room?.vertices?.indices?:IntRange.EMPTY))listOf(initialSurface)else room?.vertices?.indices?.toList()?:emptyList());loaded=true
    }catch(e:CancellationException){throw e}catch(_:Exception){failed=true}}
    fun spec():PaperSpec{
        fun n(i:Int)=len(values[i],units)
        val mode=Match.valueOf(match)
        val remnants=existing.lineSequence().filter{it.isNotBlank()}.map{line->
            val parts=line.trim().split(Regex("\\s+"));require(parts.size==2)
            ExistingRoll(len(parts[0],units),if(mode==Match.FREE)0 else len(parts[1],units))
        }.toList()
        return PaperSpec(n(2),n(3),if(mode==Match.FREE)0 else n(4),if(mode==Match.OFFSET)n(5)else 0,mode,reverse,
            n(6),n(7),if(mode==Match.FREE)0 else n(8),if(mode==Match.FREE)0 else n(9),n(10),
            d(values[11]),d(values[12]),d(values[13]),d(values[14]),d(values[15]),remnants)
    }
    fun apply(s:PaperSpec){
        val a=ArrayList(values);fun set(i:Int,v:Long){a[i]=dim(v,units)}
        set(2,s.width);set(3,s.rollLength);set(4,s.repeat);set(5,s.offset);set(6,s.topTrim);set(7,s.bottomTrim)
        set(8,s.firstPhase);set(9,s.rollPhase);set(10,s.horizontalShift);a[11]=s.reserve.toPlainString();a[12]=s.rollPrice.toPlainString()
        a[13]=s.glueGramsM2.toPlainString();a[14]=s.gluePackKg.toPlainString();a[15]=s.gluePrice.toPlainString();values=a
        match=s.match.name;reverse=s.reverse
        existing=s.existing.joinToString("\n"){dim(it.length,units)+" "+dim(it.phase,units)}
    }
    fun quickPlan():RoomPlan{
        val w=roomLength(values[0],units);val h=roomLength(values[1],units);require(w>0&&h>0)
        val list=openings.lineSequence().filter{it.isNotBlank()}.map{line->
            val a=line.trim().split(Regex("\\s+"));require(a.size==4)
            val x=roomLength(a[0],units);val width=roomLength(a[1],units);val sill=roomLength(a[2],units);val height=roomLength(a[3],units)
            Opening(0,x,width,sill,height,if(sill==0L)OpeningKind.DOOR else OpeningKind.WINDOW)
        }.toList()
        return RoomPlan.rectangle(w,1_000_000,h).copy(openings=list)
    }
    val dimensionsReady=(2..3).all{dimensionValid(values[it],units)}&&(roomId!=null||(0..1).all{dimensionValid(values[it],units,roomDimension=true)})
    fun calculate(compare:Boolean,replacement:PaperSpec?=null){
        if(busy||!dimensionsReady)return
        busy=true;failed=false;notice=0;variants=emptyList()
        scope.launch{
            try{val s=replacement?:spec();val p=if(roomId==null)quickPlan()else requireNotNull(room)
                val walls=if(roomId==null)listOf(0)else selected.sorted()
                variants=runInterruptible(Dispatchers.Default){if(compare)WallpaperEngine.compare(p,s,walls)else listOf(WallpaperEngine.calculate(p,s,walls))}
                if(replacement==null&&variants.isNotEmpty())(context.applicationContext as RenovateApplication).completedAdEvent()
                index=0;wallIndex=if(replacement!=null)wallIndex.coerceIn(0,variants.first().walls.lastIndex) else 0;params=false
                if(replacement!=null)apply(s)
            }catch(e:CancellationException){throw e}catch(_:Exception){failed=true}finally{busy=false}
        }
    }
    fun save(){
        val id=roomId?:return;val p=room?:return;val result=r?:return
        busy=true;scope.launch{
            try{
                val previous=repository.loadRoomCalculation(id,"wallpaper")?.let(PaperSavedCodec::decodeAll).orEmpty()
                val next=SavedPaper(result.spec,result.walls.map{it.index},PaperSavedCodec.fingerprint(p),identityFor(result.spec))
                repository.saveRoomCalculation(id,"wallpaper",PaperSavedCodec.encodeAll(PaperSavedCodec.assign(previous,next)));notice=4
            }
            catch(e:CancellationException){throw e}catch(_:Exception){failed=true}finally{busy=false}
        }
    }
    fun restore(){
        val id=roomId?:return;val p=room?:return
        busy=true;scope.launch{
            try{val raw=repository.loadRoomCalculation(id,"wallpaper")
                if(raw==null){notice=2;return@launch}
                val groups=PaperSavedCodec.decodeAll(raw)
                val saved=PaperSavedCodec.forSurfaces(groups,selected)?:run{notice=2;return@launch}
                productIdentity=saved.product?.let(CatalogIdentityCodec::encode).orEmpty();productKey=productKeyOf(saved.spec)
                apply(saved.spec);selected=ArrayList(saved.walls.filter{it in p.vertices.indices})
                variants=emptyList();params=true;notice=if(saved.hash==PaperSavedCodec.fingerprint(p))1 else 3
            }catch(e:CancellationException){throw e}catch(_:Exception){failed=true}finally{busy=false}
        }
    }
    if(!loaded){if(failed)Text(stringResource(R.string.operation_failed))else CircularProgressIndicator();return}
    if(roomId!=null&&room==null){Text(stringResource(R.string.no_plan));return}
    Column(Modifier.fillMaxSize().padding(12.dp)){
        if(failed)Text(stringResource(R.string.invalid_plan),color=MaterialTheme.colorScheme.error)
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(notice!=0)Text(stringResource(when(notice){1->R.string.tile_restored;2->R.string.tile_not_saved;3->R.string.tile_stale;else->R.string.tile_saved}))
        if(params||r==null||wall==null){
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
                Text(stringResource(R.string.units)+": "+if(roomId==null&&units==UnitSystem.METRIC) "cm / mm" else unitLabel)
                if(roomId!=null){
                    OutlinedButton(onClick={restore()},enabled=!busy){Text(stringResource(R.string.tile_restore_saved))}
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        for(i in room!!.vertices.indices)FilterChip(selected=i in selected,onClick={selected=ArrayList(if(i in selected)selected.filter{it!=i}else selected+i)},label={Text(stringResource(R.string.tile_wall,i+1))},enabled=!busy)
                    }
                }
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    for(m in Match.entries)FilterChip(selected=match==m.name,onClick={match=m.name;if(m!=Match.FREE)reverse=false},label={Text(stringResource(matchLabel(m)))},enabled=!busy)
                }
                Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){Checkbox(checked=reverse,onCheckedChange={reverse=it},enabled=!busy&&match==Match.FREE.name);Text(stringResource(R.string.paper_reverse))}
                Text(stringResource(R.string.paper_assumptions),style=MaterialTheme.typography.bodySmall)
                CatalogPicker(setOf(CatalogKind.WALLPAPER),!busy,false){v->
                    match=when{v.repeat.toBigDecimal().signum()==0->Match.FREE.name;v.offset.toBigDecimal().signum()>0->Match.OFFSET.name;else->Match.STRAIGHT.name}
                    reverse=false;existing=""
                    values=ArrayList(values).also{it[2]=catalogDimension(v.width,units);it[3]=catalogDimension(v.length,units);it[4]=catalogDimension(v.repeat,units);it[5]=catalogDimension(v.offset,units);it[8]="0";it[9]="0";it[12]=v.price}
                    productIdentity=CatalogIdentityCodec.encode(CatalogIdentity.from(v));productKey="${len(values[2],units)}/${len(values[3],units)}/${len(values[4],units)}/${len(values[5],units)}/${match}"
                }
                if(productIdentity.isNotBlank()&&runCatching{identityFor(spec())!=null}.getOrDefault(false))Text(CatalogIdentityCodec.decode(productIdentity).name,style=MaterialTheme.typography.bodySmall)
                ManualMaterialSize(values[2],values[3],R.string.paper_roll_width,R.string.paper_roll_length,units,!busy){a,b->
                    values=ArrayList(values).also{it[2]=a;it[3]=b}
                }
                val labels=listOf(R.string.tile_surface_w,R.string.tile_surface_h,R.string.paper_roll_width,R.string.paper_roll_length,R.string.paper_repeat,R.string.paper_drop,R.string.paper_top_trim,R.string.paper_bottom_trim,R.string.paper_first_phase,R.string.paper_roll_phase,R.string.tile_shift_x,R.string.tile_reserve,R.string.paper_roll_price,R.string.paper_glue_rate,R.string.paper_glue_pack,R.string.paper_glue_price)
                for(i in labels.indices){
                    if(i<2&&roomId!=null)continue
                    if(i in listOf(4,8,9)&&match==Match.FREE.name)continue
                    if(i==5&&match!=Match.OFFSET.name)continue
                    if(i<4)DimensionField(values[i],{v->values=ArrayList(values).also{it[i]=v}},labels[i],units,listOf(4000L,2500L,530L,10050L)[i],!busy,roomDimension=i<2)
                    else OutlinedTextField(values[i],{v->values=ArrayList(values).also{it[i]=v}},label={Text(stringResource(labels[i]))},singleLine=true,keyboardOptions=if(i==10)KeyboardOptions.Default else KeyboardOptions(keyboardType=KeyboardType.Decimal),enabled=!busy,modifier=Modifier.fillMaxWidth())
                }
                OutlinedTextField(existing,{existing=it},label={Text(stringResource(R.string.paper_existing_input))},minLines=2,enabled=!busy,modifier=Modifier.fillMaxWidth())
                if(roomId==null)OutlinedTextField(openings,{openings=it},label={Text(stringResource(R.string.paper_quick_openings)+" ("+roomLengthUnit(units)+")")},minLines=3,enabled=!busy,modifier=Modifier.fillMaxWidth())
            }
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                Button(onClick={calculate(false)},enabled=!busy&&dimensionsReady&&(roomId==null||selected.isNotEmpty())){Text(stringResource(R.string.tile_calculate))}
                OutlinedButton(onClick={calculate(true)},enabled=!busy&&dimensionsReady&&(roomId==null||selected.isNotEmpty())){Text(stringResource(R.string.tile_compare))}
            }
        }else{
            Column(Modifier.heightIn(max=if(compactWindow())80.dp else 180.dp).verticalScroll(rememberScrollState())){
                if(variants.size>1){
                    val economical=variants.indices.minWithOrNull(compareBy<Int>{variants[it].total}.thenBy{variants[it].purchasedRolls}.thenBy{variants[it].phaseWaste})?:0
                    val fewerCuts=variants.indices.minByOrNull{variants[it].pieces.size}?:0
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){for((id,label) in listOf(economical to R.string.helper_economical,fewerCuts to R.string.helper_fewer_cuts))FilterChip(selected=index==id,onClick={index=id;wallIndex=0},label={Text(stringResource(label))},enabled=!busy)}
                }
                if(variants.size>1)FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){for(i in variants.indices)FilterChip(selected=i==index,onClick={index=i;wallIndex=0},label={Text("#"+(i+1)+" · "+variants[i].purchasedRolls)},enabled=!busy)}
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){for(i in r.walls.indices)FilterChip(selected=i==wallIndex,onClick={wallIndex=i},label={Text(stringResource(R.string.tile_wall,r.walls[i].index+1))})}
                summary.forEach{Text(it,style=MaterialTheme.typography.bodySmall)}
            }
            PaperCanvas(r,wall,shiftMode,Modifier.weight(1f).fillMaxWidth(),room.wallOpeningMarks(wall.index)){dx->
                if(!busy)calculate(false,r.spec.copy(horizontalShift=(r.spec.horizontalShift+dx.roundToLong()).coerceIn(-1_000_000_000L,1_000_000_000L)))
            }
            Text(legend,style=MaterialTheme.typography.bodySmall)
            LayoutActions {
                OutlinedButton(enabled=!busy,onClick={shiftMode=!shiftMode}){Text(stringResource(if(shiftMode)R.string.pan_mode else R.string.paper_move_layout))}
                OutlinedButton(enabled=!busy,onClick={apply(r.spec);params=true;variants=emptyList()}){Text(stringResource(R.string.edit_plan))}
                if(roomId!=null)Button(enabled=!busy,onClick={save()}){Text(stringResource(R.string.save))}
                OutlinedButton(onClick={cutDialog=true}){Text(stringResource(R.string.tile_cut_list))}
                OutlinedButton(onClick={landscape=!landscape}){Text(if(landscape)"A4 ↔" else "A4 ↕")}
                OutlinedButton(onClick={pdf.launch("renovateit-wallpaper.pdf")}){Text("PDF")}
                OutlinedButton(onClick={png.launch("renovateit-wallpaper.png")}){Text("PNG")}
                OutlinedButton(onClick={jpg.launch("renovateit-wallpaper.jpg")}){Text("JPG")}
            }
        }
    }
    if(cutDialog&&r!=null)AlertDialog(onDismissRequest={cutDialog=false},title={Text(stringResource(R.string.tile_cut_list))},text={
        LazyColumn{
            for(roll in r.rolls){
                item{Text(rollLabel+" #"+roll.id+" ("+(if(roll.existing)existingLabel else newLabel)+") · "+remainingLabel+": "+dim(roll.remaining,units)+" "+unitLabel,style=MaterialTheme.typography.titleMedium)}
                items(roll.cuts.size){i->val c=roll.cuts[i];val p=r.pieces[c.piece-1]
                    Text("#"+p.id+" · "+wallLabel+" "+(p.wall+1)+" / "+stripLabel+" "+p.strip+" · "+dim(c.start,units)+"–"+dim(c.end,units)+" ("+dim(c.end-c.start,units)+")"+" "+unitLabel+" · "+acrossLabel+" "+dim(p.sourceAcross,units)+"+"+dim(p.visibleWidth,units)+" · "+phaseLabel+" "+dim(c.phase,units)+" · "+skipLabel+" "+dim(c.skipped,units)+(if(p.reversed)" ↓" else " ↑"))
                }
            }
        }
    },confirmButton={RenovateBackButton(onClick={cutDialog=false})})
}
private fun paperColor(n:Int)=listOf(0xffd0ded4.toInt(),0xffe6d3ad.toInt(),0xffc7d7e7.toInt(),0xffe4c9c7.toInt(),0xffd9d4e5.toInt())[(n-1)%5]
@Composable private fun PaperCanvas(r:PaperResult,wall:PaperWall,shiftMode:Boolean,modifier:Modifier,marks:List<OpeningMark>,onShift:(Double)->Unit){
    var zoom by remember(r,wall){mutableFloatStateOf(1f)};var pan by remember(r,wall){mutableStateOf(Offset.Zero)}
    val cutMap=remember(r){r.rolls.flatMap{it.cuts}.associateBy{it.piece}}
    val latestShift by rememberUpdatedState(onShift)
    val gesture=if(shiftMode)Modifier.pointerInput(r,wall){
        var dx=0f
        detectDragGestures(onDragStart={dx=0f},onDragEnd={
            val scale=minOf((size.width-16.dp.toPx()).coerceAtLeast(1f)/wall.width,(size.height-16.dp.toPx()).coerceAtLeast(1f)/wall.height)*zoom
            if(dx!=0f)latestShift(dx.toDouble()/scale)
        }){change,move->change.consume();dx+=move.x}
    }else Modifier.pointerInput(r,wall){detectTransformGestures{centroid,delta,z,_->val old=zoom;zoom=(zoom*z).coerceIn(.5f,15f);val center=Offset(size.width/2f,size.height/2f);pan=(pan+center-centroid)*(zoom/old)+centroid-center+delta}}
    Canvas(modifier.then(gesture)){
        val scale=minOf((size.width-16.dp.toPx()).coerceAtLeast(1f)/wall.width,(size.height-16.dp.toPx()).coerceAtLeast(1f)/wall.height)*zoom
        fun p(v:PaperPoint)=Offset(((v.x-wall.width/2.0)*scale).toFloat()+center.x+pan.x,((v.y-wall.height/2.0)*scale).toFloat()+center.y+pan.y)
        fun path(s:PaperShape)=Path().apply{fillType=PathFillType.EvenOdd;for(ring in listOf(s.shell)+s.holes){ring.forEachIndexed{i,v->val a=p(v);if(i==0)moveTo(a.x,a.y)else lineTo(a.x,a.y)};close()}}
        val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.BLACK;textSize=10.dp.toPx();textAlign=Paint.Align.CENTER}
        for(piece in r.pieces.filter{it.wall==wall.index})for(s in piece.shapes){
            val shape=path(s);val roll=cutMap.getValue(piece.id).roll
            drawPath(shape,Color(paperColor(roll)));drawPath(shape,Color(0xff67777e),style=Stroke(.8.dp.toPx()))
            val box=shape.getBounds()
            if(r.spec.match!=Match.FREE && r.spec.repeat*scale>=5){
                val installed=Math.floorMod(piece.phase+r.spec.topTrim,r.spec.repeat)
                var y=piece.top+Math.floorMod(-installed,r.spec.repeat)
                clipPath(shape){
                    var count=0
                    while(y<piece.bottom && count++<2000){
                        val py=p(PaperPoint(0.0,y.toDouble())).y
                        drawLine(Color(0xff71858a).copy(alpha=.6f),Offset(box.left,py),Offset(box.right,py),strokeWidth=.7.dp.toPx())
                        y+=r.spec.repeat
                    }
                }
            }
            val label="#"+piece.id+"/"+roll+(if(piece.reversed)" ↓" else " ↑")
            if(box.width>paint.measureText(label)+4&&box.height>paint.textSize+4)drawContext.canvas.nativeCanvas.drawText(label,box.center.x,box.center.y,paint)
        }
        drawOpeningMarks(marks){x,y->p(PaperPoint(x,y))}
    }
}
internal fun drawPaperPage(c:android.graphics.Canvas,r:PaperResult,wall:PaperWall,title:String,wallLabel:String,rows:List<String>,legend:String,w:Int,h:Int,marks:List<OpeningMark> = emptyList()){
    c.drawColor(android.graphics.Color.WHITE)
    val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.BLACK;textSize=16f}
    c.drawText("RenovateIt — "+title+" · "+wallLabel+" "+(wall.index+1),24f,30f,paint)
    val split=(rows.size+1)/2;val cw=(w-48f)/2
    rows.forEachIndexed{i,s->val x=24f+(i/split)*cw;val y=50f+(i%split)*15f;paint.textSize=11f;while(paint.measureText(s)>cw-6&&paint.textSize>7)paint.textSize-=.5f;c.save();c.clipRect(x,y-12,x+cw-3,y+4);c.drawText(s,x,y,paint);c.restore()}
    val top=62f+split*15f;paint.textSize=9f;c.drawText(legend,24f,top-5,paint)
    val scale=minOf((w-48.0)/wall.width,(h-top-24.0)/wall.height)
    fun path(s:PaperShape)=android.graphics.Path().apply{fillType=android.graphics.Path.FillType.EVEN_ODD;for(ring in listOf(s.shell)+s.holes){ring.forEachIndexed{i,v->val x=(24+v.x*scale).toFloat();val y=(top+v.y*scale).toFloat();if(i==0)moveTo(x,y)else lineTo(x,y)};close()}}
    val cuts=r.rolls.flatMap{it.cuts}.associateBy{it.piece}
    for(p in r.pieces.filter{it.wall==wall.index})for(s in p.shapes){val shape=path(s);val roll=cuts.getValue(p.id).roll
        paint.style=Paint.Style.FILL;paint.color=paperColor(roll);c.drawPath(shape,paint);paint.style=Paint.Style.STROKE;paint.color=0xff67777e.toInt();paint.strokeWidth=.5f;c.drawPath(shape,paint)
        val box=android.graphics.RectF();shape.computeBounds(box,true)
        if(r.spec.match!=Match.FREE && r.spec.repeat*scale>=3){
            val installed=Math.floorMod(p.phase+r.spec.topTrim,r.spec.repeat)
            var y=p.top+Math.floorMod(-installed,r.spec.repeat)
            c.save();c.clipPath(shape);paint.style=Paint.Style.STROKE;paint.color=0xff71858a.toInt();paint.strokeWidth=.4f
            var count=0
            while(y<p.bottom && count++<2000){val py=(top+y*scale).toFloat();c.drawLine(box.left,py,box.right,py,paint);y+=r.spec.repeat}
            c.restore()
        }
        paint.style=Paint.Style.FILL;paint.color=android.graphics.Color.BLACK;paint.textSize=8f;val label="#"+p.id+"/"+roll+(if(p.reversed)" ↓" else " ↑");if(box.width()>paint.measureText(label)+4&&box.height()>10)c.drawText(label,box.left+2,box.centerY(),paint)
    }
    c.drawOpeningMarks(marks){x,y->android.graphics.PointF((24+x*scale).toFloat(),(top+y*scale).toFloat())}
}
