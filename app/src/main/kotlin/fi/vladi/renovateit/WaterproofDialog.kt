package fi.vladi.renovateit

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.tiles.*
import fi.vladi.renovateit.math.DecimalInput
import java.math.BigDecimal

internal fun roomKindLabel(kind:RoomKind)=when(kind){
    RoomKind.KITCHEN->R.string.room_kitchen;RoomKind.ROOM->R.string.room_living;RoomKind.CORRIDOR->R.string.room_corridor
    RoomKind.TOILET->R.string.room_toilet;RoomKind.BATHROOM->R.string.room_bathroom;RoomKind.OTHER->R.string.room_other
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun RoomKindDropdown(kind:RoomKind,enabled:Boolean,onSelect:(RoomKind,String)->Unit){
    var expanded by remember{mutableStateOf(false)}
    val labels=RoomKind.entries.map{stringResource(roomKindLabel(it))}
    ExposedDropdownMenuBox(expanded=expanded,onExpandedChange={if(enabled)expanded=it},modifier=Modifier.fillMaxWidth()){
        OutlinedTextField(labels[kind.ordinal],{},readOnly=true,enabled=enabled,singleLine=true,
            label={Text(stringResource(R.string.room_type))},trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(expanded)},
            modifier=Modifier.menuAnchor().fillMaxWidth())
        ExposedDropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){
            for(k in RoomKind.entries)DropdownMenuItem(text={Text(labels[k.ordinal])},onClick={expanded=false;onSelect(k,labels[k.ordinal])})
        }
    }
}

