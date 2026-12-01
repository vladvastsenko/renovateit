package fi.vladi.renovateit
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.tiles.*
@Composable internal fun GroutPicker(close:()->Unit,allowedBrands:Set<String> = GroutCatalogue.families.map{it.brand}.toSet(),floor:Boolean?=null,select:(GroutChoice)->Unit){
    val families=GroutCatalogue.families.filter{it.brand in allowedBrands&&(it.brand!="Weber"||floor==null||(if(floor)it.key=="Weber rapid grout" else it.key=="Weber"))}
    if(families.isEmpty())return
    var brand by rememberSaveable{mutableStateOf(families.first().key)}
    var search by rememberSaveable{mutableStateOf("")}
    val f=families.firstOrNull{it.key==brand}?:families.first()
    val browser=LocalUriHandler.current
    var referenceOpen by rememberSaveable{mutableStateOf(false)}
    AlertDialog(onDismissRequest=close,title={Text(stringResource(R.string.grout_title))},text={
        Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
            LazyRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                items(families.map{it.brand}.distinct(),key={it}){item->
                    FilterChip(selected=f.brand==item,onClick={brand=families.first{it.brand==item}.key;search=""},label={Text(item)})
                }
            }
            val collections=families.filter{it.brand==f.brand}
            if(collections.size>1)LazyRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                items(collections,key={it.key}){item->FilterChip(selected=f.key==item.key,onClick={brand=item.key;search=""},label={Text(item.grout)})}
            }else Text(f.grout)
            TextButton(onClick={referenceOpen=true}){Text(stringResource(R.string.grout_materials))}
            OutlinedTextField(search,{search=it.take(80)},label={Text(stringResource(R.string.palette_search))},singleLine=true)
            Text(stringResource(R.string.grout_note),style=MaterialTheme.typography.bodySmall)
            TextButton(onClick={runCatching{browser.openUri(f.chart)}}){Text(stringResource(R.string.palette_catalogue))}
            LazyColumn(Modifier.heightIn(max=if(compactWindow())100.dp else 300.dp)){
                items(f.colours.filter{it.contains(search.trim(),ignoreCase=true)},key={it}){colour->
                    ElevatedCard(onClick={select(GroutCatalogue.choice(f.key,colour))},modifier=Modifier.fillMaxWidth().padding(vertical=2.dp)){
                        Column(Modifier.padding(8.dp)){
                            Text(colour)
                            Text(stringResource(R.string.grout_match)+": "+GroutCatalogue.siliconeFor(GroutCatalogue.choice(f.key,colour)),style=MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    },confirmButton={RenovateBackButton(onClick=close)})
    if(referenceOpen){
        val ref=TileMaterials.forBrand(f.brand)
        AlertDialog(onDismissRequest={referenceOpen=false},title={Text(f.brand)},text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text(stringResource(R.string.paint_primer)+": "+ref.primer)
                Text(stringResource(R.string.grout_waterproofing)+": "+ref.waterproofing)
                Text(stringResource(R.string.grout_adhesive)+": "+ref.adhesive)
                Text(stringResource(R.string.grout_reference_note))
                TextButton(onClick={runCatching{browser.openUri(ref.source)}}){Text(stringResource(R.string.palette_source))}
            }
        },confirmButton={RenovateBackButton(onClick={referenceOpen=false})})
    }
}
