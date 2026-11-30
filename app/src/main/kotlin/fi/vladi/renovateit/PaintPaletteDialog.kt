package fi.vladi.renovateit
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.painting.*

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun PaintPaletteDialog(close:()->Unit,select:(ShadeRef)->Unit){
    var manufacturer by rememberSaveable{mutableStateOf(PaintPalette.manufacturers.first())}
    var query by rememberSaveable{mutableStateOf("")}
    val results=remember(manufacturer,query){PaintPalette.search(manufacturer,query)}
    val counts=remember{PaintPalette.entries.groupingBy{it.shade.manufacturer}.eachCount()}
    val browser=LocalUriHandler.current
    AlertDialog(onDismissRequest=close,title={Text(stringResource(R.string.palette_title))},text={
        Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
            LazyRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                items(PaintPalette.manufacturers,key={it}){brand->
                    FilterChip(selected=manufacturer==brand,onClick={manufacturer=brand;query=""},label={Text("$brand (${counts.getValue(brand)})")})
                }
            }
            OutlinedTextField(query,{query=it.take(80)},label={Text(stringResource(R.string.palette_search))},singleLine=true,modifier=Modifier.fillMaxWidth())
            Text(stringResource(R.string.palette_note),style=MaterialTheme.typography.bodySmall)
            TextButton(onClick={runCatching{browser.openUri(PaintPalette.catalogue(manufacturer))}}){Text(stringResource(R.string.palette_catalogue))}
            if(results.isEmpty())Text(stringResource(R.string.shop_empty))
            LazyColumn(Modifier.heightIn(max=if(compactWindow())120.dp else 300.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                items(results,key={it.shade.identity}){entry->
                    ElevatedCard(onClick={select(entry.shade)},modifier=Modifier.fillMaxWidth()){
                        Row(Modifier.padding(8.dp),verticalAlignment=Alignment.CenterVertically){
                            Canvas(Modifier.size(44.dp)){drawRect(Color(0xff000000.toInt() or entry.shade.rgb))}
                            Column(Modifier.weight(1f).padding(start=8.dp)){
                                Text(if(entry.shade.code==entry.shade.name)entry.shade.code else entry.shade.code+" · "+entry.shade.name)
                                Text(entry.collection+" · #"+String.format(java.util.Locale.ROOT,"%06X",entry.shade.rgb),style=MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    TextButton(onClick={runCatching{browser.openUri(entry.source)}}){Text(stringResource(R.string.palette_source))}
                }
            }
        }
    },confirmButton={TextButton(onClick=close){Text(stringResource(R.string.back))}})
}
