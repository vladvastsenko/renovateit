package fi.vladi.renovateit

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectDragGestures
import kotlin.math.*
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.database.ProjectRepository
import fi.vladi.renovateit.geometry.RoomPlan
import fi.vladi.renovateit.flooring.*
import fi.vladi.renovateit.settings.UnitSystem
import kotlinx.coroutines.*
import fi.vladi.renovateit.math.DecimalInput
import fi.vladi.renovateit.math.CatalogKind
import fi.vladi.renovateit.math.CatalogIdentity
import fi.vladi.renovateit.math.CatalogIdentityCodec
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat

private fun unit(u:UnitSystem)=if(u==UnitSystem.METRIC) 1000L else 25400L
private fun dim(n:Long,u:UnitSystem)=BigDecimal.valueOf(n).divide(BigDecimal.valueOf(unit(u)),7,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
private fun dec(s:String)=DecimalInput.parse(s)
private fun len(s:String,u:UnitSystem)=dec(s).multiply(BigDecimal.valueOf(unit(u))).setScale(0,RoundingMode.HALF_UP).longValueExact()
private fun areaFactor(u:UnitSystem)=if(u==UnitSystem.METRIC) BigDecimal.ONE else BigDecimal("0.09290304")
private fun areaInput(s:String,u:UnitSystem)=dec(s).multiply(areaFactor(u))
private fun materialLabel(m:FloorMaterial)=when(m){FloorMaterial.PARQUET->R.string.floor_parquet;FloorMaterial.LAMINATE->R.string.floor_laminate;FloorMaterial.VINYL->R.string.floor_vinyl}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun FlooringEditor(repository:ProjectRepository,roomId:String?,units:UnitSystem,initialMaterial:String = "LAMINATE") {
    val currency=LocalProjectMarket.current.currency
    var room by remember(roomId){mutableStateOf<RoomPlan?>(null)}
    var loaded by remember(roomId){mutableStateOf(roomId==null)}
    var busy by remember{mutableStateOf(false)}
    var failed by remember{mutableStateOf(false)}
    var notice by remember{mutableIntStateOf(0)}
    var productIdentity by rememberSaveable{mutableStateOf("")}
    var productKey by rememberSaveable{mutableStateOf("")}
    var cartonArea by rememberSaveable{mutableStateOf("")}
    fun productKeyOf(s:FloorSpec)="${s.material}/${s.length}/${s.width}/${s.perPack ?: ""}/${s.packAreaM2?.stripTrailingZeros()?.toPlainString().orEmpty()}"
    fun identityFor(s:FloorSpec)=productIdentity.takeIf{it.isNotBlank()&&productKey==productKeyOf(s)}?.let(CatalogIdentityCodec::decode)
    var shiftMode by rememberSaveable{mutableStateOf(false)}
    var params by rememberSaveable{mutableStateOf(true)}
    var cutsOpen by rememberSaveable{mutableStateOf(false)}
    var landscape by rememberSaveable{mutableStateOf(true)}
    var variants by remember{mutableStateOf<List<FloorResult>>(emptyList())}
    var index by remember{mutableIntStateOf(0)}
    var material by rememberSaveable{mutableStateOf(FloorMaterial.valueOf(initialMaterial).name)}
    var connection by rememberSaveable{mutableStateOf(Connection.CLICK.name)}
    var pattern by rememberSaveable{mutableStateOf(FloorPattern.ROWS.name)}
    // Canonical field order, all text survives rotation.
    var values by rememberSaveable(units){mutableStateOf<List<String>>(arrayListOf(
        "","","","",
        dim(10_000,units),dim(3000,units),dim(300_000,units),dim(50_000,units),"",
        dim(400_000,units),"0","0","0","8","10","0","0","0","0","0"))}
    val scope=rememberCoroutineScope()
    val context=LocalContext.current
    val locale=LocalConfiguration.current.locales[0]
    val nf=remember(locale){NumberFormat.getNumberInstance(locale).apply{maximumFractionDigits=3}}
    val r=variants.getOrNull(index)
    val title=stringResource(R.string.flooring)
    val rowLabel=stringResource(R.string.floor_row)
    val stockLabel=stringResource(R.string.floor_stock)
    val skirtingLabel=stringResource(R.string.floor_skirting)
    val wallLabel=stringResource(R.string.tile_wall,1).substringBeforeLast('1').trim()
    val cutLabel=stringResource(R.string.tile_cut_list)
    val warning=stringResource(R.string.floor_warning)
    val cutNote=stringResource(R.string.floor_cut_note)
    val unitLabel=if(units==UnitSystem.METRIC)"mm" else "in"
    val areaLabel=if(units==UnitSystem.METRIC)"m²" else "ft²"
    val lengthLabel=if(units==UnitSystem.METRIC)"m" else "ft"
    val variantRows=variants.map{q->listOfNotNull(
        stringResource(materialLabel(q.spec.material)),
        stringResource(R.string.floor_board_length)+" × "+stringResource(R.string.tile_width)+": "+dim(q.spec.length,units)+" × "+dim(q.spec.width,units)+" "+unitLabel,
        stringResource(R.string.floor_gap)+": "+dim(q.spec.gap,units)+" "+unitLabel,
        stringResource(R.string.tile_angle)+": "+nf.format(q.spec.angle)+"°",
        stringResource(R.string.floor_stock)+": "+q.stock,
        stringResource(R.string.tile_packs)+": "+q.packs,
        q.purchasedBoards?.let{stringResource(R.string.floor_purchased)+": "+it},
        stringResource(R.string.floor_reused)+": "+q.reused,
        stringResource(R.string.floor_area)+": "+nf.format(q.netM2/areaFactor(units).toDouble())+" "+areaLabel,
        stringResource(R.string.floor_underlay)+": "+nf.format(q.underlayM2/areaFactor(units).toDouble())+" "+areaLabel+" · "+q.underlayPacks+" "+stringResource(R.string.tile_packs),
        stringResource(R.string.floor_skirting)+": "+nf.format(q.skirtingM*(if(units==UnitSystem.METRIC)1.0 else 3.280839895))+" "+lengthLabel+" · "+q.skirtingPieces,
        stringResource(R.string.floor_short)+": "+q.short+" · "+stringResource(R.string.tile_narrow_count)+": "+q.narrow,
        if(q.spec.pattern==FloorPattern.ROWS)stringResource(R.string.floor_min_stagger)+": "+dim(q.spec.minStagger,units)+" "+unitLabel else null,
        if(q.spec.pattern==FloorPattern.ROWS)stringResource(R.string.floor_stagger_warning)+": "+q.staggerViolations else null,
        stringResource(R.string.tile_review)+": "+q.review,
        stringResource(R.string.tile_total)+" ("+currency+"): "+nf.format(q.total)
    )}
    val summary=variantRows.getOrNull(index).orEmpty()
    fun export(uri:android.net.Uri?,format:String) {
        val result=r?:return
        if(uri==null)return
        scope.launch {
            try { withContext(Dispatchers.IO) {
                val w=if(landscape)842 else 595; val h=if(landscape)595 else 842
                val stream=context.contentResolver.openOutputStream(uri)?:kotlin.error("No stream")
                stream.use{out->
                    if(format=="PDF") {
                        val doc=PdfDocument()
                        try {
                            for((variantIndex,variant) in variants.withIndex()){
                            val label=title+(if(variants.size>1)" · #"+(variantIndex+1)+(if(variantIndex==index)" ✓" else "") else "")
                            val page=doc.startPage(PdfDocument.PageInfo.Builder(w,h,doc.pages.size+1).create())
                            drawFloorPage(page.canvas,variant,label,variantRows[variantIndex],w,h,room.floorOpeningMarks())
                            doc.finishPage(page)
                            val perPage=((h-80)/16).coerceAtLeast(1)
                            for(group in variant.cuts.chunked(perPage)){
                                val p=doc.startPage(PdfDocument.PageInfo.Builder(w,h,doc.pages.size+1).create())
                                val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.BLACK;textSize=14f}
                                p.canvas.drawText(label+" · "+cutLabel+" · "+unitLabel,24f,28f,paint)
                                paint.textSize=9f;p.canvas.drawText(cutNote,24f,41f,paint)
                                paint.textSize=10f
                                for((j,c) in group.withIndex()){
                                    val piece=variant.pieces[c.pieceId-1]
                                    val line=rowLabel+" "+piece.row+" · #"+piece.id+" → "+stockLabel+" #"+c.stock+" · "+dim(c.length,units)+" × "+dim(piece.width,units)+" @ "+dim(c.from,units)+", "+dim(c.across,units)+" · "+(if(c.startLock)"L" else "-")+"/"+(if(c.endLock)"R" else "-")+(if(!piece.rectangular)" *" else "")
                                    p.canvas.drawText(line,24f,58f+j*16f,paint)
                                }
                                doc.finishPage(p)
                            }
                            for(group in variant.skirtingCuts.chunked(perPage)){
                                val p=doc.startPage(PdfDocument.PageInfo.Builder(w,h,doc.pages.size+1).create())
                                val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.BLACK;textSize=14f}
                                p.canvas.drawText(label+" · "+skirtingLabel+" · "+unitLabel,24f,28f,paint)
                                paint.textSize=10f
                                for((j,c) in group.withIndex()){
                                    val line=wallLabel+" "+(c.wall+1)+" @ "+roomLengthText(c.offset,units)+" "+roomLengthUnit(units)+" · "+dim(c.length,units)+" "+unitLabel+" → #"+c.stock+" @ "+dim(c.from,units)+" "+unitLabel
                                    p.canvas.drawText(line,24f,49f+j*16f,paint)
                                }
                                doc.finishPage(p)
                            }
                            }
                            doc.writeTo(out)
                        }finally{doc.close()}
                    }else{
                        val bmp=Bitmap.createBitmap(w*2,h*2,Bitmap.Config.ARGB_8888)
                        try {val c=android.graphics.Canvas(bmp);c.scale(2f,2f);drawFloorPage(c,result,title,summary,w,h,room.floorOpeningMarks())
                            check(bmp.compress(if(format=="PNG")Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG,95,out))
                        }finally{bmp.recycle()}
                    }
                }
            };if(format=="PDF")(context.applicationContext as RenovateApplication).completedAdEvent()}catch(e:CancellationException){throw e}catch(_:Exception){failed=true}
        }
    }
    val pdf=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")){export(it,"PDF")}
    val png=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")){export(it,"PNG")}
    val jpg=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")){export(it,"JPG")}
    LaunchedEffect(roomId){if(roomId!=null)try{room=repository.loadPlan(roomId);loaded=true}catch(e:CancellationException){throw e}catch(_:Exception){failed=true}}
    fun formSpec():FloorSpec {
        fun n(i:Int)=len(values[i],units)
        val herringbone=pattern==FloorPattern.HERRINGBONE.name
        return FloorSpec(n(2),n(3),n(4),n(5),n(6),n(7),if(herringbone || values[8].isBlank())0L else n(8),if(herringbone)0L else n(9),values[13].takeIf{it.isNotBlank()}?.toInt(),dec(values[14]),dec(values[15]),
            FloorMaterial.valueOf(material),Connection.valueOf(connection),FloorPattern.valueOf(pattern),
            dec(values[10]).toDouble(),n(11),n(12),areaInput(values[16],units),dec(values[17]),n(18),dec(values[19]),cartonArea.takeIf{it.isNotBlank()}?.let(::dec))
    }
    fun applySpec(s:FloorSpec) {
        cartonArea=s.packAreaM2?.toPlainString().orEmpty()
        val a=ArrayList(values);fun set(i:Int,v:Long){a[i]=dim(v,units)}
        set(2,s.length);set(3,s.width);set(4,s.gap);set(5,s.kerf);set(6,s.minEnd);set(7,s.minWidth);set(8,s.minStagger);set(9,s.stagger)
        a[10]=s.angle.toString();set(11,s.phase);set(12,s.crossPhase);a[13]=s.perPack?.toString().orEmpty();a[14]=s.reserve.toPlainString();a[15]=s.packPrice.toPlainString()
        a[16]=s.underlayPackM2.divide(areaFactor(units),10,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();a[17]=s.underlayPrice.toPlainString()
        set(18,s.skirtingLength);a[19]=s.skirtingPrice.toPlainString();values=a
        material=s.material.name;connection=s.connection.name;pattern=s.pattern.name
    }
    fun forgetCatalogPackaging() {
        if(productIdentity.isBlank())return
        // The published carton applies only to the selected board. Keep manually
        // entered carton coverage when there is no linked catalog product.
        cartonArea=""
        productIdentity=""
        productKey=""
    }
    fun changeField(i:Int,newValue:String) {
        val changedCatalogSize=i in 2..3 && productIdentity.isNotBlank() &&
            !fi.vladi.renovateit.flooring.sameFloorPackageFact(values[i],newValue)
        if(i in 2..3 || i==13) {
            if(!fi.vladi.renovateit.flooring.sameFloorPackageFact(values[i],newValue))
                forgetCatalogPackaging()
        }
        values=ArrayList(values).also{it[i]=newValue;if(changedCatalogSize)it[8]=""}
    }
    val minimumRequired=pattern==FloorPattern.ROWS.name &&
        material in setOf(FloorMaterial.LAMINATE.name,FloorMaterial.PARQUET.name)
    val minimumInRange=runCatching{len(values[8],units) in 0L..len(values[2],units)}.getOrDefault(false)
    val minimumReady=pattern!=FloorPattern.ROWS.name ||
        (if(values[8].isBlank())!minimumRequired else minimumInRange)
    val dimensionsReady=minimumReady&&(2..3).all{dimensionValid(values[it],units)}&&(roomId!=null||(0..1).all{dimensionValid(values[it],units,roomDimension=true)})
    fun calculate(compare:Boolean,overrideSpec:FloorSpec?=null){
        if(busy||(overrideSpec==null&&!dimensionsReady))return
        if(overrideSpec==null&&pattern==FloorPattern.HERRINGBONE.name&&runCatching{len(values[2],units)<=len(values[3],units)}.getOrDefault(false)){failed=false;return}
        busy=true;failed=false;notice=0
        scope.launch{
            try{
                val s=overrideSpec?:formSpec()
                val p=if(roomId==null) {
                    val w=roomLength(values[0],units);val h=roomLength(values[1],units);require(w>0 && h>0)
                    RoomPlan.rectangle(w,h,2_500_000)
                } else requireNotNull(room)
                variants=runInterruptible(Dispatchers.Default){if(compare)FloorEngine.compare(p,s) else listOf(FloorEngine.layout(p,s))}
                if(overrideSpec==null&&variants.isNotEmpty())(context.applicationContext as RenovateApplication).completedAdEvent()
                index=0;params=false
                if(overrideSpec!=null)applySpec(s)
            }catch(e:CancellationException){throw e}catch(_:Exception){failed=true}finally{busy=false}
        }
    }
    fun save(){
        val id=roomId?:return;val p=room?:return;val result=r?:return
        busy=true;scope.launch{
            try{repository.saveRoomCalculation(id,"flooring",FloorSavedCodec.encode(SavedFloor(result.spec,FloorSavedCodec.fingerprint(p),identityFor(result.spec))));notice=4}
            catch(e:CancellationException){throw e}catch(_:Exception){failed=true}finally{busy=false}
        }
    }
    fun restore(){
        val id=roomId?:return;val p=room?:return
        busy=true;scope.launch{
            try{val raw=repository.loadRoomCalculation(id,"flooring")
                if(raw==null){notice=2;return@launch}
                val saved=FloorSavedCodec.decode(raw);productIdentity=saved.product?.let(CatalogIdentityCodec::encode).orEmpty();productKey=productKeyOf(saved.spec);applySpec(saved.spec);variants=emptyList();params=true
                notice=if(saved.planHash==FloorSavedCodec.fingerprint(p))1 else 3
            }catch(e:CancellationException){throw e}catch(_:Exception){failed=true}finally{busy=false}
        }
    }
    if(!loaded){if(failed)Text(stringResource(R.string.operation_failed))else CircularProgressIndicator();return}
    if(roomId!=null && room==null){Text(stringResource(R.string.no_plan));return}
    Column(Modifier.fillMaxSize().padding(12.dp)){
        if(failed)Text(stringResource(R.string.invalid_plan),color=MaterialTheme.colorScheme.error)
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(notice!=0)Text(stringResource(when(notice){1->R.string.tile_restored;2->R.string.tile_not_saved;3->R.string.tile_stale;else->R.string.tile_saved}))
        if(params||r==null){
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
                Text(stringResource(R.string.units)+": "+if(roomId==null&&units==UnitSystem.METRIC) "cm / mm" else unitLabel)
                if(roomId!=null)OutlinedButton(onClick={restore()},enabled=!busy){Text(stringResource(R.string.tile_restore_saved))}
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    for(m in FloorMaterial.entries)FilterChip(selected=material==m.name,onClick={if(material!=m.name){forgetCatalogPackaging();material=m.name;values=ArrayList(values).also{it[8]=""}}},label={Text(stringResource(materialLabel(m)))},enabled=!busy)
                }
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    for(c in Connection.entries)FilterChip(selected=connection==c.name,onClick={connection=c.name;if(c==Connection.CLICK)pattern=FloorPattern.ROWS.name},label={Text(stringResource(if(c==Connection.CLICK)R.string.floor_click else R.string.floor_glue))},enabled=!busy)
                }
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    FilterChip(selected=pattern==FloorPattern.ROWS.name,onClick={pattern=FloorPattern.ROWS.name},label={Text(stringResource(R.string.tile_straight))},enabled=!busy)
                    FilterChip(selected=pattern==FloorPattern.HERRINGBONE.name,onClick={pattern=FloorPattern.HERRINGBONE.name},label={Text(stringResource(R.string.tile_herringbone))},enabled=!busy&&connection==Connection.GLUE.name)
                }
                Text(stringResource(R.string.floor_compatibility),style=MaterialTheme.typography.bodySmall,color=if(pattern==FloorPattern.HERRINGBONE.name&&runCatching{len(values[2],units)<=len(values[3],units)}.getOrDefault(false))MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                key(material){CatalogPicker(setOf(CatalogKind.valueOf(material)),!busy,false){v->
                    material=v.kind.name
                    cartonArea=v.packAreaM2
                    val selectedIdentity=CatalogIdentityCodec.encode(CatalogIdentity.from(v))
                    values=ArrayList(values).also{
                        it[2]=catalogDimension(v.length,units);it[3]=catalogDimension(v.width,units);it[13]=v.pack;it[15]=v.price
                        if(productIdentity!=selectedIdentity)it[8]=""
                    }
                    productIdentity=selectedIdentity;productKey="${material}/${len(values[2],units)}/${len(values[3],units)}/${values[13]}/${cartonArea.takeIf{it.isNotBlank()}?.let(::dec)?.stripTrailingZeros()?.toPlainString().orEmpty()}"
                }}
                if(productIdentity.isNotBlank()&&runCatching{productKey=="${material}/${len(values[2],units)}/${len(values[3],units)}/${values[13]}/${cartonArea.takeIf{it.isNotBlank()}?.let(::dec)?.stripTrailingZeros()?.toPlainString().orEmpty()}"}.getOrDefault(false))ConstructorCatalogMaterial(CatalogIdentityCodec.decode(productIdentity))
                ManualMaterialSize(values[3],values[2],R.string.tile_width,R.string.floor_board_length,units,!busy){a,b->
                    changeField(3,a);changeField(2,b)
                }
                if(pattern==FloorPattern.ROWS.name)OutlinedTextField(
                    values[8],{v->changeField(8,v)},
                    label={Text(stringResource(R.string.floor_min_stagger)+" ("+unitLabel+")"+if(minimumRequired)" *" else "")},
                    isError=values[8].isNotBlank() && dimensionValid(values[2],units) && !minimumInRange,
                    singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),
                    enabled=!busy,modifier=Modifier.fillMaxWidth()
                )
                val labels=listOf(R.string.room_dimension_width,R.string.paint_depth,R.string.floor_board_length,R.string.tile_width,R.string.floor_gap,R.string.tile_kerf,R.string.floor_min_end,R.string.floor_min_width,R.string.floor_min_stagger,R.string.floor_offset,R.string.tile_angle,R.string.tile_shift_x,R.string.tile_shift_y,R.string.floor_per_pack,R.string.tile_reserve,R.string.tile_price,R.string.floor_underlay_pack,R.string.floor_underlay_price,R.string.floor_skirting_length,R.string.floor_skirting_price)
                for(i in labels.indices){
                    if(i<2&&roomId!=null)continue
                    if(i==8 || (i==9&&pattern==FloorPattern.HERRINGBONE.name))continue
                    if(i<4)DimensionField(values[i],{v->changeField(i,v)},labels[i],units,listOf(4000L,3000L,1200L,200L)[i],!busy,roomDimension=i<2)
                    else OutlinedTextField(values[i],{v->changeField(i,v)},label={Text(stringResource(labels[i])+(if(i==16)" ("+areaLabel+")" else ""))},singleLine=true,keyboardOptions=if(i in 10..12)KeyboardOptions.Default else KeyboardOptions(keyboardType=KeyboardType.Decimal),enabled=!busy,modifier=Modifier.fillMaxWidth())
                    if(i==13)OutlinedTextField(cartonArea,{if(!fi.vladi.renovateit.flooring.sameFloorPackageFact(cartonArea,it))forgetCatalogPackaging();cartonArea=it},label={Text(stringResource(R.string.tile_packs)+" (m²)")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),enabled=!busy,modifier=Modifier.fillMaxWidth())
                    if(i==10)FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        for(a in listOf("0","45","90"))AssistChip(onClick={values=ArrayList(values).also{it[10]=a}},label={Text(a+"°")},enabled=!busy)
                    }
                }
            }
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                Button(onClick={calculate(false)},enabled=!busy&&dimensionsReady){Text(stringResource(R.string.tile_calculate))}
                OutlinedButton(onClick={calculate(true)},enabled=!busy&&dimensionsReady){Text(stringResource(R.string.tile_compare))}
            }
        }else{
            Column(Modifier.heightIn(max=if(compactWindow())80.dp else 180.dp).verticalScroll(rememberScrollState())){
                if(variants.size>1){
                    val options=variants.indices.toList()
                    val valid=options.filter{variants[it].valid}
                    if(valid.isNotEmpty()){
                        val balanced=valid.first()
                        val economical=valid.minWithOrNull(compareBy<Int>{variants[it].total}.thenBy{variants[it].packs}.thenBy{variants[it].stock})?:balanced
                        val fewerCuts=valid.minByOrNull{i->variants[i].pieces.count{it.length<variants[i].spec.length||it.width<variants[i].spec.width||!it.rectangular}}?:balanced
                        FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){for((id,label) in listOf(balanced to R.string.helper_balanced,economical to R.string.helper_economical,fewerCuts to R.string.helper_fewer_cuts))FilterChip(selected=index==id,onClick={index=id},label={Text(stringResource(label))},enabled=!busy)}
                    }
                }
                if(variants.size>1)FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    for(i in variants.indices)FilterChip(selected=i==index,onClick={index=i},label={Text("#"+(i+1)+" · "+variants[i].stock)},enabled=!busy)
                }
                if(!r.valid||r.review>0)Text(warning,color=MaterialTheme.colorScheme.error)
                summary.forEach{Text(it,style=MaterialTheme.typography.bodySmall)}
            }
            FloorCanvas(r,shiftMode,Modifier.weight(1f).fillMaxWidth(),room.floorOpeningMarks()){dx,dy->
                if(!busy){
                    val angle=r.spec.angle*PI/180
                    val x=(cos(angle)*dx+sin(angle)*dy).roundToLong()
                    val y=(-sin(angle)*dx+cos(angle)*dy).roundToLong()
                    val moved=r.spec.copy(phase=(r.spec.phase+x).coerceIn(-1_000_000_000L,1_000_000_000L),
                        crossPhase=(r.spec.crossPhase+y).coerceIn(-1_000_000_000L,1_000_000_000L))
                    calculate(false,moved)
                }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                Button(enabled=!busy,onClick={calculate(false,r.spec.quarterTurn())},modifier=Modifier.weight(1f)){Text("↻ "+stringResource(R.string.eq_rotate))}
                Text(nf.format(r.spec.angle)+"°",style=MaterialTheme.typography.titleMedium)
            }
            LayoutActions {
                OutlinedButton(enabled=!busy,onClick={shiftMode=!shiftMode}){Text(stringResource(if(shiftMode)R.string.pan_mode else R.string.floor_move_layout))}
                OutlinedButton(enabled=!busy,onClick={applySpec(r.spec);params=true;variants=emptyList()}){Text(stringResource(R.string.edit_plan))}
                if(roomId!=null)Button(enabled=!busy,onClick={save()}){Text(stringResource(R.string.save))}
                OutlinedButton(onClick={cutsOpen=true}){Text(cutLabel)}
                OutlinedButton(onClick={landscape=!landscape}){Text(if(landscape)"A4 ↔" else "A4 ↕")}
                OutlinedButton(onClick={pdf.launch("renovateit-floor.pdf")}){Text("PDF")}
                OutlinedButton(onClick={png.launch("renovateit-floor.png")}){Text("PNG")}
                OutlinedButton(onClick={jpg.launch("renovateit-floor.jpg")}){Text("JPG")}
            }
        }
    }
    if(cutsOpen&&r!=null)AlertDialog(onDismissRequest={cutsOpen=false},title={Text(cutLabel)},text={
        LazyColumn{item{Text(cutNote,style=MaterialTheme.typography.bodySmall)};items(r.cuts.size){i->val c=r.cuts[i];val p=r.pieces[c.pieceId-1]
            Text(rowLabel+" "+p.row+" · #"+p.id+" → "+stockLabel+" #"+c.stock+" · "+dim(c.length,units)+" × "+dim(p.width,units)+" "+unitLabel+" @ "+dim(c.from,units)+", "+dim(c.across,units)+(if(c.reused)" ↺" else ""))
        }
        if(r.skirtingCuts.isNotEmpty()){
            item{HorizontalDivider();Text(skirtingLabel,style=MaterialTheme.typography.titleMedium)}
            items(r.skirtingCuts.size){i->val c=r.skirtingCuts[i]
                Text(wallLabel+" "+(c.wall+1)+" @ "+roomLengthText(c.offset,units)+" "+roomLengthUnit(units)+" · "+dim(c.length,units)+" "+unitLabel+" → #"+c.stock+" @ "+dim(c.from,units)+" "+unitLabel)
            }
        }
        }
    },confirmButton={RenovateBackButton(onClick={cutsOpen=false})})
}
private data class FloorBounds(val x:Double,val y:Double,val w:Double,val h:Double)
private fun bounds(r:FloorResult):FloorBounds{
    val all=r.outline.flatMap{it.shell};val x=all.minOf{it.x};val y=all.minOf{it.y}
    return FloorBounds(x,y,all.maxOf{it.x}-x,all.maxOf{it.y}-y)
}
private fun boardColor(p:BoardPiece)=if(p.short||p.narrow)0xffe6a196.toInt() else if(!p.rectangular)0xffe6ce9d.toInt() else if(p.row%2==0)0xffc7a781.toInt() else 0xffddc5a5.toInt()
@Composable private fun FloorCanvas(r:FloorResult,shiftMode:Boolean,modifier:Modifier,marks:List<OpeningMark>,onShift:(Double,Double)->Unit){
    var zoom by remember(r){mutableFloatStateOf(1f)};var pan by remember(r){mutableStateOf(Offset.Zero)}
    val b=remember(r){bounds(r)}
    val latestShift by rememberUpdatedState(onShift)
    val gesture=if(shiftMode)Modifier.pointerInput(r){
        var delta=Offset.Zero
        detectDragGestures(onDragStart={delta=Offset.Zero},onDragEnd={
            val scale=minOf((size.width-16.dp.toPx()).coerceAtLeast(1f)/b.w,(size.height-16.dp.toPx()).coerceAtLeast(1f)/b.h)*zoom
            if(delta.getDistance()>0)latestShift(delta.x/scale,delta.y/scale)
        }){change,move->change.consume();delta+=move}
    }else Modifier.pointerInput(r){detectTransformGestures{centroid,delta,z,_->val old=zoom;zoom=(zoom*z).coerceIn(.5f,15f);val center=Offset(size.width/2f,size.height/2f);pan=(pan+center-centroid)*(zoom/old)+centroid-center+delta}}
    Canvas(modifier.then(gesture)){
        val scale=minOf((size.width-16.dp.toPx()).coerceAtLeast(1f)/b.w,(size.height-16.dp.toPx()).coerceAtLeast(1f)/b.h)*zoom
        fun p(v:FloorPoint)=Offset(((v.x-b.x-b.w/2)*scale).toFloat()+center.x+pan.x,((v.y-b.y-b.h/2)*scale).toFloat()+center.y+pan.y)
        fun path(s:FloorShape)=Path().apply{fillType=PathFillType.EvenOdd;for(ring in listOf(s.shell)+s.holes){ring.forEachIndexed{i,v->val a=p(v);if(i==0)moveTo(a.x,a.y)else lineTo(a.x,a.y)};close()}}
        val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.BLACK;textSize=10.dp.toPx();textAlign=Paint.Align.CENTER}
        for(piece in r.pieces){val shape=path(piece.shape);drawPath(shape,Color(boardColor(piece)));drawPath(shape,Color(0xff796755),style=Stroke(.6.dp.toPx()));val box=shape.getBounds();val label="${piece.row}.${piece.id}";if(box.width>paint.measureText(label)+4&&box.height>paint.textSize+4)drawContext.canvas.nativeCanvas.drawText(label,box.center.x,box.center.y,paint)}
        drawOpeningMarks(marks){x,y->p(FloorPoint(x,y))}
    }
}
internal fun drawFloorPage(c:android.graphics.Canvas,r:FloorResult,title:String,rows:List<String>,w:Int,h:Int,marks:List<OpeningMark> = emptyList()){
    c.drawColor(android.graphics.Color.WHITE)
    val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.BLACK;textSize=16f}
    c.drawText("RenovateIt — "+title,24f,30f,paint)
    val split=(rows.size+1)/2;val cw=(w-48f)/2
    rows.forEachIndexed{i,s->val x=24f+(i/split)*cw;val y=50f+(i%split)*15f;paint.textSize=11f;while(paint.measureText(s)>cw-6&&paint.textSize>7)paint.textSize-=.5f;c.save();c.clipRect(x,y-12,x+cw-3,y+4);c.drawText(s,x,y,paint);c.restore()}
    val top=58f+split*15f;val b=bounds(r);val scale=minOf((w-48)/b.w,(h-top-24)/b.h)
    fun path(s:FloorShape)=android.graphics.Path().apply{fillType=android.graphics.Path.FillType.EVEN_ODD;for(ring in listOf(s.shell)+s.holes){ring.forEachIndexed{i,v->val x=(24+(v.x-b.x)*scale).toFloat();val y=(top+(v.y-b.y)*scale).toFloat();if(i==0)moveTo(x,y)else lineTo(x,y)};close()}}
    for(p in r.pieces){val path=path(p.shape);paint.style=Paint.Style.FILL;paint.color=boardColor(p);c.drawPath(path,paint);paint.style=Paint.Style.STROKE;paint.color=0xff796755.toInt();paint.strokeWidth=.5f;c.drawPath(path,paint);paint.style=Paint.Style.FILL;paint.color=android.graphics.Color.BLACK;paint.textSize=8f;val box=android.graphics.RectF();path.computeBounds(box,true);val label="${p.row}.${p.id}";if(box.width()>paint.measureText(label)+4&&box.height()>10)c.drawText(label,box.left+2,box.centerY(),paint)}
    c.drawOpeningMarks(marks){x,y->android.graphics.PointF((24+(x-b.x)*scale).toFloat(),(top+(y-b.y)*scale).toFloat())}
}
