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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.database.ProjectRepository
import fi.vladi.renovateit.geometry.RoomPlan
import fi.vladi.renovateit.tiles.*
import fi.vladi.renovateit.settings.UnitSystem
import kotlinx.coroutines.*
import fi.vladi.renovateit.math.DecimalInput
import fi.vladi.renovateit.math.CatalogKind
import fi.vladi.renovateit.math.TileUse
import fi.vladi.renovateit.math.CatalogIdentity
import fi.vladi.renovateit.math.CatalogIdentityCodec
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import androidx.compose.ui.platform.LocalConfiguration

private fun unitFactor(u:UnitSystem)=if(u==UnitSystem.METRIC) 1000L else 25400L
private fun decimal(s:String)=DecimalInput.parse(s)
private fun length(s:String,u:UnitSystem)=decimal(s).multiply(BigDecimal.valueOf(unitFactor(u))).setScale(0,RoundingMode.HALF_UP).longValueExact()
private fun inputLength(mm:Long,u:UnitSystem)=BigDecimal.valueOf(mm*1000).divide(BigDecimal.valueOf(unitFactor(u)),7,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun TileEditor(repository:ProjectRepository, roomId:String?, units:UnitSystem,initialSurface:Int = -1,initialWalls:List<Int> = emptyList()) {
    val currency=LocalProjectMarket.current.currency
    var room by remember(roomId) { mutableStateOf<RoomPlan?>(null) }
    var loaded by remember(roomId) { mutableStateOf(roomId==null) }
    var savedNotice by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var productIdentity by rememberSaveable{mutableStateOf("")}
    var productUse by rememberSaveable{mutableStateOf(TileUse.BOTH.name)}
    var quickFloor by rememberSaveable{mutableStateOf(true)}
    var productKey by rememberSaveable{mutableStateOf("")}
    fun productKeyOf(s:TileSpec)="${s.width}/${s.height}/${s.perPack}"
    fun identityFor(s:TileSpec)=productIdentity.takeIf{it.isNotBlank()&&productKey==productKeyOf(s)}?.let(CatalogIdentityCodec::decode)
    var surfaceW by rememberSaveable(units) { mutableStateOf("") }
    var surfaceH by rememberSaveable(units) { mutableStateOf("") }
    var tileW by rememberSaveable(units) { mutableStateOf("") }
    var tileH by rememberSaveable(units) { mutableStateOf("") }
    var joint by rememberSaveable(units) { mutableStateOf(inputLength(3,units)) }
    var kerf by rememberSaveable(units) { mutableStateOf(inputLength(3,units)) }
    var narrow by rememberSaveable(units) { mutableStateOf(inputLength(100,units)) }
    var pack by rememberSaveable { mutableStateOf("4") }
    var reserve by rememberSaveable { mutableStateOf("10") }
    var price by rememberSaveable { mutableStateOf("0") }
    var shiftX by rememberSaveable { mutableStateOf("0") }
    var shiftY by rememberSaveable { mutableStateOf("0") }
    var angle by rememberSaveable { mutableStateOf("0") }
    var centered by rememberSaveable { mutableStateOf(true) }
    var fromFloor by rememberSaveable(roomId,initialSurface){mutableStateOf(false)}
    var fromWall by rememberSaveable(roomId,initialSurface){mutableStateOf(false)}
    var rightWall by rememberSaveable(roomId,initialSurface){mutableStateOf(false)}
    var pattern by rememberSaveable { mutableStateOf(TilePattern.STRAIGHT.name) }
    var edge by rememberSaveable(roomId,initialSurface) { mutableIntStateOf(initialSurface) }
    var groupWalls by rememberSaveable(roomId,initialSurface){mutableStateOf<List<Int>>(ArrayList(initialWalls))}
    var variants by remember { mutableStateOf<List<LayoutResult>>(emptyList()) }
    var chosen by remember { mutableIntStateOf(0) }
    var wallVariants by remember { mutableStateOf<List<List<Pair<Int,LayoutResult>>>>(emptyList()) }
    var wallView by remember { mutableIntStateOf(0) }
    var showCuts by rememberSaveable { mutableStateOf(false) }
    var shiftMode by rememberSaveable { mutableStateOf(false) }
    var groutKey by rememberSaveable { mutableStateOf("") }
    var groutOpen by rememberSaveable { mutableStateOf(false) }
    var wetConflict by remember { mutableStateOf(false) }
    var roomWet by remember(roomId){mutableStateOf(RoomWetSelection.EMPTY)}
    val groutChoice=remember(groutKey){groutKey.takeIf{it.isNotEmpty()}?.let{runCatching{GroutCatalogue.decode(it)}.getOrNull()}}
    val groutLabels=groutChoice?.let(GroutCatalogue::labels).orEmpty()
    var params by rememberSaveable { mutableStateOf(true) }
    val scope=rememberCoroutineScope()
    val context=LocalContext.current
    val locale=LocalConfiguration.current.locales[0]
    val nf=remember(locale){NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits=3 }}
    val allWalls=edge==-3 && roomId!=null
    val wallMode=roomId!=null&&(edge>=0||allWalls)
    val tileFloor=if(roomId==null)quickFloor else !wallMode
    val unsuitable=productIdentity.isNotBlank()&&!TileUse.valueOf(productUse).allows(tileFloor)
    fun clearProduct(){productIdentity="";productKey="";productUse=TileUse.BOTH.name;tileW="";tileH="";pack="4";price="0";variants=emptyList();wallVariants=emptyList()}
    val floorStart=!tileFloor&&fromFloor
    val wallStartAvailable=!tileFloor&&pattern!=TilePattern.HERRINGBONE.name
    val wallStart=wallStartAvailable&&fromWall
    val wallGroup=wallVariants.getOrNull(chosen).orEmpty()
    val result=if(allWalls)wallGroup.getOrNull(wallView)?.second else variants.getOrNull(chosen)
    val targetWalls=if(allWalls)groupWalls.ifEmpty{room?.vertices?.indices?.toList().orEmpty()} else if(edge>=0)listOf(edge)else emptyList()
    val allWallsLabel=if(targetWalls.size==room?.vertices?.size)stringResource(R.string.room_all_walls)else targetWalls.joinToString(", "){(it+1).toString()}.let{stringResource(R.string.room_selected_walls,targetWalls.size)+" · "+it}
    val wallStartLabel=stringResource(R.string.tile_from_wall)
    val leftLabel=stringResource(R.string.tile_wall_side_left)
    val rightLabel=stringResource(R.string.tile_wall_side_right)
    fun edgeStartLabel(p:Placement) = "$wallStartLabel · ${if(p.fromRight) rightLabel else leftLabel}"
    val floorStartLabel=stringResource(R.string.tile_from_floor)
    val exportTitle=stringResource(R.string.tiles)
    val cutTitle=stringResource(R.string.tile_cut_list)
    val stockLabel=stringResource(R.string.tile_stock)
    val reviewLabel=stringResource(R.string.tile_review)
    val unitLabel=if(units==UnitSystem.METRIC) "mm" else "in"
    val surfaceLabel=if(roomId==null) stringResource(R.string.tiles) else if(allWalls) allWallsLabel else if(edge<0) stringResource(R.string.tile_floor) else stringResource(R.string.tile_wall,edge+1)
    val rowsFor: @Composable (LayoutResult,String)->List<String> = { it, face -> listOf(face+" · "+unitLabel,
        stringResource(R.string.tile_width)+" × "+stringResource(R.string.tile_height)+": "+formatDimension(it.spec.width,units)+" × "+formatDimension(it.spec.height,units),
        stringResource(R.string.tile_joint)+": "+formatDimension(it.spec.joint,units),
        stringResource(R.string.tile_kerf)+": "+formatDimension(it.spec.kerf,units),
        stringResource(R.string.tile_angle)+": "+nf.format(it.placement.angle),
        stringResource(R.string.tile_reserve)+": "+nf.format(it.spec.reserve)+"%",
        stringResource(R.string.tile_per_pack)+": "+it.spec.perPack,
        stringResource(R.string.tile_price)+" ("+currency+"): "+nf.format(it.spec.packPrice),stringResource(R.string.tile_full)+": "+it.full,stringResource(R.string.tile_cut)+": "+it.trimmed,
        stringResource(R.string.tile_stock)+": "+it.stock,stringResource(R.string.tile_packs)+": "+it.packs,
        stringResource(R.string.tile_purchased)+": "+it.purchasedTiles,stringResource(R.string.tile_total)+" ("+currency+"): "+nf.format(it.price),
        stringResource(R.string.tile_review)+": "+it.reviewPieces,stringResource(R.string.tile_narrow_limit)+": "+formatDimension(it.spec.narrow,units),
        stringResource(R.string.tile_narrow_count)+": "+it.narrow)+(if(it.placement.fromWall)listOf(edgeStartLabel(it.placement))else emptyList())+(if(it.placement.floorAnchor!=null)listOf(floorStartLabel)else emptyList())+(if(it.belowHalf>0)listOf(stringResource(R.string.tile_half_warning)+": "+it.belowHalf)else emptyList())+groutLabels }
    val variantRows=variants.map{rowsFor(it,surfaceLabel)}
    val wallRows=wallVariants.map{group->group.map{(i,r)->rowsFor(r,stringResource(R.string.tile_wall,i+1))}}
    val exportRows=if(allWalls)wallRows.getOrNull(chosen)?.getOrNull(wallView).orEmpty() else variantRows.getOrNull(chosen).orEmpty()
    val wallLabels=room?.vertices?.indices?.map{stringResource(R.string.tile_wall,it+1)}.orEmpty()
    var landscape by rememberSaveable { mutableStateOf(true) }
    val (pdf,png,jpg)=tileExportLaunchers(result,units,room,edge,allWalls,wallView,chosen,
        wallGroup,wallVariants,variants,wallLabels,wallRows,variantRows,exportRows,exportTitle,landscape,scope){error=true}
    LaunchedEffect(roomId) {
        if(roomId!=null) try { room=repository.loadPlan(roomId);roomWet=roomWetSelection(repository.currentCalculations(roomId));loaded=true } catch(e:CancellationException){throw e} catch(_:Exception){error=true}
    }
    fun restoreSaved() {
        val id=roomId ?: return
        val current=room ?: return
        val surface=edge
        busy=true;error=false;savedNotice=0
        scope.launch {
            try {
                val stored=repository.loadTileCalculation(id,if(allWalls)targetWalls.first() else surface)
                if(stored==null) { savedNotice=2;return@launch }
                val saved=TileSavedCodec.decode(stored)
                productIdentity=saved.product?.let(CatalogIdentityCodec::encode).orEmpty();productKey=productKeyOf(saved.spec);productUse=saved.product?.let{identity->
                    (context.applicationContext as RenovateApplication).settings.catalogSnapshot().firstOrNull{it.id==identity.id}?.tileUse?.name
                }?:TileUse.BOTH.name
                fun f(v:Long)=BigDecimal.valueOf(v).divide(BigDecimal.valueOf(unitFactor(units)),7,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
                val s=saved.spec;val p=saved.placement
                groutKey=saved.grout?.let(GroutCatalogue::encode).orEmpty()
                tileW=f(s.width);tileH=f(s.height);joint=f(s.joint);kerf=f(s.kerf);narrow=f(s.narrow)
                pack=s.perPack.toString();reserve=s.reserve.toPlainString();price=s.packPrice.toPlainString()
                shiftX=f(p.shiftX);shiftY=f(p.shiftY);angle=p.angle.toString();centered=p.centered;pattern=p.pattern.name;fromFloor=p.floorAnchor!=null;fromWall=p.fromWall;rightWall=p.fromRight;shiftMode=false
                variants=emptyList();params=true
                savedNotice=if(saved.planHash==TileSavedCodec.fingerprint(current)) 1 else 3
            } catch(e:CancellationException){throw e} catch(_:Exception){error=true}
            finally{busy=false}
        }
    }
    fun saveSelected(value:LayoutResult) {
        val id=roomId ?: return
        val current=room ?: return
        val surface=edge
        busy=true;error=false;savedNotice=0;wetConflict=false
        scope.launch {
            try {
                val records=repository.currentCalculations(id)
                val currentWet=roomWetSelection(records)
                val requestedBrand=groutChoice?.let{GroutCatalogue.family(it).brand}
                if(requestedBrand!=null&&!currentWet.allows(requestedBrand)){wetConflict=true;return@launch}
                if(allWalls){
                    require(wallGroup.isNotEmpty())
                    val values=wallGroup.associate{(i,r)->i to TileSavedCodec.encode(SavedTile(r.spec,r.placement,TileSavedCodec.fingerprint(current),groutChoice,null,identityFor(r.spec)))}
                    repository.saveWallTiles(id,values);roomWet=roomWetSelection(repository.currentCalculations(id));savedNotice=4;return@launch
                }
                val payload=TileSavedCodec.encode(SavedTile(value.spec,value.placement,TileSavedCodec.fingerprint(current),groutChoice,null,identityFor(value.spec)))
                repository.saveTileCalculation(id,surface,payload);roomWet=roomWetSelection(repository.currentCalculations(id));savedNotice=4
            } catch(e:CancellationException){throw e} catch(_:Exception){error=true}
            finally{busy=false}
        }
    }
    val dimensionsReady=listOf(tileW,tileH).all{dimensionValid(it,units)}&&(roomId!=null||listOf(surfaceW,surfaceH).all{dimensionValid(it,units,roomDimension=true)})
    fun calculate(compare:Boolean, overridePlacement:Placement?=null) {
        if(busy || unsuitable || !dimensionsReady) return
        if(pattern==TilePattern.HERRINGBONE.name&&runCatching{length(tileW,units)==length(tileH,units)}.getOrDefault(false)){error=false;return}
        if(groutChoice?.let{!roomWet.allows(GroutCatalogue.family(it).brand)}==true){wetConflict=true;return}
        busy=true;error=false;savedNotice=0;variants=emptyList();wallVariants=emptyList()
        scope.launch {
            try {
                val spec=TileSpec(length(tileW,units),length(tileH,units),length(joint,units),length(kerf,units),length(narrow,units),
                    pack.toInt(),decimal(reserve),decimal(price))
                val p=room
                val w=if(roomId==null) roomLength(surfaceW,units) else 0L
                val h=if(roomId==null) roomLength(surfaceH,units) else 0L
                val placement=overridePlacement ?: if(floorStart||wallStart)Placement(TilePattern.valueOf(pattern),centered=true,
                    floorAnchor=if(floorStart) (if(roomId==null) h else requireNotNull(p).wallHeight) else null,fromLeft=wallStart&&!rightWall,fromRight=wallStart&&rightWall)
                    else Placement(TilePattern.valueOf(pattern),decimal(angle).toDouble(),length(shiftX,units),length(shiftY,units),centered)
                if(allWalls){
                    val plan=requireNotNull(p)
                    val computed=runInterruptible(Dispatchers.Default){
                        val surfaces=targetWalls.map{it to TileSurface.wall(plan,it)}.filter{it.second.area>0}
                        require(surfaces.isNotEmpty())
                        val placements=if(compare)TileEngine.compare(surfaces.first().second,spec,placement,wall=true).map{it.placement}else listOf(placement)
                        placements.map{pos->surfaces.map{(i,g)->i to TileEngine.layout(g,spec,pos)}}.sortedWith(compareBy<List<Pair<Int,LayoutResult>>>{it.sumOf{v->v.second.narrow}}.thenBy{it.sumOf{v->v.second.belowHalf}}.thenBy{it.sumOf{v->v.second.packs}}.thenBy{it.sumOf{v->v.second.stock}})
                    }
                    wallVariants=computed;variants=computed.map{it.first().second};chosen=0;wallView=0;params=false
                    if(overridePlacement==null)(context.applicationContext as RenovateApplication).completedAdEvent()
                    return@launch
                }
                val computed=runInterruptible(Dispatchers.Default) {
                    val surface=if(roomId==null) TileSurface.rectangle(w.toDouble(),h.toDouble()) else if(edge<0) TileSurface.floor(requireNotNull(p)) else TileSurface.wall(requireNotNull(p),edge)
                    if(compare) TileEngine.compare(surface,spec,placement,wall=!tileFloor) else listOf(TileEngine.layout(surface,spec,placement))
                }
                variants=computed
                chosen=0;params=false
                if(overridePlacement==null)(context.applicationContext as RenovateApplication).completedAdEvent()
                overridePlacement?.let { shiftX=BigDecimal.valueOf(it.shiftX).divide(BigDecimal.valueOf(unitFactor(units)),7,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(); shiftY=BigDecimal.valueOf(it.shiftY).divide(BigDecimal.valueOf(unitFactor(units)),7,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(); angle=it.angle.toString(); centered=it.centered; pattern=it.pattern.name }
            } catch(e:CancellationException){throw e} catch(_:Exception){error=true}
            finally {busy=false}
        }
    }
    if(!loaded) { if(error) Text(stringResource(R.string.operation_failed)) else CircularProgressIndicator();return }
    if(roomId!=null && room==null) { Text(stringResource(R.string.no_plan));return }
    // Keep the large form and preview in separate composable methods. Combining
    // them with state and export registration produced invalid DEX in release.
    tileEditorFrame(params,result,notice={
        if(wetConflict)Text(stringResource(R.string.wet_mix),color=MaterialTheme.colorScheme.error)
        if(error) Text(stringResource(R.string.invalid_plan),color=MaterialTheme.colorScheme.error)
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(savedNotice!=0) Text(stringResource(when(savedNotice){1->R.string.tile_restored;2->R.string.tile_not_saved;3->R.string.tile_stale;else->R.string.tile_saved}))
    },form={
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.units)+": "+if(roomId==null&&units==UnitSystem.METRIC) "cm / mm" else unitLabel)
                if(roomId==null) {
                    Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        FilterChip(selected=quickFloor,onClick={quickFloor=true;fromFloor=false},enabled=!busy,label={Text(stringResource(R.string.tile_floor))})
                        FilterChip(selected=!quickFloor,onClick={quickFloor=false},enabled=!busy,label={Text(stringResource(R.string.catalog_tile_walls))})
                    }
                    DimensionField(surfaceW,{surfaceW=it},if(quickFloor)R.string.room_dimension_width else R.string.tile_surface_w,units,4000,!busy,modifier=Modifier.fillMaxWidth().testTag("tileSurfaceWidth"),roomDimension=true)
                    DimensionField(surfaceH,{surfaceH=it},if(quickFloor)R.string.paint_depth else R.string.tile_surface_h,units,3000,!busy,modifier=Modifier.fillMaxWidth().testTag("tileSurfaceHeight"),roomDimension=true)
                } else {
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                        FilterChip(selected=edge==-1,onClick={edge=-1;fromFloor=false;savedNotice=0},label={Text(stringResource(R.string.tile_floor))},enabled=!busy)
                        FilterChip(selected=allWalls&&targetWalls.size==room!!.vertices.size,onClick={groupWalls=arrayListOf();edge=-3;savedNotice=0},label={Text(stringResource(R.string.room_all_walls))},enabled=!busy)
                        for(i in room!!.vertices.indices) FilterChip(selected=i in targetWalls,onClick={
                            val next=if(i in targetWalls)targetWalls.filter{it!=i}else (targetWalls+i).sorted()
                            if(next.isNotEmpty()){
                                if(next.size>1){edge=-3;groupWalls=ArrayList(next)}else{edge=next.single();groupWalls=arrayListOf()}
                                savedNotice=0
                            }
                        },label={Text(stringResource(R.string.tile_wall,i+1))},enabled=!busy)
                    }
                }
                if(roomId!=null) OutlinedButton(enabled=!busy,onClick={restoreSaved()}) { Text(stringResource(R.string.tile_restore_saved)) }
                if(unsuitable){
                    Text(stringResource(R.string.catalog_tile_wrong_surface),color=MaterialTheme.colorScheme.error)
                    TextButton(onClick={clearProduct()},enabled=!busy){Text(stringResource(R.string.grout_clear))}
                }
                key(tileFloor){CatalogPicker(setOf(CatalogKind.TILE),!busy,false,tileFloor=tileFloor){v->
                    tileW=catalogDimension(v.width,units);tileH=catalogDimension(v.length,units)
                    pack=v.pack;price=v.price
                    productUse=v.tileUse.name;productIdentity=CatalogIdentityCodec.encode(CatalogIdentity.from(v));productKey="${length(tileW,units)}/${length(tileH,units)}/${pack.toInt()}"
                }}
                if(productIdentity.isNotBlank()&&runCatching{productKey=="${length(tileW,units)}/${length(tileH,units)}/${pack.toInt()}"}.getOrDefault(false))ConstructorCatalogMaterial(CatalogIdentityCodec.decode(productIdentity))
                ManualMaterialSize(tileW,tileH,R.string.tile_width,R.string.tile_height,units,!busy){a,b->
                    tileW=a;tileH=b
                }
                DimensionField(tileW,{tileW=it},R.string.tile_width,units,600,!busy,modifier=Modifier.fillMaxWidth().testTag("tileWidth"));DimensionField(tileH,{tileH=it},R.string.tile_height,units,600,!busy,modifier=Modifier.fillMaxWidth().testTag("tileHeight"))
                Field(joint,{joint=it},R.string.tile_joint,!busy);Field(kerf,{kerf=it},R.string.tile_kerf,!busy);Field(narrow,{narrow=it},R.string.tile_narrow_limit,!busy,Modifier.testTag("tileNarrowThreshold"))
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    for(p in TilePattern.entries) FilterChip(selected=pattern==p.name,onClick={pattern=p.name},label={Text(stringResource(when(p){TilePattern.STRAIGHT->R.string.tile_straight;TilePattern.HALF->R.string.tile_half;TilePattern.THIRD->R.string.tile_third;TilePattern.HERRINGBONE->R.string.tile_herringbone}))},enabled=!busy)
                }
                if(pattern==TilePattern.HERRINGBONE.name) Text(stringResource(R.string.tile_herringbone_rule),style=MaterialTheme.typography.bodySmall,color=if(runCatching{length(tileW,units)==length(tileH,units)}.getOrDefault(false))MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                if(!floorStart&&!wallStart){
                Field(angle,{angle=it},R.string.tile_angle,!busy)
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    for(a in listOf("0","45","90")) AssistChip(onClick={angle=a},label={Text(a+"°")},enabled=!busy)
                }
                Field(shiftX,{shiftX=it},R.string.tile_shift_x,!busy);Field(shiftY,{shiftY=it},R.string.tile_shift_y,!busy)
                }
                Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                    Checkbox(centered,{centered=it},enabled=!busy&&!floorStart&&!wallStart)
                    Text(stringResource(R.string.tile_centered))
                }
                if(!tileFloor){
                    Row(Modifier.fillMaxWidth().testTag("tileStartFloor").toggleable(fromFloor,enabled=!busy,role=Role.Checkbox,
                        onValueChange={fromFloor=it;if(it){angle="0";shiftX="0";shiftY="0";centered=true;shiftMode=false}}),
                        verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                        Checkbox(checked=fromFloor,onCheckedChange=null,enabled=!busy,modifier=Modifier.padding(12.dp))
                        Text(floorStartLabel)
                    }
                    if(floorStart)Text(stringResource(R.string.tile_from_floor_note),style=MaterialTheme.typography.bodySmall)
                }
                if(wallStartAvailable){
                    Row(Modifier.fillMaxWidth().testTag("tileStartWall").toggleable(wallStart,enabled=!busy,role=Role.Checkbox,
                        onValueChange={fromWall=it;shiftMode=false}),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                        Checkbox(checked=wallStart,onCheckedChange=null,enabled=!busy,modifier=Modifier.padding(12.dp))
                        Text(wallStartLabel)
                    }
                    if(wallStart) FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                        FilterChip(selected=!rightWall,onClick={rightWall=false},label={Text(leftLabel)},enabled=!busy,modifier=Modifier.testTag("tileStartWallLeft"))
                        FilterChip(selected=rightWall,onClick={rightWall=true},label={Text(rightLabel)},enabled=!busy,modifier=Modifier.testTag("tileStartWallRight"))
                    }
                }
                if(!floorStart&&!wallStart) Text(stringResource(R.string.tile_half_rule),style=MaterialTheme.typography.bodySmall)
                if(roomId!=null)roomWet.brands.singleOrNull()?.let{Text(stringResource(R.string.room_wet_brand)+": "+it,style=MaterialTheme.typography.bodySmall)}
                if(roomWet.allowedBrands.isEmpty())Text(stringResource(R.string.wet_mix),color=MaterialTheme.colorScheme.error)
                OutlinedButton(enabled=!busy&&roomWet.allowedBrands.isNotEmpty(),onClick={groutOpen=true}){Text(stringResource(R.string.grout_title))}
                groutLabels.forEach{Text(it)}
                Text(stringResource(R.string.waterproof_reminder),style=MaterialTheme.typography.bodySmall)
                if(groutChoice!=null)TextButton(enabled=!busy,onClick={groutKey=""}){Text(stringResource(R.string.grout_clear))}
                Field(pack,{pack=it},R.string.tile_per_pack,!busy);Field(reserve,{reserve=it},R.string.tile_reserve,!busy);Field(price,{price=it},R.string.tile_price,!busy)
            }
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Button(enabled=!busy && !unsuitable && dimensionsReady,onClick={calculate(false)}) { Text(stringResource(R.string.tile_calculate)) }
                OutlinedButton(enabled=!busy && !unsuitable && (!floorStart || wallStartAvailable) && dimensionsReady,onClick={calculate(true)}) { Text(stringResource(R.string.tile_compare)) }
            }
    },preview={ result ->
            Column(Modifier.heightIn(max=if(compactWindow())80.dp else 180.dp).verticalScroll(rememberScrollState())) {
            if(variants.size>1) {
                Text(stringResource(R.string.tile_best))
                val options=variants.indices.toList()
                fun layouts(i:Int)=if(allWalls)wallVariants[i].map{it.second}else listOf(variants[i])
                val balanced=options.minWithOrNull(compareBy<Int>{i->layouts(i).sumOf{it.narrow}}.thenBy{i->layouts(i).sumOf{it.belowHalf}}.thenBy{i->layouts(i).count{!it.placement.centered||it.placement.fromWall}})?:0
                val economical=options.minWithOrNull(compareBy<Int>{i->layouts(i).sumOf{it.narrow}}.thenBy{i->layouts(i).fold(BigDecimal.ZERO){a,b->a+b.price}}.thenBy{i->layouts(i).sumOf{it.packs}}.thenBy{i->layouts(i).sumOf{it.stock}})?:0
                val fewerCuts=options.minWithOrNull(compareBy<Int>{i->layouts(i).sumOf{it.narrow}}.thenBy{i->layouts(i).sumOf{it.trimmed}})?:0
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    for((id,label) in listOf(balanced to R.string.helper_balanced,economical to R.string.helper_economical,fewerCuts to R.string.helper_fewer_cuts))
                        FilterChip(selected=chosen==id,onClick={chosen=id;wallView=0},label={Text(stringResource(label))})
                }
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    items(variants.size) { i -> FilterChip(selected=chosen==i,onClick={chosen=i;wallView=0},label={Text("#"+(i+1)+" · "+(if(allWalls)wallVariants[i].sumOf{it.second.stock}else variants[i].stock)+" / "+(if(allWalls)wallVariants[i].sumOf{it.second.narrow}else variants[i].narrow)+(if(variants[i].placement.fromWall)" · "+edgeStartLabel(variants[i].placement) else ""))}) }
                }
            }
            if(allWalls){
                Text(allWallsLabel+" · "+stringResource(R.string.tile_stock)+": "+wallGroup.sumOf{it.second.stock}+" · "+stringResource(R.string.tile_packs)+": "+wallGroup.sumOf{it.second.packs}+" · "+stringResource(R.string.tile_total)+" ("+currency+"): "+nf.format(wallGroup.fold(BigDecimal.ZERO){a,b->a+b.second.price}))
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    items(wallGroup.size){i->FilterChip(selected=wallView==i,onClick={wallView=i},label={Text(wallLabels[wallGroup[i].first])})}
                }
            }
            if(result.placement.fromWall)Text(edgeStartLabel(result.placement),style=MaterialTheme.typography.bodyMedium)
            if(result.placement.floorAnchor!=null)Text(floorStartLabel,style=MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.tile_area_min)+": "+result.theoreticalMinimum+"  ·  "+stringResource(R.string.tile_installed)+": "+nf.format(result.installedM2*(if(units==UnitSystem.METRIC) 1.0 else 10.7639104167))+" "+if(units==UnitSystem.METRIC) "m²" else "ft²")
            Text(stringResource(R.string.tile_full)+": "+result.full+"  ·  "+stringResource(R.string.tile_cut)+": "+result.trimmed)
            Text(stringResource(R.string.tile_stock)+": "+result.stock+"  ·  "+stringResource(R.string.tile_packs)+": "+result.packs+"  ·  "+stringResource(R.string.tile_purchased)+": "+result.purchasedTiles)
            Text(stringResource(R.string.tile_total)+" ("+currency+"): "+nf.format(result.price)+"  ·  "+stringResource(R.string.tile_narrow_count)+": "+result.narrow)
            if(result.narrow>0) Text(stringResource(R.string.tile_narrow_limit)+": "+formatDimension(result.spec.narrow,units)+" · "+unitLabel,color=MaterialTheme.colorScheme.error)
            groutLabels.forEach{Text(it,style=MaterialTheme.typography.bodySmall)}
            if(result.belowHalf>0) Text(stringResource(R.string.tile_half_warning)+": "+result.belowHalf,color=MaterialTheme.colorScheme.error)
            if(result.reviewPieces>0) Text(stringResource(R.string.tile_review)+": "+result.reviewPieces,color=MaterialTheme.colorScheme.error)
            }
            TileCanvas(result,units,shiftMode&&!allWalls&&result.placement.floorAnchor==null&&!result.placement.fromWall,Modifier.weight(1f).fillMaxWidth(),room.tileOpeningMarks(if(allWalls)wallGroup.getOrNull(wallView)?.first?:-3 else edge)) { dx,dy ->
                val a=result.placement.angle*PI/180
                val x=(cos(a)*dx+sin(a)*dy).roundToLong()
                val y=(-sin(a)*dx+cos(a)*dy).roundToLong()
                val p=result.placement
                runCatching { p.copy(shiftX=(p.shiftX+x).coerceIn(-1_000_000_000L,1_000_000_000L),shiftY=(p.shiftY+y).coerceIn(-1_000_000_000L,1_000_000_000L)) }.onSuccess { calculate(false,it) }
            }
            LayoutActions {
                if(roomId!=null) Button(enabled=!busy,onClick={saveSelected(result)}) { Text(stringResource(R.string.save)) }
                OutlinedButton(enabled=!busy&&!allWalls&&result.placement.floorAnchor==null&&!result.placement.fromWall,onClick={shiftMode=!shiftMode}) { Text(stringResource(if(shiftMode) R.string.pan_mode else R.string.tile_move_grid)) }
                OutlinedButton(onClick={params=true;variants=emptyList()}) { Text(stringResource(R.string.edit_plan)) }
                OutlinedButton(onClick={showCuts=true}) { Text(stringResource(R.string.tile_cut_list)) }
                OutlinedButton(onClick={landscape=!landscape}) { Text(if(landscape) "A4 ↔" else "A4 ↕") }
                OutlinedButton(onClick=pdf) { Text("PDF") }
                OutlinedButton(onClick=png) { Text("PNG") }
                OutlinedButton(onClick=jpg) { Text("JPG") }
            }
    })
    if(groutOpen&&roomWet.allowedBrands.isNotEmpty())GroutPicker({groutOpen=false},allowedBrands=roomWet.allowedBrands,floor=tileFloor){groutKey=GroutCatalogue.encode(it);groutOpen=false;wetConflict=false}
    if(showCuts && result!=null) AlertDialog(onDismissRequest={showCuts=false},title={Text(stringResource(R.string.tile_cut_list))},text={
        androidx.compose.foundation.lazy.LazyColumn {
            items(result.cuts.size) { i -> val cut=result.cuts[i];val p=result.pieces[cut.pieceId-1]
                Text("#"+cut.pieceId+" → "+stringResource(R.string.tile_stock)+" #"+cut.stockId+" · "+nf.format(cut.width.toDouble()/unitFactor(units))+" × "+nf.format(cut.height.toDouble()/unitFactor(units))+
                    if(!p.reusableRectangle) " · "+stringResource(R.string.tile_review) else "")
            }
        }
    },confirmButton={RenovateBackButton(onClick={showCuts=false})})
}

