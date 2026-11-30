package fi.vladi.renovateit
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.tiles.*
import fi.vladi.renovateit.math.DecimalInput
import java.math.BigDecimal

internal fun wetUnit(unit:WetUnit)=when(unit){WetUnit.KG->"kg";WetUnit.L->"L";WetUnit.M->"m";WetUnit.PIECE->"×"}
@Composable internal fun WetMaterialDialog(grout:GroutChoice,initial:WetPlan?,floor:Boolean?,close:()->Unit,save:(WetPlan)->Unit){
    val brand=GroutCatalogue.family(grout).brand
    val family=WetCatalogue.family(brand)
    val products=remember(grout){WetCatalogue.products(brand,grout)}
    fun old(p:WetProduct)=initial?.lines?.firstOrNull{it.role==p.role}
    var values by rememberSaveable(grout.brand,grout.colour){mutableStateOf<List<String>>(ArrayList(products.map{p->old(p)?.value?.toPlainString()?:p.suggestedRate?.toPlainString()?:if(p.areaRate)"" else "0"}))}
    var packs by rememberSaveable(grout.brand,grout.colour){mutableStateOf<List<String>>(ArrayList(products.map{p->old(p)?.pack?.toPlainString()?:p.sizes.firstOrNull()?.toPlainString().orEmpty()}))}
    var prices by rememberSaveable(grout.brand,grout.colour){mutableStateOf<List<String>>(ArrayList(products.map{p->old(p)?.price?.toPlainString().orEmpty()}))}
    var types by rememberSaveable(grout.brand,grout.colour){mutableStateOf<List<String>>(ArrayList(products.map{p->old(p)?.variant.orEmpty()}))}
    var width by rememberSaveable{mutableStateOf(initial?.siliconeWidth?.toPlainString()?:"5")}
    var depth by rememberSaveable{mutableStateOf(initial?.siliconeDepth?.toPlainString()?:"5")}
    var invalid by remember{mutableStateOf(false)}
    val browser=LocalUriHandler.current
    fun parse(s:String)=DecimalInput.parse(s)
    val keyboard=KeyboardOptions(keyboardType=KeyboardType.Decimal)
    val rateLabel=stringResource(R.string.wet_rate)
    val quantityLabel=stringResource(R.string.wet_quantity)
    val packLabel=stringResource(R.string.shop_package_size)
    val priceLabel=stringResource(R.string.tile_price)
    AlertDialog(onDismissRequest=close,title={Text(brand+" · "+family.name)},text={
        Column(Modifier.heightIn(max=if(compactWindow())180.dp else 460.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(stringResource(R.string.wet_note))
            TextButton(onClick={runCatching{browser.openUri(family.source)}}){Text(stringResource(R.string.palette_source))}
            Text(stringResource(R.string.wet_details))
            if(invalid)Text(stringResource(R.string.wet_invalid),color=MaterialTheme.colorScheme.error)
            for((i,p) in products.withIndex()){
                Text(p.name,style=MaterialTheme.typography.titleSmall)
                val u=if(p.role==WetRole.SILICONE)"m" else wetUnit(p.unit)
                OutlinedTextField(values[i],{v->values=ArrayList(values).also{it[i]=v}},label={Text((if(p.areaRate)rateLabel else quantityLabel)+" ("+u+(if(p.areaRate)"/m²" else "")+")")},keyboardOptions=keyboard,singleLine=true,modifier=Modifier.fillMaxWidth())
                if(p.role==WetRole.SILICONE){
                    OutlinedTextField(width,{width=it},label={Text(stringResource(R.string.wet_width)+" (mm)")},singleLine=true,keyboardOptions=keyboard)
                    OutlinedTextField(depth,{depth=it},label={Text(stringResource(R.string.wet_depth)+" (mm)")},singleLine=true,keyboardOptions=keyboard)
                }
                if(p.variantRequired)OutlinedTextField(types[i],{v->types=ArrayList(types).also{it[i]=v}},label={Text(stringResource(R.string.wet_variant))},singleLine=true)
                if(p.sizes.isNotEmpty())Text(p.sizes.joinToString(" / "){it.toPlainString()}+" "+wetUnit(p.unit),style=MaterialTheme.typography.bodySmall)
                OutlinedTextField(packs[i],{v->packs=ArrayList(packs).also{it[i]=v}},label={Text(packLabel+" ("+wetUnit(p.unit)+")")},singleLine=true,keyboardOptions=keyboard,modifier=Modifier.fillMaxWidth())
                OutlinedTextField(prices[i],{v->prices=ArrayList(prices).also{it[i]=v}},label={Text(priceLabel)},singleLine=true,keyboardOptions=keyboard,modifier=Modifier.fillMaxWidth())
                HorizontalDivider()
            }
        }
    },confirmButton={TextButton(onClick={
        try{
            val lines=products.mapIndexed{i,p->
                val v=parse(values[i])
                val pack=if(v.signum()==0&&packs[i].isBlank())BigDecimal.ONE else parse(packs[i])
                val price=if(v.signum()==0&&prices[i].isBlank())BigDecimal.ZERO else parse(prices[i])
                WetLine(p.role,v,pack,price,types[i].trim())
            }
            val plan=WetPlan(brand,grout,lines,parse(width),parse(depth))
            WetEngine.validateSurface(plan,floor)
            require(WetCodec.encode(plan).length<=2500)
            save(plan)
        }catch(_:Exception){invalid=true}
    }){Text(stringResource(R.string.save))}},dismissButton={TextButton(onClick=close){Text(stringResource(R.string.cancel))}})
}
