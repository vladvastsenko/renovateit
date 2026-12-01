package fi.vladi.renovateit

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.shopping.*
import fi.vladi.renovateit.math.DecimalInput
import fi.vladi.renovateit.math.CatalogKind
import androidx.compose.ui.platform.LocalUriHandler
import java.math.BigDecimal
import java.util.UUID

internal data class RoomAccessory(val roomId:String,val room:String,val suggestion:AccessorySuggestion,val key:String){
    fun matches(id:String)=AccessoryIdentity.sameItem(id,roomId,suggestion)
}
private fun accessoryLabel(kind:AccessoryKind)=when(kind){
    AccessoryKind.TILE_ADHESIVE->R.string.helper_tile_adhesive;AccessoryKind.GROUT->R.string.grout_title;AccessoryKind.SILICONE->R.string.helper_silicone
    AccessoryKind.UNDERLAY->R.string.floor_underlay;AccessoryKind.SKIRTING->R.string.floor_skirting;AccessoryKind.THRESHOLD->R.string.helper_threshold
    AccessoryKind.PAPER_GLUE->R.string.paper_glue;AccessoryKind.PRIMER->R.string.paint_primer
    AccessoryKind.MASKING_TAPE->R.string.helper_tape;AccessoryKind.PROTECTIVE_FILM->R.string.helper_film
}
@Composable internal fun AccessorySuggestions(items:List<RoomAccessory>,extras:List<Extra>,enabled:Boolean,add:(Extra)->Unit){
    var expanded by remember{mutableStateOf(false)}
    var selected by remember{mutableStateOf<RoomAccessory?>(null)}
    if(items.isEmpty())return
    OutlinedCard(Modifier.fillMaxWidth()){Column(Modifier.padding(8.dp)){
        TextButton(onClick={expanded=!expanded},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.helper_accessories)+" ("+items.size+") "+if(expanded)"−" else "+")}
        if(expanded){
            Text(stringResource(R.string.helper_accessories_note),style=MaterialTheme.typography.bodySmall)
            for(item in items)key(item.key){
                val s=item.suggestion
                val label=s.product.ifBlank{stringResource(accessoryLabel(s.kind))}
                Row(horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Text(item.room+" · "+label)
                        s.basis?.let{Text(helperNum(it)+" "+helperUnit(s.unit),style=MaterialTheme.typography.bodySmall)}
                    }
                    TextButton(onClick={selected=item},enabled=enabled){Text(stringResource(if(extras.any{item.matches(it.id)})R.string.edit_plan else R.string.catalog_add))}
                }
            }
        }
    }}
    selected?.let{item->key(item.key){
        AccessoryPurchase(item,{selected=null}){e->selected=null;add(e)}
    }}
}
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun AccessoryPurchase(item:RoomAccessory,close:()->Unit,add:(Extra)->Unit){
    val s=item.suggestion
    val fallback=stringResource(accessoryLabel(s.kind))
    var name by remember{mutableStateOf(s.product.ifBlank{fallback})}
    var basis by remember{mutableStateOf(s.basis?.stripTrailingZeros()?.toPlainString().orEmpty())}
    val direct=s.kind in setOf(AccessoryKind.UNDERLAY,AccessoryKind.SKIRTING,AccessoryKind.THRESHOLD,AccessoryKind.MASKING_TAPE,AccessoryKind.PROTECTIVE_FILM)
    val defaultUnit=when(s.kind){
        AccessoryKind.TILE_ADHESIVE,AccessoryKind.GROUT,AccessoryKind.PAPER_GLUE->Measure.KG
        AccessoryKind.PRIMER,AccessoryKind.SILICONE->Measure.L
        else->s.unit
    }
    var purchaseUnit by remember{mutableStateOf(defaultUnit)}
    var rate by remember{mutableStateOf(if(direct)"1" else "")}
    var pack by remember{mutableStateOf("")}
    var reserve by remember{mutableStateOf(if(s.kind==AccessoryKind.THRESHOLD)"0" else "10")}
    var price by remember{mutableStateOf("")}
    var coverage by remember{mutableStateOf(s.kind==AccessoryKind.PRIMER)}
    var preset by remember{mutableStateOf<AccessoryPreset?>(null)}
    val presets=remember(s){AccessoryEngine.presets(s)}
    val uriHandler=LocalUriHandler.current
    val parsed=runCatching{
        val b=DecimalInput.parse(basis);val r=DecimalInput.parse(rate);val p=DecimalInput.parse(pack)
        if(purchaseUnit==Measure.PIECE)require(p.stripTrailingZeros().scale()<=0)
        val count=AccessoryEngine.packages(b,r,p,DecimalInput.parse(reserve),coverage)
        require(count in 1..1000000)
        val unitPrice=if(price.isBlank())BigDecimal.ZERO else DecimalInput.parse(price)
        require(unitPrice.signum()>=0&&unitPrice<=BigDecimal("1000000")&&name.isNotBlank())
        val label=(item.room+" · "+name.trim()+" ("+p.stripTrailingZeros().toPlainString()+" "+helperUnit(purchaseUnit)+")").take(120)
        Extra(item.key,label,count,unitPrice)
    }.getOrNull()
    AlertDialog(onDismissRequest=close,title={Text(fallback)},text={
        Column(Modifier.heightIn(max=if(compactWindow())220.dp else 490.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text(stringResource(R.string.helper_accessories_note),style=MaterialTheme.typography.bodySmall)
            if(s.kind==AccessoryKind.PRIMER)CatalogPicker(setOf(CatalogKind.PRIMER),showChosen=false){v->
                name=v.displayName.take(100);purchaseUnit=Measure.L;coverage=true;rate=v.rate;pack=v.volume;price=v.price;preset=null
            }
            if(presets.isNotEmpty()){
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){for(v in presets)FilterChip(selected=preset==v,onClick={preset=v;name=v.name.take(100);purchaseUnit=v.unit;coverage=false;rate=v.rate?.stripTrailingZeros()?.toPlainString().orEmpty();pack=v.sizes.singleOrNull()?.stripTrailingZeros()?.toPlainString().orEmpty();price=""},label={Text(v.name)})}
                preset?.let{v->
                    v.context?.let{Text(stringResource(R.string.helper_rate)+" · "+it,style=MaterialTheme.typography.bodySmall)}
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){for(size in v.sizes){val n=size.stripTrailingZeros().toPlainString();FilterChip(selected=pack==n,onClick={pack=n},label={Text(n+" "+helperUnit(v.unit))})}}
                    TextButton(onClick={runCatching{uriHandler.openUri(v.source)}}){Text(stringResource(R.string.catalog_official))}
                }
            }
            OutlinedTextField(name,{name=it.take(100)},label={Text(stringResource(R.string.name))},singleLine=true)
            OutlinedTextField(basis,{basis=it},label={Text(stringResource(R.string.helper_basis)+" ("+helperUnit(s.unit)+")")},singleLine=true,readOnly=s.basis!=null)
            if(!direct)FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){for(u in listOf(Measure.KG,Measure.L,Measure.M,Measure.PIECE))FilterChip(selected=purchaseUnit==u,onClick={if(purchaseUnit!=u){purchaseUnit=u;rate="";pack="";price="";preset=null}},label={Text(helperUnit(u))})}
            if(!direct)FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                FilterChip(selected=!coverage,onClick={coverage=false;rate=""},label={Text(helperUnit(purchaseUnit)+"/"+helperUnit(s.unit))})
                FilterChip(selected=coverage,onClick={coverage=true;rate=""},label={Text(helperUnit(s.unit)+"/"+helperUnit(purchaseUnit))})
            }
            OutlinedTextField(rate,{rate=it},label={Text(stringResource(R.string.helper_rate)+" ("+(if(coverage)helperUnit(s.unit)+"/"+helperUnit(purchaseUnit)else helperUnit(purchaseUnit)+"/"+helperUnit(s.unit))+")")},singleLine=true)
            OutlinedTextField(pack,{pack=it},label={Text(stringResource(R.string.shop_package_size)+" ("+helperUnit(purchaseUnit)+")")},singleLine=true)
            OutlinedTextField(reserve,{reserve=it},label={Text(stringResource(R.string.tile_reserve)+" %")},singleLine=true)
            OutlinedTextField(price,{price=it},label={Text(stringResource(R.string.tile_price))},singleLine=true)
            if(parsed!=null)Text(stringResource(R.string.shop_buy)+": "+parsed.count+" · "+stringResource(R.string.tile_total)+": "+if(price.isBlank())stringResource(R.string.helper_price_unknown)else helperNum(parsed.price*BigDecimal.valueOf(parsed.count)))
        }
    },confirmButton={TextButton(enabled=parsed!=null,onClick={parsed?.let(add)}){Text(stringResource(R.string.catalog_add))}},dismissButton={TextButton(onClick=close){Text(stringResource(R.string.cancel))}})
}