@Composable private fun tileEditorFrame(showForm:Boolean,result:LayoutResult?,
    notice:@Composable ColumnScope.()->Unit,form:@Composable ColumnScope.()->Unit,
    preview:@Composable ColumnScope.(LayoutResult)->Unit) {
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        notice()
        if(showForm||result==null) form() else preview(result)
    }
}

private data class TileExportActions(val pdf:()->Unit,val png:()->Unit,val jpg:()->Unit)

@Composable private fun tileExportLaunchers(result:LayoutResult?,units:UnitSystem,room:RoomPlan?,edge:Int,
    allWalls:Boolean,wallView:Int,chosen:Int,wallGroup:List<Pair<Int,LayoutResult>>,wallVariants:List<List<Pair<Int,LayoutResult>>>,
    variants:List<LayoutResult>,wallLabels:List<String>,wallRows:List<List<List<String>>>,variantRows:List<List<String>>,
    exportRows:List<String>,exportTitle:String,landscape:Boolean,scope:CoroutineScope,onError:()->Unit):TileExportActions {
    val context=LocalContext.current
    val pdf=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if(uri!=null && result!=null) scope.launch {
            try { withContext(Dispatchers.IO) {
                val doc=PdfDocument()
                try {
                    val w=if(landscape)842 else 595
                    val h=if(landscape)595 else 842
                    if(allWalls){
                        for((i,group) in wallVariants.withIndex())for((j,entry) in group.withIndex()){
                            val label=exportTitle+" · "+wallLabels[entry.first]+" · #"+(i+1)+(if(i==chosen)" ✓" else "")
                            val page=doc.startPage(PdfDocument.PageInfo.Builder(w,h,doc.pages.size+1).create())
                            renderTilePage(page.canvas,entry.second,label,wallRows[i][j],units,w,h,room.tileOpeningMarks(entry.first))
                            doc.finishPage(page)
                        }
                    }else for((i,variant) in variants.withIndex()){
                        val label=exportTitle+(if(variants.size>1) " · #"+(i+1)+(if(i==chosen)" ✓" else "") else "")
                        val page=doc.startPage(PdfDocument.PageInfo.Builder(w,h,doc.pages.size+1).create())
                        renderTilePage(page.canvas,variant,label,variantRows[i],units,w,h,room.tileOpeningMarks(edge))
                        doc.finishPage(page)
                    }
                    context.contentResolver.openOutputStream(uri)?.use { doc.writeTo(it) } ?: kotlin.error("No stream")
                } finally { doc.close() }
            };(context.applicationContext as RenovateApplication).completedAdEvent() } catch(e:CancellationException){throw e} catch(_:Exception){onError()}
        }
    }
    val png=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if(uri!=null && result!=null) scope.launch {
            try { withContext(Dispatchers.IO) {
                val image=Bitmap.createBitmap(1684,1190,Bitmap.Config.ARGB_8888)
                try {
                    val c=android.graphics.Canvas(image);c.scale(2f,2f)
                    renderTilePage(c,result,exportTitle,exportRows,units,842,595,room.tileOpeningMarks(if(allWalls)wallGroup.getOrNull(wallView)?.first?:-3 else edge))
                    context.contentResolver.openOutputStream(uri)?.use { check(image.compress(Bitmap.CompressFormat.PNG,100,it)) } ?: kotlin.error("No stream")
                } finally { image.recycle() }
            } } catch(e:CancellationException){throw e} catch(_:Exception){onError()}
        }
    }
    val jpg=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { uri ->
        if(uri!=null && result!=null) scope.launch {
            try { withContext(Dispatchers.IO) {
                val image=Bitmap.createBitmap(1684,1190,Bitmap.Config.ARGB_8888)
                try {
                    val c=android.graphics.Canvas(image);c.scale(2f,2f)
                    renderTilePage(c,result,exportTitle,exportRows,units,842,595,room.tileOpeningMarks(if(allWalls)wallGroup.getOrNull(wallView)?.first?:-3 else edge))
                    context.contentResolver.openOutputStream(uri)?.use { check(image.compress(Bitmap.CompressFormat.JPEG,95,it)) } ?: kotlin.error("No stream")
                } finally { image.recycle() }
            } } catch(e:CancellationException){throw e} catch(_:Exception){onError()}
        }
    }
    return TileExportActions(
        {pdf.launch("renovateit-tiles.pdf")},
        {png.launch("renovateit-tiles.png")},
        {jpg.launch("renovateit-tiles.jpg")}
    )
}

