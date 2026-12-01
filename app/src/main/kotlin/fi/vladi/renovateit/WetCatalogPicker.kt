package fi.vladi.renovateit

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.math.CatalogKind
import fi.vladi.renovateit.math.CatalogMaterial
import fi.vladi.renovateit.tiles.*
import java.util.UUID

internal fun catalogWetUnit(unit:String)=WetUnit.entries.firstOrNull{it.name==unit}?.let(::wetUnit).orEmpty()

/** Reuse the audited system catalogue, not a second set of consumption rules.
 * Each package is a selectable independent card; unknown prices and sizes require confirmation. */
private fun wetCards():List<CatalogMaterial>{
    val cards=mutableListOf<CatalogMaterial>()
    fun add(brand:String,p:WetProduct,url:String,variant:String="",packs:List<java.math.BigDecimal>){
        for(pack in packs.map{it.stripTrailingZeros().toPlainString()}.ifEmpty{listOf("")}){
            cards+=CatalogMaterial("template-"+cards.size,CatalogKind.WATERPROOFING,p.name,brand,
                color=variant,pack=pack,rate=p.suggestedRate?.stripTrailingZeros()?.toPlainString().orEmpty(),
                sourceUrl=url,wetUnit=p.unit.name)
        }
    }
    for(f in WetCatalogue.families)for(p in f.products){
        val variants=if(f.brand=="Kiilto"&&p.role==WetRole.TAPE)listOf("100 mm","200 mm")else listOf("")
        for(v in variants)add(f.brand,p,f.source,v,WetAudit.waterproofPacks(f.brand,p,v))
    }
    for(g in GroutCatalogue.families)for(c in g.colours){
        val choice=GroutCatalogue.choice(g.key,c)
        for(p in WetCatalogue.products(g.brand,choice).filter{it.role==WetRole.GROUT||it.role==WetRole.SILICONE}){
            add(g.brand,p,if(p.role==WetRole.GROUT)g.groutSource else g.siliconeSource,packs=WetAudit.purchasePacks(choice,p))
        }
    }
    return cards.distinctBy{listOf(it.brand,it.name,it.color,it.pack,it.wetUnit)}
}

@Composable internal fun WetCatalogProductPicker(enabled:Boolean,select:(CatalogMaterial)->Unit){
    var open by rememberSaveable{mutableStateOf(false)}
    var brand by rememberSaveable{mutableStateOf("Kiilto")}
    var query by rememberSaveable{mutableStateOf("")}
    val cards=remember{wetCards()}
    val browser=LocalUriHandler.current
    OutlinedButton(enabled=enabled,onClick={open=true;query=""},modifier=Modifier.fillMaxWidth()){
        Text(stringResource(R.string.catalog_products))
    }
    if(open)AlertDialog(onDismissRequest={open=false},title={Text(stringResource(R.string.catalog_waterproofing))},text={
        Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text(stringResource(R.string.wet_note),style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(query,{query=it},label={Text(stringResource(R.string.catalog_search))},singleLine=true)
            LazyColumn(Modifier.heightIn(max=if(compactWindow())180.dp else 360.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                item{
                    Column{
                        for(f in WetCatalogue.families)FilterChip(selected=brand==f.brand,onClick={brand=f.brand;query=""},label={Text(f.brand)})
                    }
                }
                items(cards.filter{it.brand==brand&&(it.name+" "+it.color).contains(query,true)},key={it.id}){v->
                    OutlinedCard(Modifier.fillMaxWidth()){
                        Column(Modifier.padding(8.dp)){
                            Text(v.name,style=MaterialTheme.typography.titleMedium)
                            if(v.color.isNotBlank())Text(v.color)
                            if(v.pack.isNotBlank())Text(v.pack+" "+catalogWetUnit(v.wetUnit))
                            if(v.rate.isNotBlank())Text(v.rate+" "+catalogWetUnit(v.wetUnit)+"/m²")
                            TextButton(onClick={runCatching{browser.openUri(v.sourceUrl)}}){Text(stringResource(R.string.catalog_official))}
                            Button(onClick={open=false;select(v.copy(id=UUID.randomUUID().toString()))},modifier=Modifier.fillMaxWidth()){
                                Text(stringResource(R.string.catalog_add))
                            }
                        }
                    }
                }
            }
        }
    },confirmButton={TextButton(onClick={open=false}){Text(stringResource(R.string.cancel))}})
}

@Composable internal fun WetSavedProductPicker(matches:List<CatalogMaterial>,select:(CatalogMaterial)->Unit){
    if(matches.isEmpty())return
    var open by remember{mutableStateOf(false)}
    OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.catalog_choose))}
    if(open)AlertDialog(onDismissRequest={open=false},title={Text(stringResource(R.string.catalog_waterproofing))},text={
        LazyColumn(Modifier.heightIn(max=if(compactWindow())160.dp else 320.dp)){
            items(matches,key={it.id}){v->
                TextButton(onClick={open=false;select(v)},modifier=Modifier.fillMaxWidth()){
                    Text(listOf(v.name,v.color,v.pack+" "+catalogWetUnit(v.wetUnit),v.price).filter{it.isNotBlank()}.joinToString(" · "))
                }
            }
        }
    },confirmButton={TextButton(onClick={open=false}){Text(stringResource(R.string.cancel))}})
}
