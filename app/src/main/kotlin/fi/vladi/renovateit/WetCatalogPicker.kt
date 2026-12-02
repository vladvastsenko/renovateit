package fi.vladi.renovateit

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.math.CatalogKind
import fi.vladi.renovateit.math.CatalogMaterial
import fi.vladi.renovateit.math.CatalogCodec
import fi.vladi.renovateit.math.MaterialLabelParser
import fi.vladi.renovateit.tiles.*
import java.util.UUID

internal fun catalogWetUnit(unit:String)=WetUnit.entries.firstOrNull{it.name==unit}?.let(::wetUnit).orEmpty()

@Composable internal fun WetCatalogProductPicker(enabled:Boolean,select:(CatalogMaterial)->Unit){
    var open by rememberSaveable{mutableStateOf(false)}
    var brand by rememberSaveable{mutableStateOf("Kiilto")}
    var query by rememberSaveable{mutableStateOf("")}
    val cards=remember{WetPersonalCatalog.templates()}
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
    val currency=LocalProjectMarket.current.currency
    var mismatch by remember{mutableStateOf(false)}
    var open by remember{mutableStateOf(false)}
    OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.catalog_choose))}
    if(mismatch)Text(stringResource(R.string.catalog_price_currency_note)+" ("+currency+")",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
    if(open)AlertDialog(onDismissRequest={open=false},title={Text(stringResource(R.string.catalog_waterproofing))},text={
        LazyColumn(Modifier.heightIn(max=if(compactWindow())160.dp else 320.dp)){
            items(matches,key={it.id}){v->
                TextButton(onClick={open=false;mismatch=v.currency!=currency&&v.price.toBigDecimalOrNull()?.signum()==1;select(v)},modifier=Modifier.fillMaxWidth()){
                    Text(listOf(v.name,v.color,v.pack+" "+catalogWetUnit(v.wetUnit),v.price+" "+v.currency).filter{it.isNotBlank()}.joinToString(" · "))
                }
            }
        }
    },confirmButton={TextButton(onClick={open=false}){Text(stringResource(R.string.cancel))}})
}


/** Photo entry for an already selected audited system product. The photograph
 * cannot authorize a different brand, package or consumption outside the system. */
@Composable internal fun WetLabelImportButton(brand:String,product:WetProduct,variant:String,grout:GroutChoice?=null,apply:(CatalogMaterial)->Unit){
    val context=LocalContext.current
    val repo=remember(context.applicationContext){(context.applicationContext as RenovateApplication).settings}
    val scope=rememberCoroutineScope()
    var open by rememberSaveable{mutableStateOf(false)}
    var failed by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var draftRaw by rememberSaveable{mutableStateOf("")}
    fun review(card:CatalogMaterial){failed=false;draftRaw=CatalogCodec.encode(listOf(card))}
    fun matches(v:CatalogMaterial)=WetPersonalCatalog.matches(listOf(v),brand,product,grout,variant).isNotEmpty()
    fun useCard(card:CatalogMaterial){
        if(!matches(card)){failed=true;return}
        busy=true;failed=false
        scope.launch{try{repo.saveMaterial(card);apply(card);draftRaw=""}
            catch(e:CancellationException){throw e}
            catch(_:Exception){failed=true}finally{busy=false}}
    }
    OutlinedButton(enabled=!busy,onClick={failed=false;open=true},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.material_label_photo))}
    EuropeanRetailSearch(brand+" "+product.name,!busy,setOf(CatalogKind.WATERPROOFING),onProduct=::review){failed=true}
    if(failed)Text(stringResource(R.string.wet_invalid),color=MaterialTheme.colorScheme.error)
    if(draftRaw.isNotBlank()){
        val draft=remember(draftRaw){CatalogCodec.decode(draftRaw).single()}
        CatalogEdit(draft,"",setOf(CatalogKind.WATERPROOFING),busy,failed,{draftRaw="";failed=false},null,save=::useCard)
    }
    if(open)MaterialLabelDialog(CatalogKind.WATERPROOFING,close={open=false},candidateFilter=::matches){label,selected->
        open=false
        if(selected==null){failed=true}
        else{
            val card=selected.copy(id=UUID.randomUUID().toString(),photo=selected.photo.ifBlank{label.photo},barcode=if(MaterialLabelParser.sameCode(label.barcode,selected.barcode))label.barcode else selected.barcode)
            review(card)
        }
    }
}
