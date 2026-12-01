package fi.vladi.renovateit

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.math.CatalogKind
import fi.vladi.renovateit.math.CatalogMaterial
import java.util.UUID

/** Offline cards, sourced from manufacturer technical information.
 * Coverage uses the lower end of the published range as an editable planning
 * assumption. Price is not supplied. Each card is one actual pack size. */
internal fun builtinPaintCards():List<CatalogMaterial>{
    fun cards(brand:String,name:String,kind:CatalogKind,url:String,rate:String,vararg volumes:String)=
        volumes.map{v->CatalogMaterial(UUID.randomUUID().toString(),kind,name,brand,volume=v,rate=rate,sourceUrl=url)}
    return cards("Teknos","TEKNOCEILING 02",CatalogKind.PAINT,"https://www.teknos.com/fi-FI/tuotteet/teknoceiling-02/","5","2.7","9")+
        cards("Tikkurila","Siro Himmeä",CatalogKind.PAINT,"https://tikkurila.fi/tuotteet/siro-himmea","8","0.9","2.7","7.2","9","18")+
        cards("Tikkurila","Siro 2",CatalogKind.PRIMER,"https://tikkurila.fi/tuotteet/siro-2","8","2.7","9","18")
}
@Composable internal fun BuiltinPaintPicker(allowed:Set<CatalogKind>,enabled:Boolean,select:(CatalogMaterial)->Unit){
    val cards=remember(allowed){builtinPaintCards().filter{it.kind in allowed}}
    var open by rememberSaveable{mutableStateOf(false)}
    if(cards.isEmpty())return
    OutlinedButton(enabled=enabled,onClick={open=true},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.catalog_products))}
    if(open)AlertDialog(onDismissRequest={open=false},title={Text(stringResource(R.string.catalog_products))},text={
        Column{
            Text(stringResource(R.string.catalog_product_note),style=MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.paint_price_note),style=MaterialTheme.typography.bodySmall)
            LazyColumn(Modifier.heightIn(max=300.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                items(cards,key={it.id}){v->OutlinedCard(onClick={open=false;select(v)},modifier=Modifier.fillMaxWidth()){
                    Column(Modifier.padding(10.dp)){
                        Text(v.displayName,style=MaterialTheme.typography.titleMedium)
                        Text(v.volume+" L · "+v.rate+" m²/L")
                    }
                }}
            }
        }
    },confirmButton={TextButton(onClick={open=false}){Text(stringResource(R.string.cancel))}})
}
