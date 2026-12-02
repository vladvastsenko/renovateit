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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.tiles.*
import fi.vladi.renovateit.math.DecimalInput
import java.math.BigDecimal

internal fun wetUnit(unit:WetUnit)=when(unit){WetUnit.KG->"kg";WetUnit.L->"L";WetUnit.M->"m";WetUnit.PIECE->"×"}
@Composable internal fun WetMaterialDialog(grout:GroutChoice,initial:WetPlan?,floor:Boolean?,tileDimensions:Triple<Long,Long,Long>?,close:()->Unit,save:(WetPlan)->Unit){
    val currency=LocalProjectMarket.current.currency
    val context=LocalContext.current
    val catalog=remember(context.applicationContext){(context.applicationContext as RenovateApplication).settings}
    val savedMaterials by catalog.materials.collectAsState(initial=emptyList())
    val brand=GroutCatalogue.family(grout).brand
    val family=WetCatalogue.family(brand)
    val products=remember(grout){WetCatalogue.products(brand,grout)}
    val defaults=initial?.lines
    var roles by rememberSaveable(grout.brand,grout.colour){mutableStateOf<List<String>>(ArrayList(defaults?.map{it.role.name}?:products.map{it.role.name}))}
    var values by rememberSaveable(grout.brand,grout.colour){mutableStateOf<List<String>>(ArrayList(defaults?.map{it.value.toPlainString()}?:products.map{p->p.suggestedRate?.toPlainString()?:if(p.areaRate)"" else "0"}))}
    var packs by rememberSaveable(grout.brand,grout.colour){mutableStateOf<List<String>>(ArrayList(defaults?.map{it.pack.toPlainString()}?:products.map{p->(WetAudit.purchasePacks(grout,p).firstOrNull()?:p.packageHint)?.toPlainString().orEmpty()}))}
    var prices by rememberSaveable(grout.brand,grout.colour){mutableStateOf<List<String>>(ArrayList(defaults?.map{it.price.toPlainString()}?:products.map{""}))}
    var types by rememberSaveable(grout.brand,grout.colour){mutableStateOf<List<String>>(ArrayList(defaults?.map{it.variant}?:products.map{""}))}
    var groutDepth by rememberSaveable{mutableStateOf("")}
    var groutFactor by rememberSaveable{mutableStateOf(if(brand=="Mapei")"1.6" else "")}
    fun add(role:String){if(roles.size>=20)return;roles=ArrayList(roles+role);values=ArrayList(values+"0");packs=ArrayList(packs+"1");prices=ArrayList(prices+"");types=ArrayList(types+"")}
    fun remove(i:Int){
        roles=ArrayList(roles.filterIndexed{j,_->j!=i});values=ArrayList(values.filterIndexed{j,_->j!=i});packs=ArrayList(packs.filterIndexed{j,_->j!=i});prices=ArrayList(prices.filterIndexed{j,_->j!=i});types=ArrayList(types.filterIndexed{j,_->j!=i})
    }
    var width by rememberSaveable{mutableStateOf(initial?.siliconeWidth?.toPlainString()?:"5")}
    var depth by rememberSaveable{mutableStateOf(initial?.siliconeDepth?.toPlainString()?:"5")}
    var invalid by remember{mutableStateOf(false)}
    val browser=LocalUriHandler.current
    fun parse(s:String)=DecimalInput.parse(s)
    val keyboard=KeyboardOptions(keyboardType=KeyboardType.Decimal)
    val rateLabel=stringResource(R.string.wet_rate)
    val quantityLabel=stringResource(R.string.wet_quantity)
    val packLabel=stringResource(R.string.shop_package_size)
    val priceLabel=stringResource(R.string.tile_price)+" ("+currency+")"
    AlertDialog(onDismissRequest=close,title={Text(brand+" · "+family.name)},text={
        Column(Modifier.heightIn(max=if(compactWindow())180.dp else 460.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(stringResource(R.string.wet_note))
            TextButton(onClick={runCatching{browser.openUri(family.source)}}){Text(stringResource(R.string.palette_source))}
            Text(stringResource(R.string.wet_details))
            Text(stringResource(R.string.wet_audit_film)+": "+WetAudit.membraneThicknessMm(brand)+" mm",style=MaterialTheme.typography.bodySmall)
            if(brand=="Kiilto")Text(stringResource(R.string.wet_audit_drain),style=MaterialTheme.typography.bodySmall)
            if(invalid)Text(stringResource(R.string.wet_invalid),color=MaterialTheme.colorScheme.error)
            for(i in roles.indices){
                val p=products.single{it.role.name==roles[i]}
                Text(p.name,style=MaterialTheme.typography.titleSmall)
                p.rateContext?.let{Text(stringResource(R.string.wet_trowel)+": "+it,style=MaterialTheme.typography.bodySmall)}
                val u=if(p.role==WetRole.SILICONE)"m" else wetUnit(p.unit)
                OutlinedTextField(values[i],{v->values=ArrayList(values).also{it[i]=v}},label={Text((if(p.areaRate)rateLabel else quantityLabel)+" ("+u+(if(p.areaRate)"/m²" else "")+")")},keyboardOptions=keyboard,singleLine=true,modifier=Modifier.fillMaxWidth())
                if(p.role==WetRole.GROUT && tileDimensions!=null){
                    val range=WetAudit.jointRange(grout)
                    Text(stringResource(R.string.tile_joint)+": "+range.minMm+"–"+range.maxMm+" mm",style=MaterialTheme.typography.bodySmall)
                    if(brand=="SCHÖNOX")Text(stringResource(R.string.wet_audit_schonox),style=MaterialTheme.typography.bodySmall)
                    OutlinedTextField(groutDepth,{groutDepth=it},label={Text(stringResource(R.string.wet_grout_depth)+" (mm)")},singleLine=true,keyboardOptions=keyboard)
                    OutlinedTextField(groutFactor,{groutFactor=it},label={Text(stringResource(R.string.wet_grout_factor)+" (kg/L)")},singleLine=true,keyboardOptions=keyboard)
                    TextButton(onClick={try{
                        WetAudit.validateJoint(grout,tileDimensions.third)
                        WetAudit.validateGroutDepth(grout,parse(groutDepth))
                        val rate=WetEngine.groutRate(tileDimensions.first,tileDimensions.second,tileDimensions.third,parse(groutDepth),parse(groutFactor))
                        values=ArrayList(values).also{it[i]=rate.stripTrailingZeros().toPlainString()};invalid=false
                    }catch(_:Exception){invalid=true}}){Text(stringResource(R.string.wet_grout_formula))}
                }
                if(p.role==WetRole.SILICONE){
                    OutlinedTextField(width,{width=it},label={Text(stringResource(R.string.wet_width)+" (mm)")},singleLine=true,keyboardOptions=keyboard)
                    OutlinedTextField(depth,{depth=it},label={Text(stringResource(R.string.wet_depth)+" (mm)")},singleLine=true,keyboardOptions=keyboard)
                }
                if(brand=="Kiilto" && p.role==WetRole.TAPE){
                    Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        for(option in listOf("100 mm","200 mm"))FilterChip(selected=types[i]==option,onClick={types=ArrayList(types).also{it[i]=option};if(option=="200 mm" && packs[i]=="100")packs=ArrayList(packs).also{it[i]="25"}},label={Text(option)})
                    }
                }
                if(p.variantRequired)OutlinedTextField(types[i],{v->types=ArrayList(types).also{it[i]=v}},label={Text(stringResource(R.string.wet_variant))},singleLine=true)
                val matches=WetPersonalCatalog.matches(savedMaterials,brand,p,grout,types[i])
                WetSavedProductPicker(matches){v->
                    val selected=WetPersonalCatalog.select(v.copy(price=v.priceIn(currency),currency=currency),brand,p,values[i],types[i],grout)
                    packs=ArrayList(packs).also{it[i]=selected.pack};prices=ArrayList(prices).also{it[i]=selected.price}
                    values=ArrayList(values).also{it[i]=selected.value};types=ArrayList(types).also{it[i]=selected.variant}
                    invalid=false
                }
                WetLabelImportButton(brand,p,types[i],grout){v->
                    val selected=WetPersonalCatalog.select(v.copy(price=v.priceIn(currency),currency=currency),brand,p,values[i],types[i],grout)
                    packs=ArrayList(packs).also{it[i]=selected.pack};prices=ArrayList(prices).also{it[i]=selected.price}
                    values=ArrayList(values).also{it[i]=selected.value};types=ArrayList(types).also{it[i]=selected.variant}
                    invalid=false
                }
                val verifiedPacks=WetAudit.purchasePacks(grout,p,types[i])
                if(verifiedPacks.isNotEmpty())Text(verifiedPacks.joinToString(" / "){it.toPlainString()}+" "+wetUnit(p.unit),style=MaterialTheme.typography.bodySmall)
                OutlinedTextField(packs[i],{v->packs=ArrayList(packs).also{it[i]=v}},label={Text(packLabel+" ("+wetUnit(p.unit)+")")},singleLine=true,keyboardOptions=keyboard,modifier=Modifier.fillMaxWidth())
                OutlinedTextField(prices[i],{v->prices=ArrayList(prices).also{it[i]=v}},label={Text(priceLabel)},singleLine=true,keyboardOptions=keyboard,modifier=Modifier.fillMaxWidth())
                if(p.variantRequired){
                    TextButton(enabled=roles.size<20,onClick={add(p.role.name)}){Text(stringResource(R.string.wet_add_variant))}
                    if(roles.count{it==p.role.name}>1)TextButton(onClick={remove(i)}){Text(stringResource(R.string.delete))}
                }
                HorizontalDivider()
            }
        }
    },confirmButton={TextButton(onClick={
        try{
            val lines=roles.mapIndexed{i,role->
                val p=products.single{it.role.name==role}
                val v=parse(values[i])
                val pack=if(v.signum()==0&&packs[i].isBlank())BigDecimal.ONE else parse(packs[i])
                val price=if(v.signum()==0&&prices[i].isBlank())BigDecimal.ZERO else parse(prices[i])
                WetLine(p.role,v,pack,price,types[i].trim())
            }
            val plan=WetPlan(brand,grout,lines,parse(width),parse(depth))
            WetEngine.validateSurface(plan,floor)
            requireNotNull(tileDimensions)
            WetAudit.validatePurchase(plan,tileDimensions.third)
            require(WetCodec.encode(plan).length<=2500)
            save(plan)
        }catch(_:Exception){invalid=true}
    }){Text(stringResource(R.string.save))}},dismissButton={TextButton(onClick=close){Text(stringResource(R.string.cancel))}})
}
