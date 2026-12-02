package fi.vladi.renovateit

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import fi.vladi.renovateit.math.*

@Composable internal fun RetailImportButton(kind:CatalogKind,enabled:Boolean,expectedBarcode:String="",accept:(CatalogMaterial)->Unit){
    var open by rememberSaveable{mutableStateOf(false)}
    var link by rememberSaveable{mutableStateOf("")}
    var browser by rememberSaveable{mutableStateOf("")}
    var page by remember{mutableStateOf<SelectedStorePage?>(null)}
    var failed by remember{mutableStateOf(false)}
    OutlinedButton(enabled=enabled,onClick={open=true;failed=false},modifier=Modifier.fillMaxWidth()){
        Text(stringResource(R.string.catalog_load_product)+" · "+stringResource(R.string.catalog_store_search))
    }
    if(open)AlertDialog(onDismissRequest={open=false},title={Text(stringResource(R.string.catalog_load_product))},text={
        Column{
            OutlinedTextField(link,{link=it.take(2048);failed=false},label={Text(stringResource(R.string.catalog_product_link))},modifier=Modifier.fillMaxWidth())
            if(failed)Text(stringResource(R.string.catalog_import_failed),color=MaterialTheme.colorScheme.error)
        }
    },confirmButton={TextButton(enabled=link.isNotBlank(),onClick={
        val u=runCatching{SharedProductLink.normalize(link)}.getOrNull()
        if(u==null)failed=true else{open=false;browser=u;page=null}
    }){Text(stringResource(R.string.catalog_load_product))}},dismissButton={TextButton(onClick={open=false}){Text(stringResource(R.string.cancel))}})
    if(browser.isNotBlank())StoreBrowser(browser,close={browser="";page=null}){page=it}
    page?.let{v->StorePageReview(v,setOf(kind),expectedBarcode,close={page=null}){card->page=null;browser="";accept(card)}}
}