@Composable private fun Field(value:String,change:(String)->Unit,label:Int,enabled:Boolean,modifier:Modifier=Modifier) {
    OutlinedTextField(value,change,label={Text(stringResource(label))},singleLine=true,keyboardOptions=if(label in listOf(R.string.tile_shift_x,R.string.tile_shift_y,R.string.tile_angle))KeyboardOptions.Default else KeyboardOptions(keyboardType=KeyboardType.Decimal),enabled=enabled,modifier=modifier.fillMaxWidth())
}
private data class View(val minX:Double,val minY:Double,val maxX:Double,val maxY:Double) {
    val w get()=maxX-minX
    val h get()=maxY-minY
}
private fun bounds(result:LayoutResult):View {
    val p=result.outline.flatMap { it.shell.points }
    return View(p.minOf{it.x},p.minOf{it.y},p.maxOf{it.x},p.maxOf{it.y})
}
@Composable private fun TileCanvas(result:LayoutResult,units:UnitSystem,shiftMode:Boolean,modifier:Modifier,marks:List<OpeningMark>,onShift:(Double,Double)->Unit) {
    var zoom by remember(result){mutableFloatStateOf(1f)}
    var pan by remember(result){mutableStateOf(Offset.Zero)}
    val b=remember(result){bounds(result)}
    val latestShift by rememberUpdatedState(onShift)
    val gesture=if(shiftMode) Modifier.pointerInput(result) {
        var moved=Offset.Zero
        detectDragGestures(onDragStart={moved=Offset.Zero},onDragEnd={
            val scale=minOf((size.width-16.dp.toPx()).coerceAtLeast(1f)/b.w,(size.height-16.dp.toPx()).coerceAtLeast(1f)/b.h)*zoom
            if(moved.getDistance()>0) latestShift(moved.x/scale,moved.y/scale)
        }) { change,delta -> change.consume();moved+=delta }
    } else Modifier.pointerInput(result) {
        detectTransformGestures { centroid,delta,z,_ ->
            val old=zoom;zoom=(zoom*z).coerceIn(.5f,15f)
            val center=Offset(size.width/2f,size.height/2f)
            pan=(pan+center-centroid)*(zoom/old)+centroid-center+delta
        }
    }
    Canvas(modifier.then(gesture)) {
        val scale=minOf((size.width-16.dp.toPx()).coerceAtLeast(1f)/b.w,(size.height-16.dp.toPx()).coerceAtLeast(1f)/b.h)*zoom
        fun p(v:XY)=Offset(((v.x-b.minX-b.w/2)*scale).toFloat()+center.x+pan.x,((v.y-b.minY-b.h/2)*scale).toFloat()+center.y+pan.y)
        fun path(s:Shape)=Path().apply { fillType=PathFillType.EvenOdd;for(r in listOf(s.shell)+s.holes) {r.points.forEachIndexed{i,v->val a=p(v);if(i==0)moveTo(a.x,a.y)else lineTo(a.x,a.y)};close()} }
        for(s in result.outline) drawPath(path(s),Color(0xff939da1))
        val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.BLACK;textSize=10.dp.toPx();textAlign=Paint.Align.CENTER}
        for(tile in result.pieces) for(s in tile.shapes) {
            val shape=path(s);drawPath(shape,if(tile.full)Color(0xffd5e0e5) else if(tile.narrow)Color(0xffe6a196) else Color(0xffe9cf9f))
            drawPath(shape,Color(0xff687982),style=Stroke(.6.dp.toPx()))
            val box=shape.getBounds()
            val label=if(tile.full) tile.id.toString() else "${tile.id}: ${formatDimension(tile.width,units)}×${formatDimension(tile.height,units)}"
            if(box.width>paint.measureText(label)+4 && box.height>paint.textSize+4) drawContext.canvas.nativeCanvas.drawText(label,box.center.x,box.center.y,paint)
        }
        drawOpeningMarks(marks){x,y->p(XY(x,y))}
    }
}
internal fun renderTilePage(c:android.graphics.Canvas,r:LayoutResult,title:String,rows:List<String>,units:UnitSystem,w:Int,h:Int,marks:List<OpeningMark> = emptyList()) {
    c.drawColor(android.graphics.Color.WHITE)
    val text=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.BLACK;textSize=16f}
    c.drawText("RenovateIt — "+title,24f,30f,text)
    text.textSize=11f
    val split=(rows.size+1)/2
    val columnWidth=(w-48f)/2
    rows.forEachIndexed{i,s->
        val x=24f+(i/split)*columnWidth
        val y=50f+(i%split)*16f
        text.textSize=11f
        while(text.measureText(s)>columnWidth-8 && text.textSize>7f) text.textSize-=.5f
        c.save();c.clipRect(x,y-12,x+columnWidth-4,y+4);c.drawText(s,x,y,text);c.restore()
    }
    val b=bounds(r);val top=maxOf(100f,58f+split*16f);val scale=minOf((w-48)/b.w,(h-top-24)/b.h)
    fun path(s:Shape)=android.graphics.Path().apply{fillType=android.graphics.Path.FillType.EVEN_ODD;for(ring in listOf(s.shell)+s.holes){ring.points.forEachIndexed{i,v->val x=(24+(v.x-b.minX)*scale).toFloat();val y=(top+(v.y-b.minY)*scale).toFloat();if(i==0)moveTo(x,y)else lineTo(x,y)};close()}}
    val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    for(s in r.outline){paint.color=0xff939da1.toInt();c.drawPath(path(s),paint)}
    for(t in r.pieces) for(s in t.shapes){val p=path(s);paint.style=Paint.Style.FILL;paint.color=if(t.full)0xffd5e0e5.toInt() else if(t.narrow)0xffe6a196.toInt() else 0xffe9cf9f.toInt();c.drawPath(p,paint);paint.style=Paint.Style.STROKE;paint.color=0xff687982.toInt();paint.strokeWidth=.5f;c.drawPath(p,paint)
        val box=android.graphics.RectF();p.computeBounds(box,true);val label=if(t.full)t.id.toString() else "${t.id}: ${formatDimension(t.width,units)}×${formatDimension(t.height,units)}"
        text.textSize=8f;text.textAlign=Paint.Align.CENTER
        if(box.width()>text.measureText(label)+3 && box.height()>10) c.drawText(label,box.centerX(),box.centerY(),text)
    }
    c.drawOpeningMarks(marks){x,y->android.graphics.PointF((24+(x-b.minX)*scale).toFloat(),(top+(y-b.minY)*scale).toFloat())}
}

