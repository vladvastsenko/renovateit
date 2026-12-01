package fi.vladi.renovateit

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.database.ProjectRepository
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.painting.*
import fi.vladi.renovateit.painting.Surface as PaintSurface
import fi.vladi.renovateit.settings.UnitSystem
import fi.vladi.renovateit.math.DecimalInput
import fi.vladi.renovateit.math.CatalogKind
import fi.vladi.renovateit.math.CatalogIdentity
import fi.vladi.renovateit.math.CatalogIdentityCodec
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import kotlinx.coroutines.*

private fun paintFactor(u:UnitSystem)=if(u==UnitSystem.METRIC)1000L else 25400L
private fun paintDim(n:Long,u:UnitSystem)=BigDecimal.valueOf(n).divide(BigDecimal.valueOf(paintFactor(u)),7,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
private fun pd(s:String)=DecimalInput.parse(s)
private fun pl(s:String,u:UnitSystem)=pd(s).multiply(BigDecimal.valueOf(paintFactor(u))).setScale(0,RoundingMode.HALF_UP).longValueExact()
private fun hex(rgb:Int)=String.format(java.util.Locale.ROOT,"%06X",rgb)
private fun kindLabel(k:ProductKind)=if(k==ProductKind.PAINT)R.string.paint_finish else R.string.paint_primer

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun PaintingEditor(repository:ProjectRepository,roomId:String?,units:UnitSystem,initialSurface:Int?=null,initialWalls:List<Int> = emptyList()){
    var room by remember(roomId){mutableStateOf<RoomPlan?>(null)}
    var loaded by remember(roomId){mutableStateOf(roomId==null)}
    var busy by remember{mutableStateOf(false)}
    var failed by remember{mutableStateOf(false)}
    var notice by remember{mutableIntStateOf(0)}
    var w by rememberSaveable(units){mutableStateOf(paintDim(4000_000,units))}
    var d by rememberSaveable(units){mutableStateOf(paintDim(3000_000,units))}
    var h by rememberSaveable(units){mutableStateOf(paintDim(2500_000,units))}
    var openings by rememberSaveable(units){mutableStateOf("")}
    var exclude by rememberSaveable{mutableStateOf(false)}
    var records by rememberSaveable(roomId){mutableStateOf<List<String>>(arrayListOf())}
    var initialLoaded by rememberSaveable(roomId){mutableStateOf(false)}
    var editIndex by rememberSaveable{mutableIntStateOf(-2)}
    var editSingle by rememberSaveable{mutableStateOf(false)}
    var editGuided by rememberSaveable{mutableStateOf(false)}
    var result by remember{mutableStateOf<PaintResult?>(null)}
    var resultPlan by remember{mutableStateOf<RoomPlan?>(null)}
    var resultExclude by remember{mutableStateOf(false)}
    var showSurface by rememberSaveable{mutableIntStateOf(0)}
    var landscape by rememberSaveable{mutableStateOf(true)}
    var previewPrimer by rememberSaveable{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val context=LocalContext.current
    val locale=LocalConfiguration.current.locales[0]
    val nf=remember(locale){NumberFormat.getNumberInstance(locale).apply{maximumFractionDigits=3}}
    val title=stringResource(R.string.paint)
    val ceiling=stringResource(R.string.paint_ceiling)
    val wallPrefix=stringResource(R.string.tile_wall,1).substringBeforeLast('1').trim()
    val listTitle=stringResource(R.string.paint_materials)
    val unitLabel=if(units==UnitSystem.METRIC)"mm" else "in"
    val areaUnit=if(units==UnitSystem.METRIC)"m²" else "ft²"
    val areaFactor=if(units==UnitSystem.METRIC)1.0 else 0.09290304
    val r=result
    val groupList=remember(records){records.map(PaintSavedCodec::decodeCoating)}
    val available=if(roomId==null)listOf(0,1,2,3,-1)else (room?.vertices?.indices?.toList()?:emptyList())+(-1)
    val surface=r?.surfaces?.getOrNull(showSurface)
    val selectedKind=if(previewPrimer)ProductKind.PRIMER else ProductKind.PAINT
    val surfaceNames=available.associateWith{if(it<0)ceiling else "$wallPrefix ${it+1}"}
    val unassigned=stringResource(R.string.paint_unassigned)
    val rows=r?.materials?.map{m->
        val kind=stringResource(kindLabel(m.coating.kind))
        val label=kind+" · "+m.coating.displayName+" · #"+hex(m.coating.rgb)
        listOf(label,
            m.coating.surfaces.joinToString(", "){surfaceNames[it]?:it.toString()},
            stringResource(R.string.paint_surface_area)+": "+nf.format(m.areaM2.toDouble()/areaFactor)+" "+areaUnit+" · "+stringResource(R.string.paint_coats)+": "+m.coating.coats,
            stringResource(R.string.paint_rate)+": "+nf.format(m.coating.rate)+" "+(if(m.coating.unit==RateUnit.M2_PER_L)"m²/L" else "L/m²")+" · "+stringResource(R.string.tile_reserve)+": "+nf.format(m.coating.reserve)+"%",
            stringResource(R.string.paint_base)+": "+nf.format(m.baseL)+" L",
            stringResource(R.string.paint_required)+": "+nf.format(m.requiredL)+" L · "+stringResource(R.string.paint_bought)+": "+nf.format(m.purchase.purchasedL)+" L · "+stringResource(R.string.paint_leftover)+": "+nf.format(m.purchase.leftoverL)+" L",
            m.purchase.counts.joinToString(" + "){nf.format(BigDecimal.valueOf(it.can.ml,3))+" L × "+it.count},
            stringResource(R.string.tile_total)+": "+nf.format(m.purchase.cost)+" · "+stringResource(if(m.coating.goal==Goal.COST)R.string.paint_min_cost else R.string.paint_min_leftover),
            stringResource(if(m.coating.goal==Goal.COST)R.string.paint_min_leftover else R.string.paint_min_cost)+": "+nf.format(m.alternative.purchasedL)+" L · "+nf.format(m.alternative.cost)+" · "+m.alternative.counts.joinToString(" + "){nf.format(BigDecimal.valueOf(it.can.ml,3))+" L × "+it.count})
    }?:emptyList()
    val totalText=stringResource(R.string.tile_total)+": "+nf.format(r?.total?:BigDecimal.ZERO)
    fun export(uri:android.net.Uri?,format:String){
        val q=r?:return;val current=surface?:return
        if(uri==null)return
        scope.launch{
            try{withContext(Dispatchers.IO){
                val width=if(landscape)842 else 595;val height=if(landscape)595 else 842
                val out=context.contentResolver.openOutputStream(uri)?:kotlin.error("No stream")
                out.use{stream->
                    if(format=="PDF"){
                        val doc=PdfDocument()
                        try{
                            var pageNo=1
                            val lines=rows.flatten().flatMap{line->if(line.length>110)line.chunked(110) else listOf(line)}+totalText
                            val perPage=((height-80)/18).coerceAtLeast(1)
                            for(batch in lines.chunked(perPage)){
                                val p=doc.startPage(PdfDocument.PageInfo.Builder(width,height,pageNo++).create())
                                val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.BLACK;textSize=16f}
                                p.canvas.drawText(title+" · "+listTitle,24f,30f,paint)
                                batch.forEachIndexed{i,line->drawFit(p.canvas,line,24f,55f+i*18f,width-48f,paint)}
                                doc.finishPage(p)
                            }
                            for(s in q.surfaces.filter{z->q.materials.any{z.id in it.coating.surfaces}}){
                                for(k in ProductKind.entries){
                                    val material=q.materials.firstOrNull{it.coating.kind==k&&s.id in it.coating.surfaces}?:continue
                                    val p=doc.startPage(PdfDocument.PageInfo.Builder(width,height,pageNo++).create())
                                    val i=q.materials.indexOf(material)
                                    drawPaintPage(p.canvas,s,material.coating.rgb,title,surfaceNames[s.id]?:"",rows[i],width,height,resultPlan.wallOpeningMarks(s.id))
                                    doc.finishPage(p)
                                }
                            }
                            doc.writeTo(stream)
                        }finally{doc.close()}
                    }else{
                        val material=q.materials.firstOrNull{it.coating.kind==selectedKind&&current.id in it.coating.surfaces}
                        val bmp=Bitmap.createBitmap(width*2,height*2,Bitmap.Config.ARGB_8888)
                        try{val c=android.graphics.Canvas(bmp);c.scale(2f,2f)
                            drawPaintPage(c,current,material?.coating?.rgb?:0xcccccc,title,surfaceNames[current.id]?:"",material?.let{rows[q.materials.indexOf(it)]}?:listOf(unassigned),width,height,resultPlan.wallOpeningMarks(current.id))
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
        room=repository.loadPlan(roomId)
        if(!initialLoaded){
            repository.loadRoomCalculation(roomId,"painting")?.let{raw->
                val saved=PaintSavedCodec.decode(raw)
                records=ArrayList(saved.coatings.map(PaintSavedCodec::encodeCoating));exclude=saved.excludeCeilingObstacles
                notice=if(room?.let{PaintSavedCodec.fingerprint(it)}==saved.hash)1 else 3
            }
            initialLoaded=true
        }
        loaded=true
    }catch(e:CancellationException){throw e}catch(_:Exception){failed=true}}
    fun plan():RoomPlan{
        if(roomId!=null)return requireNotNull(room)
        val x=pl(w,units);val y=pl(d,units);val z=pl(h,units);require(x>0&&y>0&&z>0)
        val list=openings.lineSequence().filter{it.isNotBlank()}.map{line->
            val a=line.trim().split(Regex("\\s+"));require(a.size==5)
            val sill=pl(a[3],units)
            Opening(a[0].toInt()-1,pl(a[1],units),pl(a[2],units),sill,pl(a[4],units),if(sill==0L)OpeningKind.DOOR else OpeningKind.WINDOW)
        }.toList()
        return RoomPlan.rectangle(x,y,z).copy(openings=list)
    }
    fun calculate(groups:List<Coating> = groupList,focus:Int?=null){
        if(busy)return
        busy=true;failed=false;notice=0;result=null
        scope.launch{try{
            val p=plan();val ex=exclude
            val q=runInterruptible(Dispatchers.Default){PaintEngine.calculate(p,groups,ex)}
            resultPlan=p;resultExclude=ex;result=q
            showSurface=q.surfaces.indexOfFirst{it.id==(focus?:initialSurface?:groups.firstOrNull()?.surfaces?.firstOrNull())}.coerceAtLeast(0)
             (context.applicationContext as RenovateApplication).completedAdEvent()
        }catch(e:CancellationException){throw e}catch(_:Exception){failed=true}finally{busy=false}}
    }
    fun save(){
        val id=roomId?:return;val p=resultPlan?:return;val q=r?:return
        busy=true;scope.launch{try{
            repository.saveRoomCalculation(id,"painting",PaintSavedCodec.encode(SavedPaint(q.materials.map{it.coating},resultExclude,PaintSavedCodec.fingerprint(p))));notice=4
        }catch(e:CancellationException){throw e}catch(_:Exception){failed=true}finally{busy=false}}
    }
    fun restore(){
        val id=roomId?:return;val p=room?:return
        busy=true;scope.launch{try{
            val raw=repository.loadRoomCalculation(id,"painting")
            if(raw==null){notice=2;return@launch}
            val s=PaintSavedCodec.decode(raw);records=ArrayList(s.coatings.map(PaintSavedCodec::encodeCoating));exclude=s.excludeCeilingObstacles;result=null
            notice=if(s.hash==PaintSavedCodec.fingerprint(p))1 else 3
        }catch(e:CancellationException){throw e}catch(_:Exception){failed=true}finally{busy=false}}
    }
    if(!loaded){if(failed)Text(stringResource(R.string.operation_failed))else CircularProgressIndicator();return}
    if(roomId!=null&&room==null){Text(stringResource(R.string.no_plan));return}
    Column(Modifier.fillMaxSize().padding(12.dp)){
        if(failed)Text(stringResource(R.string.invalid_plan),color=MaterialTheme.colorScheme.error)
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(notice!=0)Text(stringResource(when(notice){1->R.string.tile_restored;2->R.string.tile_not_saved;3->R.string.tile_stale;else->R.string.tile_saved}))
        if(r==null||surface==null){
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
                if(roomId==null){
                    Text(stringResource(R.string.units)+": "+unitLabel)
                    OutlinedTextField(w,{w=it},label={Text(stringResource(R.string.tile_surface_w))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),enabled=!busy)
                    OutlinedTextField(d,{d=it},label={Text(stringResource(R.string.paint_depth))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),enabled=!busy)
                    OutlinedTextField(h,{h=it},label={Text(stringResource(R.string.wall_height))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),enabled=!busy)
                    OutlinedTextField(openings,{openings=it},label={Text(stringResource(R.string.paint_openings))},minLines=2,enabled=!busy,modifier=Modifier.fillMaxWidth())
                }else OutlinedButton(onClick={restore()},enabled=!busy){Text(stringResource(R.string.tile_restore_saved))}
                Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){Checkbox(exclude,{exclude=it},enabled=!busy);Text(stringResource(R.string.paint_ceiling_exclude))}
                Text(stringResource(R.string.paint_assumptions),style=MaterialTheme.typography.bodySmall)
                for((i,c) in groupList.withIndex()){
                    HorizontalDivider()
                    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                        Canvas(Modifier.size(24.dp)){drawRect(Color(0xff000000.toInt() or c.rgb))}
                        Column(Modifier.weight(1f).padding(start=8.dp)){
                            Text(stringResource(kindLabel(c.kind))+" · "+c.displayName)
                            Text(c.surfaces.joinToString(", "){surfaceNames[it]?:it.toString()},style=MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick={editGuided=false;editSingle=false;editIndex=i},enabled=!busy){Text(stringResource(R.string.edit_plan))}
                        TextButton(onClick={records=ArrayList(records.filterIndexed{j,_->j!=i})},enabled=!busy){Text(stringResource(R.string.paint_remove))}
                    }
                    val target=initialSurface?.takeIf{it in c.surfaces&&c.surfaces.size>1}
                    if(target!=null)OutlinedButton(onClick={editGuided=false;editSingle=true;editIndex=i},enabled=!busy,modifier=Modifier.fillMaxWidth()){
                        Text(stringResource(R.string.edit_plan)+" · "+(surfaceNames[target]?:target.toString()))
                    }
                }
                if(initialWalls.isNotEmpty())Button(onClick={editSingle=false;editGuided=true;editIndex=-1},enabled=!busy,modifier=Modifier.fillMaxWidth()){
                    Text(stringResource(R.string.paint_add)+" · "+initialWalls.joinToString(", "){(it+1).toString()})
                }
                if(initialWalls.isEmpty())OutlinedButton(onClick={editGuided=initialSurface!=null&&initialSurface in available;editSingle=false;editIndex=-1},enabled=!busy&&records.size<available.size*ProductKind.entries.size){Text(stringResource(R.string.paint_add))}
            }
            Button(onClick={calculate()},enabled=!busy&&records.isNotEmpty()){Text(stringResource(R.string.tile_calculate))}
        }else{
            Column(Modifier.heightIn(max=if(compactWindow())80.dp else 180.dp).verticalScroll(rememberScrollState())){
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    for(i in r.surfaces.indices){val s=r.surfaces[i];FilterChip(selected=i==showSurface,onClick={showSurface=i},label={Text(surfaceNames[s.id]?:s.id.toString())})}
                }
                Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){Checkbox(previewPrimer,{previewPrimer=it});Text(stringResource(R.string.paint_primer))}
                Text(totalText,style=MaterialTheme.typography.titleMedium)
                val m=r.materials.firstOrNull{it.coating.kind==selectedKind&&surface.id in it.coating.surfaces}
                Text((m?.coating?.name?:unassigned)+" · "+nf.format(surface.areaM2.toDouble()/areaFactor)+" "+areaUnit)
            }
            val rgb=r.materials.firstOrNull{it.coating.kind==selectedKind&&surface.id in it.coating.surfaces}?.coating?.rgb?:0xcccccc
            PaintPreview(surface,rgb,Modifier.weight(1f).fillMaxWidth(),resultPlan.wallOpeningMarks(surface.id))
            LayoutActions {
                OutlinedButton(onClick={result=null},enabled=!busy){Text(stringResource(R.string.edit_plan))}
                if(roomId!=null)Button(onClick={save()},enabled=!busy){Text(stringResource(R.string.save))}
                var showList by rememberSaveable{mutableStateOf(false)}
                OutlinedButton(onClick={showList=true}){Text(listTitle)}
                if(showList)AlertDialog(onDismissRequest={showList=false},title={Text(listTitle)},text={
                    Column(Modifier.verticalScroll(rememberScrollState())){
                        for(group in rows){group.forEach{Text(it)};HorizontalDivider()}
                        Text(totalText)
                    }
                },confirmButton={RenovateBackButton(onClick={showList=false})})
                OutlinedButton(onClick={landscape=!landscape}){Text(if(landscape)"A4 ↔" else "A4 ↕")}
                OutlinedButton(onClick={pdf.launch("renovateit-paint.pdf")}){Text("PDF")}
                OutlinedButton(onClick={png.launch("renovateit-paint.png")}){Text("PNG")}
                OutlinedButton(onClick={jpg.launch("renovateit-paint.jpg")}){Text("JPG")}
            }
        }
    }
    if(editIndex>=-1){
        val target=initialSurface?.takeIf{editSingle}
        val initial=groupList.getOrNull(editIndex)?.let{if(target==null)it else it.copy(surfaces=listOf(target))}
        key(editIndex,editSingle,editGuided){
            val allowed=if(editGuided){if(initialWalls.isNotEmpty())initialWalls.filter{it in available}else listOfNotNull(initialSurface).filter{it in available}}else if(target==null)available else listOf(target)
            val others=if(editGuided)emptyList()else groupList.filterIndexed{i,_->i!=editIndex}
            CoatingDialog(initial,allowed,surfaceNames,others,{editIndex=-2;editSingle=false;editGuided=false},if(editGuided)null else initialSurface,editSingle){c->
                val guided=editGuided
                val next=if(guided)PaintAssignments.assign(groupList,c)
                else if(target!=null)PaintAssignments.replaceSurface(groupList,editIndex,target,c)
                else groupList.toMutableList().also{if(editIndex<0)it.add(c)else it[editIndex]=c}
                records=ArrayList(next.map(PaintSavedCodec::encodeCoating))
                editIndex=-2;editSingle=false;editGuided=false
                if(guided)calculate(next,c.surfaces.firstOrNull())
            }
        }
    }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun CoatingDialog(initial:Coating?,available:List<Int>,names:Map<Int,String>,other:List<Coating>,close:()->Unit,initialSurface:Int?,fixedSurface:Boolean=false,save:(Coating)->Unit){
    var productIdentity by rememberSaveable{mutableStateOf(initial?.product?.let(CatalogIdentityCodec::encode).orEmpty())}
    val defaultPaintName=stringResource(R.string.paint)
    val defaultPrimerName=stringResource(R.string.paint_primer)
    var name by rememberSaveable{mutableStateOf(initial?.name?:defaultPaintName)}
    var rgb by rememberSaveable{mutableStateOf(hex(initial?.rgb?:0xffffff))}
    var shadeBrand by rememberSaveable{mutableStateOf(initial?.shade?.manufacturer.orEmpty())}
    var shadeCode by rememberSaveable{mutableStateOf(initial?.shade?.code.orEmpty())}
    var shadeName by rememberSaveable{mutableStateOf(initial?.shade?.name.orEmpty())}
    var paletteOpen by rememberSaveable{mutableStateOf(false)}
    var kind by rememberSaveable{mutableStateOf(initial?.kind?.name?:ProductKind.PAINT.name)}
    var selected by rememberSaveable{mutableStateOf<List<Int>>(ArrayList(initial?.surfaces?:available.filter{i->(initialSurface==null||i==initialSurface||(initialSurface==-3&&i>=0))&&other.none{it.kind==ProductKind.PAINT&&i in it.surfaces}}))}
    var coats by rememberSaveable{mutableStateOf((initial?.coats?:2).toString())}
    var rate by rememberSaveable{mutableStateOf(initial?.rate?.toPlainString()?:"10")}
    var rateUnit by rememberSaveable{mutableStateOf(initial?.unit?.name?:RateUnit.M2_PER_L.name)}
    var reserve by rememberSaveable{mutableStateOf(initial?.reserve?.toPlainString()?:"10")}
    var packageVolumes by rememberSaveable{mutableStateOf<List<String>>(ArrayList(initial?.cans?.map{BigDecimal.valueOf(it.ml,3).stripTrailingZeros().toPlainString()}?:listOf("1","3","10")))}
    var packagePrices by rememberSaveable{mutableStateOf<List<String>>(ArrayList(initial?.cans?.map{it.price.toPlainString()}?:listOf("0","0","0")))}
    var goal by rememberSaveable{mutableStateOf(initial?.goal?.name?:Goal.REMAINDER.name)}
    var invalid by remember{mutableStateOf(false)}
    var advanced by rememberSaveable{mutableStateOf(initial!=null)}
    AlertDialog(onDismissRequest=close,title={Text(stringResource(R.string.paint_add))},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
            if(invalid)Text(stringResource(R.string.catalog_error),color=MaterialTheme.colorScheme.error)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){for(k in ProductKind.entries)FilterChip(selected=kind==k.name,enabled=!fixedSurface||kind==k.name,onClick={if(kind!=k.name){productIdentity="";if(name==defaultPaintName||name==defaultPrimerName)name=if(k==ProductKind.PAINT)defaultPaintName else defaultPrimerName};kind=k.name;selected=ArrayList(selected.filter{i->other.none{it.kind==k&&i in it.surfaces}})},label={Text(stringResource(kindLabel(k)))})}
            CatalogPicker(setOf(if(kind==ProductKind.PAINT.name)CatalogKind.PAINT else CatalogKind.PRIMER)){v->
                name=v.displayName.take(80);rgb=v.color.removePrefix("#").ifBlank{"FFFFFF"}
                productIdentity=CatalogIdentityCodec.encode(CatalogIdentity.from(v).let{if(v.color.isBlank())it.copy(barcode="")else it})
                shadeBrand="";shadeCode="";shadeName=""
                rate=v.rate;rateUnit=RateUnit.M2_PER_L.name
                packageVolumes=arrayListOf(v.volume);packagePrices=arrayListOf(v.price)
            }
            OutlinedTextField(name,{if(name!=it)productIdentity="";name=it},label={Text(stringResource(R.string.paint_product))},singleLine=true)
            OutlinedButton(onClick={paletteOpen=true}){Text(stringResource(R.string.palette_title))}
            if(shadeBrand.isNotEmpty())Text("$shadeBrand · $shadeCode · $shadeName")
            OutlinedTextField(rgb,{if(!rgb.equals(it,true))productIdentity="";rgb=it;shadeBrand="";shadeCode="";shadeName=""},label={Text(stringResource(R.string.paint_color))},singleLine=true)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                for(c in listOf(0xffffff,0xeeeecc,0xd7e3ef,0x8ba98a,0xd7a597,0x999999,0x333333)){
                    FilterChip(selected=rgb.equals(hex(c),true),onClick={if(!rgb.equals(hex(c),true))productIdentity="";rgb=hex(c);shadeBrand="";shadeCode="";shadeName=""},label={Canvas(Modifier.size(22.dp)){drawRect(Color(0xff000000.toInt() or c))}})
                }
            }
            FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){for(i in available)FilterChip(selected=i in selected,onClick={selected=ArrayList(if(i in selected)selected.filter{it!=i}else selected+i)},label={Text(names[i]?:i.toString())},enabled=i in selected || other.none{it.kind.name==kind && i in it.surfaces})}
            Text(stringResource(R.string.paint_assignment_rule),style=MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.paint_coats)+": "+coats+" · "+stringResource(R.string.paint_rate)+": "+rate+" "+(if(rateUnit==RateUnit.M2_PER_L.name)"m²/L" else "L/m²")+" · "+stringResource(R.string.tile_reserve)+": "+reserve+"%")
            Text(stringResource(R.string.paint_packages)+": "+packageVolumes.joinToString(" / ")+" L")
            OutlinedButton(onClick={advanced=!advanced},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.repair_advanced)+(if(advanced)" −" else " +"))}
            if(advanced){
            OutlinedTextField(coats,{coats=it},label={Text(stringResource(R.string.paint_coats))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
            FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){for(u in RateUnit.entries)FilterChip(selected=rateUnit==u.name,onClick={rateUnit=u.name},label={Text(if(u==RateUnit.M2_PER_L)"m²/L" else "L/m²")})}
            OutlinedTextField(rate,{rate=it},label={Text(stringResource(R.string.paint_rate))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
            OutlinedTextField(reserve,{reserve=it},label={Text(stringResource(R.string.tile_reserve))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
            Text(stringResource(R.string.paint_packages),style=MaterialTheme.typography.titleSmall)
            for(i in packageVolumes.indices){
                Row(horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                    OutlinedTextField(packageVolumes[i],{v->if(packageVolumes[i]!=v)productIdentity="";packageVolumes=ArrayList(packageVolumes).also{it[i]=v}},
                        label={Text(stringResource(R.string.paint_package_volume))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),modifier=Modifier.weight(1f))
                    OutlinedTextField(packagePrices[i],{v->packagePrices=ArrayList(packagePrices).also{it[i]=v}},
                        label={Text(stringResource(R.string.tile_price))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),modifier=Modifier.weight(1f))
                    TextButton(enabled=packageVolumes.size>1,onClick={
                        productIdentity=""
                        packageVolumes=ArrayList(packageVolumes.filterIndexed{j,_->j!=i})
                        packagePrices=ArrayList(packagePrices.filterIndexed{j,_->j!=i})
                    }){Text("−")}
                }
            }
            OutlinedButton(enabled=packageVolumes.size<12,onClick={
                productIdentity=""
                packageVolumes=ArrayList(packageVolumes+"")
                packagePrices=ArrayList(packagePrices+"0")
            }){Text(stringResource(R.string.paint_add_package))}
            Text(stringResource(R.string.paint_price_note),style=MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){for(g in Goal.entries)FilterChip(selected=goal==g.name,onClick={goal=g.name},label={Text(stringResource(if(g==Goal.COST)R.string.paint_min_cost else R.string.paint_min_leftover))})}
            }
        }
    },confirmButton={TextButton(enabled=selected.isNotEmpty(),onClick={
        try{
            val color=rgb.trim().removePrefix("#");require(color.matches(Regex("[0-9a-fA-F]{6}")))
            val packages=packageVolumes.indices.map{i->Can(pd(packageVolumes[i]).movePointRight(3).longValueExact(),pd(packagePrices[i]))}
            val k=ProductKind.valueOf(kind)
            require(selected.all{it in available} && other.filter{it.kind==k}.none{c->c.surfaces.any{it in selected}})
            save(Coating(name.trim().ifBlank{if(k==ProductKind.PAINT)defaultPaintName else defaultPrimerName},color.toInt(16),k,selected.sorted(),coats.toInt(),pd(rate),RateUnit.valueOf(rateUnit),pd(reserve),packages,Goal.valueOf(goal),if(shadeBrand.isEmpty())null else ShadeRef(shadeBrand,shadeCode,shadeName,color.toInt(16)),productIdentity.takeIf{it.isNotBlank()}?.let(CatalogIdentityCodec::decode)))
        }catch(_:Exception){invalid=true}
    }){Text(stringResource(R.string.save))}},dismissButton={TextButton(onClick=close){Text(stringResource(R.string.cancel))}})
    if(paletteOpen)PaintPaletteDialog({paletteOpen=false}){shade->
        productIdentity="";rgb=hex(shade.rgb);shadeBrand=shade.manufacturer;shadeCode=shade.code;shadeName=shade.name
        if(name.isBlank())name=shade.manufacturer
        paletteOpen=false
    }
}
private data class PaintBounds(val x:Double,val y:Double,val w:Double,val h:Double)
private fun paintBounds(s:PaintSurface):PaintBounds?{
    val all=s.shapes.flatMap{it.shell};if(all.isEmpty())return null
    val x=all.minOf{it.x};val y=all.minOf{it.y};return PaintBounds(x,y,all.maxOf{it.x}-x,all.maxOf{it.y}-y)
}
@Composable private fun PaintPreview(s:PaintSurface,rgb:Int,modifier:Modifier,marks:List<OpeningMark>){
    var zoom by remember(s){mutableFloatStateOf(1f)};var pan by remember(s){mutableStateOf(Offset.Zero)}
    val b=remember(s){paintBounds(s)}
    Canvas(modifier.pointerInput(s){detectTransformGestures{centroid,delta,z,_->val old=zoom;zoom=(zoom*z).coerceIn(.5f,15f);val center=Offset(size.width/2f,size.height/2f);pan=(pan+center-centroid)*(zoom/old)+centroid-center+delta}}){
        if(b==null)return@Canvas
        val scale=minOf((size.width-16.dp.toPx()).coerceAtLeast(1f)/b.w,(size.height-16.dp.toPx()).coerceAtLeast(1f)/b.h)*zoom
        fun p(v:PaintPoint)=Offset(((v.x-b.x-b.w/2)*scale).toFloat()+center.x+pan.x,((v.y-b.y-b.h/2)*scale).toFloat()+center.y+pan.y)
        for(shape in s.shapes){val path=Path().apply{fillType=PathFillType.EvenOdd;for(ring in listOf(shape.shell)+shape.holes){ring.forEachIndexed{i,v->val a=p(v);if(i==0)moveTo(a.x,a.y)else lineTo(a.x,a.y)};close()}}
            drawPath(path,Color(0xff000000.toInt() or rgb));drawPath(path,Color(0xff53636a),style=Stroke(1.dp.toPx()))
        }
        drawOpeningMarks(marks){x,y->p(PaintPoint(x,y))}
    }
}
private fun drawFit(c:android.graphics.Canvas,line:String,x:Float,y:Float,width:Float,paint:Paint){
    paint.textSize=11f
    while(paint.measureText(line)>width&&paint.textSize>7)paint.textSize-=.5f
    c.save();c.clipRect(x,y-14,x+width,y+4);c.drawText(line,x,y,paint);c.restore()
}
internal fun drawPaintPage(c:android.graphics.Canvas,s:PaintSurface,rgb:Int,title:String,label:String,rows:List<String>,w:Int,h:Int,marks:List<OpeningMark> = emptyList()){
    c.drawColor(android.graphics.Color.WHITE)
    val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.BLACK;textSize=16f}
    c.drawText("RenovateIt — "+title+" · "+label,24f,30f,paint)
    rows.forEachIndexed{i,line->drawFit(c,line,24f,50f+i*16f,w-48f,paint)}
    val b=paintBounds(s)?:return
    val top=62f+rows.size*16f;val scale=minOf((w-48.0)/b.w,(h-top-24.0)/b.h)
    for(shape in s.shapes){
        val path=android.graphics.Path().apply{fillType=android.graphics.Path.FillType.EVEN_ODD;for(ring in listOf(shape.shell)+shape.holes){ring.forEachIndexed{i,v->val x=(24+(v.x-b.x)*scale).toFloat();val y=(top+(v.y-b.y)*scale).toFloat();if(i==0)moveTo(x,y)else lineTo(x,y)};close()}}
        paint.style=Paint.Style.FILL;paint.color=0xff000000.toInt() or rgb;c.drawPath(path,paint)
        paint.style=Paint.Style.STROKE;paint.color=0xff53636a.toInt();paint.strokeWidth=.8f;c.drawPath(path,paint)
    }
    c.drawOpeningMarks(marks){x,y->android.graphics.PointF((24+(x-b.x)*scale).toFloat(),(top+(y-b.y)*scale).toFloat())}
}
