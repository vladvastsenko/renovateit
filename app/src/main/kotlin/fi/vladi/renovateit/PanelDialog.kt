package fi.vladi.renovateit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.database.ProjectRepository
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.settings.UnitSystem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import java.text.NumberFormat

@Composable internal fun PanelDialog(repository:ProjectRepository,roomId:String,plan:RoomPlan,units:UnitSystem,
    onBusy:(Boolean)->Unit,close:()->Unit){
    var width by remember{mutableStateOf(roomLengthText(85000,units))}
    var length by remember{mutableStateOf(roomLengthText(2400000,units))}
    var reserve by remember{mutableStateOf("10")}
    var direction by remember{mutableStateOf(PanelDirection.VERTICAL)}
    var selected by remember{mutableStateOf(setOf(0))}
    var preview by remember{mutableIntStateOf(0)}
    var loaded by remember{mutableStateOf(false)}
    var failed by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var old by remember{mutableStateOf<PanelSaved?>(null)}
    val scope=rememberCoroutineScope()
    val hash=remember(plan){PanelCodec.fingerprint(plan)}
    LaunchedEffect(roomId){
        try{
            old=repository.loadRoomCalculation(roomId,PanelCodec.KIND)?.let(PanelCodec::decode)
            old?.let{s->
                width=roomLengthText(s.spec.coverage,units);length=roomLengthText(s.spec.stockLength,units)
                reserve=s.spec.reservePercent.toString();direction=s.spec.direction
                selected=s.surfaces.filter{it==-1||it in plan.vertices.indices}.toSet()
                preview=selected.firstOrNull()?:0
            }
            loaded=true
        }catch(e:CancellationException){throw e}catch(_:Exception){failed=true}
    }
    DisposableEffect(Unit){onDispose{onBusy(false)}}
    val spec=remember(width,length,reserve,direction,units){runCatching{
        PanelSpec(roomLength(width,units),roomLength(length,units),direction,reserve.toInt())
    }.getOrNull()}
    val request=if(loaded&&spec!=null&&selected.isNotEmpty())PanelSaved(hash,spec,selected.sorted())else null
    data class Calculation(val request:PanelSaved,val result:PanelResult)
    var computed by remember{mutableStateOf<Calculation?>(null)}
    var calcFailed by remember{mutableStateOf(false)}
    LaunchedEffect(request){
        computed=null;calcFailed=false
        if(request!=null)try{
            val result=runInterruptible(Dispatchers.Default){PanelEngine.layout(plan,request.spec,request.surfaces)}
            computed=Calculation(request,result)
        }catch(e:CancellationException){throw e}catch(_:Exception){calcFailed=true}
    }
    val result=computed?.takeIf{it.request==request}?.result
    val nf=remember{NumberFormat.getNumberInstance().apply{maximumFractionDigits=2}}
    val metric=units==UnitSystem.METRIC
    AlertDialog(onDismissRequest={if(!busy)close()},title={Text(stringResource(R.string.panel_title))},text={
        Column(Modifier.heightIn(max=if(compactWindow())230.dp else 520.dp).verticalScroll(rememberScrollState()),
            verticalArrangement=Arrangement.spacedBy(6.dp)){
            if(!loaded&&!failed)CircularProgressIndicator()
            if(failed||calcFailed)Text(stringResource(R.string.operation_failed),color=MaterialTheme.colorScheme.error)
            if(loaded){
                if(old?.hash?.let{it!=hash}==true)Text(stringResource(R.string.panel_recalculate))
                Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    FilterChip(selected=direction==PanelDirection.VERTICAL,onClick={direction=PanelDirection.VERTICAL},enabled=!busy,label={Text(stringResource(R.string.panel_vertical))})
                    FilterChip(selected=direction==PanelDirection.HORIZONTAL,onClick={direction=PanelDirection.HORIZONTAL},enabled=!busy,label={Text(stringResource(R.string.panel_horizontal))})
                }
                DimensionField(width,{width=it},R.string.panel_coverage,units,85,!busy,roomDimension=true)
                DimensionField(length,{length=it},R.string.panel_stock_length,units,2400,!busy,roomDimension=true)
                OutlinedTextField(reserve,{reserve=it},label={Text(stringResource(R.string.panel_reserve))},
                    singleLine=true,enabled=!busy,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
                for(id in listOf(-1)+plan.vertices.indices){
                    val label=if(id==-1)stringResource(R.string.paint_ceiling)else stringResource(R.string.tile_wall,id+1)
                    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                        Checkbox(checked=id in selected,onCheckedChange={v->
                            selected=if(v)selected+id else selected-id
                            if(v)preview=id else if(preview==id)preview=selected.firstOrNull()?:0
                        },enabled=!busy)
                        TextButton(enabled=!busy&&id in selected,onClick={preview=id}){Text(label)}
                    }
                }
                if(request!=null&&result==null&&!calcFailed)CircularProgressIndicator()
                if(result!=null){
                    result.faces.firstOrNull{it.surface==preview}?.let{PanelPreview(it)}
                    Text(stringResource(R.string.panel_net_area)+": "+nf.format(result.netAreaM2*(if(metric)1.0 else 10.7639104167))+" "+if(metric)"m²"else"ft²")
                    Text(stringResource(R.string.panel_cut_length)+": "+nf.format(result.cutMetres*(if(metric)1.0 else 3.280839895))+" "+if(metric)"m"else"ft")
                    Text(stringResource(R.string.panel_stock)+": "+result.stockBoards)
                    Text(stringResource(R.string.panel_purchase)+": "+result.purchaseBoards,style=MaterialTheme.typography.titleMedium)
                }
                Text(stringResource(R.string.panel_conservative),style=MaterialTheme.typography.bodySmall)
            }
        }
    },confirmButton={TextButton(enabled=result!=null&&request!=null&&!busy,onClick={
        val saved=requireNotNull(request);busy=true;onBusy(true)
        scope.launch{
            try{repository.saveRoomCalculation(roomId,PanelCodec.KIND,PanelCodec.encode(saved));close()}
            catch(e:CancellationException){throw e}catch(_:Exception){failed=true}
            finally{busy=false;onBusy(false)}
        }
    }){Text(stringResource(R.string.save))}},dismissButton={TextButton(enabled=!busy,onClick=close){Text(stringResource(R.string.cancel))}})
}