private fun formatDimension(value:Long,units:UnitSystem):String =
    BigDecimal.valueOf(value).divide(BigDecimal.valueOf(unitFactor(units)),if(units==UnitSystem.METRIC) 3 else 4,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

internal fun renderCutSheets(doc:PdfDocument,r:LayoutResult,title:String,stockLabel:String,reviewLabel:String,units:UnitSystem,w:Int,h:Int):Int {
    val unit=if(units==UnitSystem.METRIC) "mm" else "in"
    // Print every assigned piece; chunk exceptionally busy stock tiles over pages.
    val groups=r.cuts.filter{!r.pieces[it.pieceId-1].full}.groupBy{it.stockId}.toSortedMap()
    var pageNo=doc.pages.size+1
    val slots=if(w>h) 3 else 4
    val blockHeight=(h-72f)/slots
    val rowsPerBlock=((blockHeight-26)/13).toInt().coerceAtLeast(1)
    val blocks=groups.entries.flatMap { entry -> entry.value.chunked(rowsPerBlock).map { entry.key to it } }
    val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    for(batch in blocks.chunked(slots)) {
        val page=doc.startPage(PdfDocument.PageInfo.Builder(w,h,pageNo++).create())
        val c=page.canvas
        c.drawColor(android.graphics.Color.WHITE)
        paint.color=android.graphics.Color.BLACK;paint.style=Paint.Style.FILL;paint.textSize=16f
        c.drawText("RenovateIt — "+title,24f,29f,paint)
        paint.textSize=10f;c.drawText(unit+"  ·  "+(pageNo-1)+"    * "+reviewLabel,24f,44f,paint)
        for((i,block) in batch.withIndex()) {
            val top=54f+i*blockHeight
            val stock=block.first;val cuts=block.second
            paint.color=android.graphics.Color.BLACK;paint.style=Paint.Style.FILL;paint.textSize=12f
            c.drawText(stockLabel+" #"+stock,24f,top+13f,paint)
            val scale=minOf(160.0/r.spec.width,(blockHeight-29).toDouble()/r.spec.height)
            val x0=24f;val y0=top+20f
            paint.color=0xffdddddd.toInt()
            c.drawRect(x0,y0,(x0+r.spec.width*scale).toFloat(),(y0+r.spec.height*scale).toFloat(),paint)
            for((j,cut) in cuts.withIndex()) {
                val piece=r.pieces[cut.pieceId-1]
                val x=(x0+cut.x*scale).toFloat();val y=(y0+cut.y*scale).toFloat()
                val right=(x+cut.width*scale).toFloat();val bottom=(y+cut.height*scale).toFloat()
                paint.style=Paint.Style.FILL;paint.color=if(piece.reusableRectangle)0xffc7dfcc.toInt() else 0xffe6a196.toInt()
                c.drawRect(x,y,right,bottom,paint)
                paint.style=Paint.Style.STROKE;paint.color=0xff52616b.toInt();paint.strokeWidth=.5f;c.drawRect(x,y,right,bottom,paint)
                paint.style=Paint.Style.FILL;paint.color=android.graphics.Color.BLACK;paint.textSize=10f
                val id="#"+piece.id
                if(right-x>paint.measureText(id)+3 && bottom-y>12) c.drawText(id,x+2,y+11,paint)
                val label=id+"  "+formatDimension(cut.width,units)+" × "+formatDimension(cut.height,units)+" "+unit+
                    "  @ "+formatDimension(cut.x,units)+", "+formatDimension(cut.y,units)+if(!piece.reusableRectangle) " *" else ""
                c.save();c.clipRect(200f,top+16,w-18f,top+blockHeight-2)
                c.drawText(label,200f,top+28+j*13f,paint);c.restore()
            }
        }
        doc.finishPage(page)
    }
    return pageNo
}