private data class WaterproofInput(val role:WetRole,val value:String,val pack:String,val price:String,val variant:String)
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun WaterproofDialog(plan:RoomPlan,initial:WaterproofPlan?,close:()->Unit,allowedBrands:Set<String> = WetCatalogue.families.map{it.brand}.toSet(),save:(WaterproofPlan)->Unit){
    val currency=LocalProjectMarket.current.currency
    val context=LocalContext.current
    val catalog=remember(context.applicationContext){(context.applicationContext as RenovateApplication).settings}
    val savedMaterials by catalog.materials.collectAsState(initial=emptyList())
    var brand by remember{mutableStateOf(initial?.brand?.takeIf{it in allowedBrands}.orEmpty())}
    var faces by remember{mutableStateOf(initial?.surfaces?.filter{it==-1||it in plan.vertices.indices}?:listOf(-1)+plan.vertices.indices.toList())}
    var reserve by remember{mutableStateOf(initial?.reserve?.toPlainString()?:"10")}
    var entries by remember{mutableStateOf(initial?.lines?.map{WaterproofInput(it.role,it.value.toPlainString(),it.pack.toPlainString(),it.price.toPlainString(),it.variant)}?:emptyList())}
    var error by remember{mutableStateOf(false)}
    var preview by remember{mutableStateOf<WaterproofPlan?>(null)}
    fun selectBrand(value:String){
        require(value in allowedBrands)
        brand=value;preview=null;error=false
        entries=WaterproofEngine.products(value).map{p->
            val variant=if(value=="Kiilto"&&p.role==WetRole.TAPE)"100 mm" else ""
            val pack=WetAudit.waterproofPacks(value,p,variant).firstOrNull()?.toPlainString()?:"1"
            WaterproofInput(p.role,p.suggestedRate?.toPlainString()?:if(p.areaRate)"" else "0",pack,"0",variant)
        }
    }
    fun change(i:Int,next:WaterproofInput){entries=entries.toMutableList().also{it[i]=next};preview=null;error=false}
    fun build():WaterproofPlan{
        fun n(s:String)=DecimalInput.parse(s)
        require(brand in allowedBrands)
        val v=WaterproofPlan(brand,faces.sorted(),entries.map{WetLine(it.role,n(it.value),n(it.pack),n(it.price),it.variant.trim())},n(reserve),TileSavedCodec.fingerprint(plan))
        WaterproofEngine.calculate(plan,v)
        return v
    }
    val nf=java.text.NumberFormat.getNumberInstance().apply{maximumFractionDigits=3}
    val area=remember(plan,faces){runCatching{WaterproofEngine.area(plan,faces)}.getOrNull()}
    AlertDialog(onDismissRequest=close,title={Text(stringResource(R.string.room_waterproof))},text={
        Column(Modifier.heightIn(max=if(compactWindow())220.dp else 520.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(stringResource(R.string.room_wet_brand),style=MaterialTheme.typography.titleMedium)
            if(brand.isEmpty()){
                for(f in WetCatalogue.families.filter{it.brand in allowedBrands})OutlinedButton(onClick={selectBrand(f.brand)},modifier=Modifier.fillMaxWidth()){
                    Column(Modifier.fillMaxWidth()){Text(f.brand,style=MaterialTheme.typography.titleMedium);Text(f.name,style=MaterialTheme.typography.bodySmall)}
                }
            }else{
                OutlinedButton(enabled=allowedBrands.size>1,onClick={brand="";preview=null;error=false},modifier=Modifier.fillMaxWidth()){Text(brand+" · "+stringResource(R.string.room_wet_brand))}
                Text(stringResource(R.string.room_wet_note))
                Text(WetCatalogue.family(brand).name)
                Text(stringResource(R.string.wet_audit_film)+": "+WetAudit.membraneThicknessMm(brand)+" mm")
                Text(stringResource(R.string.repair_choose_surface))
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    val all=plan.vertices.indices.all{it in faces}
                    FilterChip(selected=all,onClick={faces=if(all)faces.filter{it<0}else (faces+plan.vertices.indices).distinct();preview=null},label={Text(stringResource(R.string.room_all_walls))})
                    for(i in listOf(-1)+plan.vertices.indices.toList())FilterChip(selected=i in faces,onClick={faces=if(i in faces)faces-i else faces+i;preview=null},label={Text(if(i<0)stringResource(R.string.tile_floor)else stringResource(R.string.tile_wall,i+1))})
                }
                Text((area?.let{nf.format(it)}?:"0")+" m²")
                Text(stringResource(R.string.room_wet_measure))
                OutlinedTextField(reserve,{reserve=it;preview=null},label={Text(stringResource(R.string.tile_reserve)+" (%)")},singleLine=true)
                for((i,e) in entries.withIndex()){
                    val product=WaterproofEngine.products(brand).single{it.role==e.role}
                    Text(product.name,style=MaterialTheme.typography.titleMedium)
                    OutlinedTextField(e.value,{change(i,e.copy(value=it))},label={Text(stringResource(if(product.areaRate)R.string.wet_rate else R.string.wet_quantity)+" ("+wetUnit(product.unit)+(if(product.areaRate)"/m²" else "")+")")},singleLine=true,modifier=Modifier.fillMaxWidth())
                    if(brand=="Kiilto"&&e.role==WetRole.TAPE)Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        for(v in listOf("100 mm","200 mm"))FilterChip(selected=e.variant==v,onClick={change(i,e.copy(variant=v,pack=WetAudit.waterproofPacks(brand,product,v).first().toPlainString()))},label={Text(v)})
                    }
                    if(product.variantRequired)OutlinedTextField(e.variant,{change(i,e.copy(variant=it))},label={Text(stringResource(R.string.wet_variant))},singleLine=true)
                    WetSavedProductPicker(WetPersonalCatalog.matches(savedMaterials,brand,product,variant=e.variant)){v->
                        val selected=WetPersonalCatalog.select(v.copy(price=v.priceIn(currency),currency=currency),brand,product,e.value,e.variant)
                        change(i,e.copy(pack=selected.pack,price=selected.price,value=selected.value,variant=selected.variant))
                    }
                    WetLabelImportButton(brand,product,e.variant){v->
                        val selected=WetPersonalCatalog.select(v.copy(price=v.priceIn(currency),currency=currency),brand,product,e.value,e.variant)
                        change(i,e.copy(pack=selected.pack,price=selected.price,value=selected.value,variant=selected.variant))
                    }
                    val packs=WetAudit.waterproofPacks(brand,product,e.variant)
                    if(packs.isNotEmpty())FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        for(pack in packs)FilterChip(selected=e.pack.toBigDecimalOrNull()?.compareTo(pack)==0,onClick={change(i,e.copy(pack=pack.toPlainString()))},label={Text(pack.toPlainString()+" "+wetUnit(product.unit))})
                    }else OutlinedTextField(e.pack,{change(i,e.copy(pack=it))},label={Text(stringResource(R.string.shop_package_size))},singleLine=true)
                    OutlinedTextField(e.price,{change(i,e.copy(price=it))},label={Text(stringResource(R.string.tile_price)+" ("+currency+")")},singleLine=true)
                    if(product.variantRequired){
                        TextButton(enabled=entries.size<30,onClick={entries=entries+e.copy(value="0",price="0",variant="");preview=null}){Text(stringResource(R.string.wet_add_variant))}
                        if(entries.count{it.role==e.role}>1)TextButton(onClick={entries=entries.filterIndexed{j,_->j!=i};preview=null}){Text(stringResource(R.string.delete))}
                    }
                    HorizontalDivider()
                }
                Button(onClick={try{preview=build();error=false;(context.applicationContext as RenovateApplication).completedAdEvent()}catch(_:Exception){error=true;preview=null}}){Text(stringResource(R.string.tile_calculate))}
                preview?.let{v->
                    val needs=remember(v){WaterproofEngine.calculate(plan,v)}
                    for(n in needs.filter{it.count>0})Text(n.name+" · "+nf.format(n.required)+" "+wetUnit(n.product.unit)+" · "+n.count+" × "+nf.format(n.pack))
                    Text(stringResource(R.string.tile_total)+" ("+currency+"): "+nf.format(needs.fold(BigDecimal.ZERO){a,b->a+b.cost}))
                }
            }
            if(error)Text(stringResource(R.string.wet_invalid),color=MaterialTheme.colorScheme.error)
        }
    },confirmButton={TextButton(enabled=preview!=null,onClick={preview?.let(save)}){Text(stringResource(R.string.save))}},dismissButton={TextButton(onClick=close){Text(stringResource(R.string.cancel))}})
}
