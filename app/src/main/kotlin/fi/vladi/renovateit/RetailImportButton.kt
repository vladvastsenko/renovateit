package fi.vladi.renovateit

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.math.*
import kotlinx.coroutines.*
import java.util.UUID

/** Paste the selected store link. Preview must be confirmed before it changes the card. */
@Composable internal fun RetailImportButton(kind:CatalogKind,enabled:Boolean,expectedBarcode:String="",accept:(CatalogMaterial)->Unit){
    var open by rememberSaveable{mutableStateOf(false)}
    var link by rememberSaveable{mutableStateOf("")}
    var product by remember{mutableStateOf<CatalogMaterial?>(null)}
    var failed by remember{mutableStateOf(false)}
    var mismatch by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    var job by remember{mutableStateOf<Job?>(null)}
    fun close(){job?.cancel();busy=false;open=false}
    OutlinedButton(enabled=enabled,onClick={open=true;product=null;failed=false;mismatch=false},modifier=Modifier.fillMaxWidth()){
        Text(stringResource(R.string.catalog_load_product)+" · "+stringResource(R.string.catalog_store_search))
    }
    if(open)AlertDialog(onDismissRequest=::close,title={Text(stringResource(R.string.catalog_load_product))},text={
        Column(Modifier.heightIn(max=if(compactWindow())220.dp else 440.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(stringResource(R.string.catalog_confirm_import),style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(link,{link=it.take(2048);product=null;failed=false;mismatch=false},enabled=!busy,label={Text(stringResource(R.string.catalog_product_link))},modifier=Modifier.fillMaxWidth())
            Button(enabled=!busy&&link.isNotBlank(),onClick={
                busy=true;failed=false;mismatch=false;product=null
                job=scope.launch{try{
                    val v=runInterruptible(Dispatchers.IO){
                        val start=RetailProductSource.normalize(link)
                        val (url,html)=fetchHtml(start){RetailProductSource.redirect(start,it)}
                        RetailProductSource.parse(url,kind,html,UUID.randomUUID().toString(),expectedBarcode.takeIf{MaterialLabelParser.gtin(it)!=null}.orEmpty())
                    }
                    if(MaterialLabelParser.gtin(expectedBarcode)!=null)ProductBarcode.verify(expectedBarcode,v.barcode)
                    product=v
                }catch(e:CancellationException){throw e}catch(_:ProductBarcodeMismatch){mismatch=true}catch(_:Exception){failed=true}finally{busy=false}}
            },modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.catalog_load_product))}
            if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(mismatch)Text(stringResource(R.string.catalog_gtin_unconfirmed),color=MaterialTheme.colorScheme.error)
            if(failed)Text(stringResource(R.string.catalog_import_failed),color=MaterialTheme.colorScheme.error)
            product?.let{v->
                Text(v.displayName,style=MaterialTheme.typography.titleMedium)
                if(v.barcode.isNotBlank())Text(v.barcode)
                if(v.width.isNotBlank()&&v.length.isNotBlank())Text(v.width+" × "+v.length+" mm")
                if(v.volume.isNotBlank())Text(v.volume+" L")
                if(v.pack.isNotBlank())Text(v.pack+" "+v.wetUnit)
                if(v.rate.isNotBlank())Text(v.rate+" "+if(v.wetUnit.isBlank())"m²/L" else v.wetUnit+"/m²")
                if(!v.readyForCalculation)Text(stringResource(R.string.catalog_incomplete),color=MaterialTheme.colorScheme.error)
                Text(v.sourceUrl,style=MaterialTheme.typography.bodySmall)
            }
        }
    },confirmButton={TextButton(enabled=product!=null&&!busy,onClick={product?.let(accept);close()}){Text(stringResource(R.string.catalog_use_data))}},
        dismissButton={TextButton(onClick=::close){Text(stringResource(R.string.cancel))}})
}