@Composable private fun PanelPreview(face:PanelFace){
    val points=remember(face){face.pieces.flatMap{it.rings.flatten()}}
    if(points.isEmpty())return
    val minX=points.minOf{it.u};val minY=points.minOf{it.v}
    val w=(points.maxOf{it.u}-minX).coerceAtLeast(1.0);val h=(points.maxOf{it.v}-minY).coerceAtLeast(1.0)
    val color=MaterialTheme.colorScheme.tertiary
    Canvas(Modifier.fillMaxWidth().height(180.dp)){
        val scale=minOf((size.width-16.dp.toPx()).coerceAtLeast(1f)/w,(size.height-16.dp.toPx()).coerceAtLeast(1f)/h)
        val x=(size.width-w*scale)/2;val y=(size.height-h*scale)/2
        for((i,piece) in face.pieces.withIndex()){
            val path=Path().apply{
                fillType=PathFillType.EvenOdd
                for(r in piece.rings){r.forEachIndexed{j,p->
                    val px=(x+(p.u-minX)*scale).toFloat();val py=(y+(p.v-minY)*scale).toFloat()
                    if(j==0)moveTo(px,py)else lineTo(px,py)
                };close()}
            }
            drawPath(path,color.copy(alpha=if(i%2==0).18f else .30f))
            drawPath(path,color,style=Stroke(.7.dp.toPx()))
        }
    }
}
