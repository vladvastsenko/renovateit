package fi.vladi.renovateit

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.math.*
import fi.vladi.renovateit.shopping.*
import fi.vladi.renovateit.tiles.TilePattern
import fi.vladi.renovateit.flooring.FloorPattern
import kotlinx.coroutines.*
import java.math.BigDecimal

internal fun helperNum(v:BigDecimal)=v.setScale(2,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
internal fun helperUnit(u:Measure)=when(u){Measure.PIECE->"×";Measure.M2->"m²";Measure.KG->"kg";Measure.L->"L";Measure.M->"m"}
@Composable internal fun helperSurface(id:Int)=when(id){-1->stringResource(R.string.tile_floor);-2->stringResource(R.string.paint_ceiling);else->stringResource(R.string.tile_wall,id+1)}
internal fun previewPath(p:PreviewPolygon,point:(Double,Double)->Offset)=Path().apply{
    fillType=PathFillType.EvenOdd
    for(ring in listOf(p.shell)+p.holes){
        ring.forEachIndexed{i,v->val q=point(v.first,v.second);if(i==0)moveTo(q.x,q.y)else lineTo(q.x,q.y)}
        close()
    }
}
@Composable internal fun LayoutMiniature(plan:RoomPlan,preview:LayoutPreview,modifier:Modifier=Modifier.fillMaxWidth().height(126.dp)){
    val outline=MaterialTheme.colorScheme.outline
    val fill=preview.rgb?.let{Color(0xff000000.toInt() or it)}?:MaterialTheme.colorScheme.tertiaryContainer
    Canvas(modifier){
        val id=preview.surface
        val points=if(id<0)plan.vertices.map{it.x.toDouble() to it.y.toDouble()}else listOf(0.0 to 0.0,RoomGeometry.edgeLength(plan,id) to 0.0,RoomGeometry.edgeLength(plan,id) to plan.wallHeight.toDouble(),0.0 to plan.wallHeight.toDouble())
        val x0=points.minOf{it.first};val y0=points.minOf{it.second}
        val w=(points.maxOf{it.first}-x0).coerceAtLeast(1.0);val h=(points.maxOf{it.second}-y0).coerceAtLeast(1.0)
        val scale=minOf((size.width-12.dp.toPx()).coerceAtLeast(1f)/w,(size.height-12.dp.toPx()).coerceAtLeast(1f)/h)
        fun pos(x:Double,y:Double)=Offset(((size.width-w*scale)/2+(x-x0)*scale).toFloat(),((size.height-h*scale)/2+(y-y0)*scale).toFloat())
        for(p in preview.polygons){val path=previewPath(p,::pos);drawPath(path,fill);drawPath(path,outline,style=Stroke(.65.dp.toPx()))}
        drawPath(previewPath(PreviewPolygon(points),::pos),outline,style=Stroke(1.5.dp.toPx()))
        if(id>=0)for(o in plan.openings.filter{it.edge==id}){
            val a=pos(o.offset.toDouble(),(plan.wallHeight-o.sill-o.height).toDouble());val b=pos((o.offset+o.width).toDouble(),(plan.wallHeight-o.sill).toDouble())
            drawRect(Color(0xffD00000),a,Size(b.x-a.x,b.y-a.y),style=Stroke(1.8.dp.toPx()))
        }
        if(id==-1)for(o in plan.openings){
            val a=plan.vertices[o.edge];val b=plan.vertices[(o.edge+1)%plan.vertices.size];val l=RoomGeometry.edgeLength(plan,o.edge)
            fun at(d:Long)=pos(a.x+(b.x-a.x)*d/l,a.y+(b.y-a.y)*d/l)
            drawLine(Color(0xffD00000),at(o.offset),at(o.offset+o.width),2.dp.toPx())
        }
    }
}
@Composable internal fun PreviewLimit(preview:LayoutPreview){
    if(preview.totalPieces>3000)Text(stringResource(R.string.helper_preview_limit,3000,preview.totalPieces),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
}
private fun compareKind(k:CatalogKind)=when(k){
    CatalogKind.TILE->R.string.tiles;CatalogKind.PARQUET->R.string.floor_parquet;CatalogKind.LAMINATE->R.string.floor_laminate
    CatalogKind.VINYL->R.string.floor_vinyl;CatalogKind.WALLPAPER->R.string.wallpaper;CatalogKind.PAINT->R.string.paint;CatalogKind.PRIMER->R.string.paint_primer
    else->R.string.catalog_title
}
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun CompareRoomMaterials(plan:RoomPlan,targets:List<Int>,storeMode:Boolean,busySaving:Boolean,excludeCeilingObstacles:Boolean=false,close:()->Unit,accept:(ComparedMaterial)->Unit){
    val currency=LocalProjectMarket.current.currency
    val allowed=when{
        targets==listOf(-1)->listOf(CatalogKind.TILE,CatalogKind.PARQUET,CatalogKind.LAMINATE,CatalogKind.VINYL)
        targets==listOf(-2)->listOf(CatalogKind.PAINT,CatalogKind.PRIMER)
        else->listOf(CatalogKind.TILE,CatalogKind.WALLPAPER,CatalogKind.PAINT,CatalogKind.PRIMER)
    }
    var category by rememberSaveable{mutableStateOf(allowed.first().name)}
    var raw by rememberSaveable{mutableStateOf("")}
    val cards=remember(raw){runCatching{CatalogCodec.decode(raw)}.getOrDefault(emptyList())}
    var reserve by rememberSaveable{mutableStateOf("10")}
    var joint by rememberSaveable{mutableStateOf("3")}
    var coats by rememberSaveable{mutableStateOf("2")}
    var tilePattern by rememberSaveable{mutableStateOf(TilePattern.STRAIGHT.name)}
    var floorPattern by rememberSaveable{mutableStateOf(FloorPattern.ROWS.name)}
    var glue by rememberSaveable{mutableStateOf(false)}
    var angle by rememberSaveable{mutableStateOf("0")}
    var advanced by rememberSaveable{mutableStateOf(false)}
    val settings=remember(reserve,joint,coats,tilePattern,floorPattern,glue,angle,excludeCeilingObstacles){runCatching{
        CompareSettings(DecimalInput.parse(reserve),DecimalInput.parse(joint),coats.toInt(),TilePattern.valueOf(tilePattern),angle.toDouble(),glue,FloorPattern.valueOf(floorPattern),excludeCeilingObstacles)
    }.getOrNull()}
    var result by remember(raw,settings,plan,targets){mutableStateOf<List<Pair<CatalogMaterial,ComparedMaterial?>>>(emptyList())}
    var calculating by remember(raw,settings,plan,targets){mutableStateOf(false)}
    LaunchedEffect(raw,settings,plan,targets){
        if(settings!=null&&cards.isNotEmpty()){
            calculating=true
            try{result=runInterruptible(Dispatchers.Default){cards.map{v->
                if(Thread.currentThread().isInterrupted)throw InterruptedException()
                v to try{RoomMaterialComparison.calculate(plan,targets,v,settings)}catch(e:InterruptedException){throw e}catch(_:Exception){null}
            }}}finally{calculating=false}
        }
    }
    val limit=if(storeMode)1 else 3
    var pending by remember(raw,settings,plan,targets){mutableStateOf<ComparedMaterial?>(null)}
    AlertDialog(onDismissRequest={if(!busySaving)close()},title={Text(stringResource(if(storeMode)R.string.helper_store else R.string.helper_compare))},text={
        Column(Modifier.heightIn(max=if(compactWindow())220.dp else 560.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(7.dp)){
            val targetLabels=targets.map{helperSurface(it)}
            Text(targetLabels.joinToString(", "))
            Text(stringResource(if(storeMode)R.string.helper_store_note else R.string.helper_compare_note),style=MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){for(k in allowed)FilterChip(selected=category==k.name,onClick={category=k.name},label={Text(stringResource(compareKind(k)))},enabled=!busySaving)}
            if(cards.size<limit)key(category){CatalogPicker(setOf(CatalogKind.valueOf(category)),!busySaving,false,tileFloor=targets==listOf(-1),scanShortcut=storeMode){v->
                if(RoomMaterialComparison.supports(v,targets)&&v.readyForCalculation)raw=CatalogCodec.encode((cards.filterNot{it.id==v.id}+v.copy(photo="")).takeLast(limit))
            }}
            for(v in cards)Row(verticalAlignment=Alignment.CenterVertically){Text(v.displayName,Modifier.weight(1f));TextButton(enabled=!busySaving,onClick={raw=CatalogCodec.encode(cards.filterNot{it.id==v.id})}){Text(stringResource(R.string.delete))}}
            Text(stringResource(R.string.tile_reserve)+": "+reserve+"% · "+stringResource(R.string.tile_joint)+": "+joint+" mm · "+stringResource(R.string.paint_coats)+": "+coats)
            Text(stringResource(R.string.helper_defaults),style=MaterialTheme.typography.bodySmall)
            if(excludeCeilingObstacles&&-2 in targets)Text(stringResource(R.string.paint_ceiling_exclude),style=MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick={advanced=!advanced},enabled=!busySaving,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.repair_advanced)+(if(advanced)" −" else " +"))}
            if(advanced){
                OutlinedTextField(reserve,{reserve=it},label={Text(stringResource(R.string.tile_reserve)+" %")},singleLine=true,enabled=!busySaving)
                OutlinedTextField(joint,{joint=it},label={Text(stringResource(R.string.tile_joint)+" mm")},singleLine=true,enabled=!busySaving)
                OutlinedTextField(coats,{coats=it},label={Text(stringResource(R.string.paint_coats))},singleLine=true,enabled=!busySaving)
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){for(p in TilePattern.entries)FilterChip(selected=tilePattern==p.name,onClick={tilePattern=p.name},label={Text(stringResource(when(p){TilePattern.STRAIGHT->R.string.tile_straight;TilePattern.HALF->R.string.tile_half;TilePattern.THIRD->R.string.tile_third;TilePattern.HERRINGBONE->R.string.tile_herringbone}))},enabled=!busySaving)}
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    FilterChip(selected=!glue,onClick={glue=false;floorPattern=FloorPattern.ROWS.name},label={Text(stringResource(R.string.floor_click))},enabled=!busySaving)
                    FilterChip(selected=glue,onClick={glue=true},label={Text(stringResource(R.string.floor_glue))},enabled=!busySaving)
                    FilterChip(selected=floorPattern==FloorPattern.ROWS.name,onClick={floorPattern=FloorPattern.ROWS.name},label={Text(stringResource(R.string.tile_straight))},enabled=!busySaving)
                    FilterChip(selected=floorPattern==FloorPattern.HERRINGBONE.name,onClick={floorPattern=FloorPattern.HERRINGBONE.name},label={Text(stringResource(R.string.tile_herringbone))},enabled=!busySaving&&glue)
                }
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){for(a in listOf("0","45","90"))FilterChip(selected=angle==a,onClick={angle=a},label={Text(a+"°")},enabled=!busySaving)}
            }
            if(settings==null)Text(stringResource(R.string.dimension_invalid),color=MaterialTheme.colorScheme.error)
            if(calculating||busySaving)LinearProgressIndicator(Modifier.fillMaxWidth())
            for((card,r) in result)key(card.id){
                OutlinedCard(Modifier.fillMaxWidth()){Column(Modifier.padding(9.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    Text(card.displayName,style=MaterialTheme.typography.titleMedium)
                    var priceDraft by rememberSaveable(card.id,card.price){mutableStateOf(card.price.takeUnless{BigDecimal(it).signum()==0}.orEmpty())}
                    val priceValue=runCatching{if(priceDraft.isBlank())BigDecimal.ZERO else DecimalInput.parse(priceDraft)}.getOrNull()?.takeIf{it>=BigDecimal.ZERO&&it<=BigDecimal("1000000")&&it.scale()<=6}
                    val priceChanged=priceValue!=null&&priceValue.compareTo(BigDecimal(card.price))!=0
                    Row(verticalAlignment=Alignment.CenterVertically){
                        OutlinedTextField(priceDraft,{priceDraft=it.take(24)},label={Text(stringResource(R.string.tile_price)+" ("+currency+")")},singleLine=true,isError=priceValue==null,enabled=!busySaving,modifier=Modifier.weight(1f))
                        TextButton(enabled=!busySaving&&priceChanged,onClick={raw=CatalogCodec.encode(cards.map{if(it.id==card.id)it.copy(price=priceValue!!.stripTrailingZeros().toPlainString())else it})}){Text(stringResource(R.string.tile_calculate))}
                    }
                    if(r==null)Text(stringResource(R.string.invalid_plan),color=MaterialTheme.colorScheme.error)
                    else{
                        Text(stringResource(R.string.tile_packs)+": "+r.packages+" · "+stringResource(R.string.tile_total)+" ("+currency+"): "+(r.cost?.let(::helperNum)?:stringResource(R.string.helper_price_unknown)))
                        Text(stringResource(R.string.tile_installed)+": "+helperNum(r.area)+" m² · "+stringResource(R.string.helper_unused)+": "+helperNum(r.unused)+" "+helperUnit(r.unit))
                        if(r.review)Text(stringResource(R.string.tile_review),color=MaterialTheme.colorScheme.error)
                        var surface by remember(r){mutableIntStateOf(0)}
                        if(r.layouts.size>1)FlowRow(horizontalArrangement=Arrangement.spacedBy(3.dp)){for(i in r.layouts.indices)FilterChip(selected=surface==i,onClick={surface=i},label={Text(helperSurface(r.layouts[i].surface))})}
                        r.layouts.getOrNull(surface)?.let{LayoutMiniature(plan,it);PreviewLimit(it)}
                        Button(enabled=!busySaving&&!calculating&&!priceChanged&&priceValue!=null,onClick={pending=r},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.catalog_use_data))}
                    }
                }}
            }
        }
    },confirmButton={TextButton(enabled=!busySaving,onClick=close){Text(stringResource(R.string.back))}})
    pending?.let{r->AlertDialog(onDismissRequest={pending=null},title={Text(r.card.displayName)},text={Text(stringResource(R.string.helper_replace_note))},confirmButton={TextButton(onClick={pending=null;accept(r)}){Text(stringResource(R.string.save))}},dismissButton={TextButton(onClick={pending=null}){Text(stringResource(R.string.cancel))}})}
}

@Composable internal fun RoomProgress(roomId:String,measured:Boolean,assigned:Boolean){
    val context=LocalContext.current
    val prefs=remember{context.getSharedPreferences("room_steps",Context.MODE_PRIVATE)}
    var expanded by rememberSaveable(roomId){mutableStateOf(false)}
    var flags by remember(roomId){mutableIntStateOf(prefs.getInt(roomId,0))}
    OutlinedCard(Modifier.fillMaxWidth()){Column(Modifier.padding(8.dp)){
        TextButton(onClick={expanded=!expanded},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.helper_steps)+" · "+(listOf(measured,assigned).count{it}+Integer.bitCount(flags and 7))+"/5")}
        if(expanded){
            for((i,label) in listOf(R.string.repair_dimensions,R.string.repair_finishes).withIndex()){
                Row(verticalAlignment=Alignment.CenterVertically){Checkbox(if(i==0)measured else assigned,null,enabled=false);Text(stringResource(label))}
            }
            for((i,label) in listOf(R.string.helper_prepared,R.string.helper_bought,R.string.helper_finished).withIndex()){
                Row(verticalAlignment=Alignment.CenterVertically){Checkbox(flags and (1 shl i)!=0,onCheckedChange={v->flags=if(v)flags or (1 shl i)else flags and (1 shl i).inv();prefs.edit().putInt(roomId,flags).apply()});Text(stringResource(label))}
            }
            Text(stringResource(R.string.helper_local_steps),style=MaterialTheme.typography.bodySmall)
        }
    }}
}
