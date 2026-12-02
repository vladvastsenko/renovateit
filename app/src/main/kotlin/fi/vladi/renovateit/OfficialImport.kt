package fi.vladi.renovateit

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.math.*
import kotlinx.coroutines.*
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import java.io.ByteArrayOutputStream

/** One user-initiated read of an official page. No bulk crawl, cookies,
 * authentication, JavaScript execution, automatic retries or off-site redirects. */
internal fun fetchHtml(start:String,redirect:(String)->String):Pair<String,String> {
    var current=start
    repeat(3){
        if(Thread.currentThread().isInterrupted)throw InterruptedException()
        val conn=URL(current).openConnection() as HttpsURLConnection
        conn.instanceFollowRedirects=false
        conn.connectTimeout=10000;conn.readTimeout=10000
        conn.setRequestProperty("User-Agent","RenovateIt/1.0 (user-requested product import)")
        conn.setRequestProperty("Accept","text/html")
        conn.setRequestProperty("Accept-Language","en-GB,en;q=0.9")
        try{
            val code=conn.responseCode
            if(code in listOf(301,302,303,307,308)){
                val next=java.net.URI(current).resolve(requireNotNull(conn.getHeaderField("Location"))).toString()
                current=redirect(next)
            }else{
                require(code==200&&conn.contentType.orEmpty().startsWith("text/html",true))
                require(conn.contentLengthLong<=4_000_000L)
                val out=ByteArrayOutputStream()
                conn.inputStream.use{input->
                    val buf=ByteArray(8192)
                    while(true){
                        if(Thread.currentThread().isInterrupted)throw InterruptedException()
                        val n=input.read(buf);if(n<0)break
                        require(n<=4_000_000-out.size());out.write(buf,0,n)
                    }
                }
                return current to out.toString("UTF-8")
            }
        }finally{conn.disconnect()}
    }
    error("Too many redirects")
}
private fun fetchProduct(page:OfficialPage):ImportedProduct{
    val (url,html)=fetchHtml(page.url){next->OfficialProductSource.normalize(next,page.brand.kind).also{require(it.brand==page.brand)}.url}
    return OfficialProductSource.parse(OfficialProductSource.normalize(url,page.brand.kind),html)
}
private fun fetchListing(brand:OfficialBrand,page:Int):List<OnlineProductLink>{
    val url=requireNotNull(OfficialProductSource.listing(brand,page))
    val (_,html)=fetchHtml(url){next->OfficialProductSource.listingRedirect(brand,url,next)}
    return OfficialProductSource.links(brand,url,html)
}
@Composable internal fun OfficialImportButton(kind:CatalogKind,enabled:Boolean,onImport:(ImportedProduct)->Unit){
    if(OfficialBrand.entries.none{it.kind==kind})return
    val context=LocalContext.current
    var open by rememberSaveable{mutableStateOf(false)}
    var link by rememberSaveable{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var failed by remember{mutableStateOf(false)}
    var product by remember{mutableStateOf<ImportedProduct?>(null)}
    var brand by rememberSaveable{mutableStateOf<String?>(null)}
    var pageNo by rememberSaveable{mutableIntStateOf(1)}
    var links by remember{mutableStateOf<List<OnlineProductLink>>(emptyList())}
    var query by rememberSaveable{mutableStateOf("")}
    var manualTitle by rememberSaveable{mutableStateOf("")}
    val scope=rememberCoroutineScope()
    var job by remember{mutableStateOf<Job?>(null)}
    fun close(){job?.cancel();busy=false;open=false}
    fun loadProduct(url:String,title:String=""){
        link=url;manualTitle=title;busy=true;failed=false;product=null
        job=scope.launch{try{
            val p=OfficialProductSource.normalize(url,kind)
            product=runInterruptible(Dispatchers.IO){fetchProduct(p)}
        }catch(e:CancellationException){throw e}catch(_:Exception){
            failed=true
            val p=runCatching{OfficialProductSource.normalize(url,kind)}.getOrNull()
            if(p!=null){
                // A failed live import must not prevent adding the chosen product to a local list.
                val v=ManufacturerDirectory.products.firstOrNull{it.kind==kind&&runCatching{OfficialProductSource.normalize(it.url,kind).url==p.url}.getOrDefault(false)}
                product=if(v!=null)ImportedProduct(p,v.name,v.width,v.length,v.repeat,v.offset,v.pack,v.packageArea,barcode=v.barcode)
                else ImportedProduct(p,manualTitle.ifBlank{java.net.URI(p.url).path.trimEnd('/').substringAfterLast('/')}.take(120),"","")
            }
        }finally{busy=false}}
    }
    fun loadList(b:OfficialBrand,n:Int){
        brand=b.name;pageNo=n;busy=true;failed=false;product=null;links=emptyList();query=""
        job=scope.launch{try{
            links=runInterruptible(Dispatchers.IO){fetchListing(b,n)}
            if(links.isEmpty())failed=true
        }catch(e:CancellationException){throw e}catch(_:Exception){failed=true}finally{busy=false}}
    }
    OutlinedButton(enabled=enabled,onClick={open=true;product=null;failed=false},modifier=Modifier.fillMaxWidth()){
        Text(stringResource(R.string.catalog_online_import))
    }
    if(open)AlertDialog(onDismissRequest=::close,title={Text(stringResource(R.string.catalog_online_import))},text={
        Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(stringResource(R.string.catalog_online_note),style=MaterialTheme.typography.bodySmall)
            for(b in OfficialBrand.entries.filter{it.kind==kind&&OfficialProductSource.listing(it)!=null}){
                OutlinedButton(enabled=!busy,onClick={loadList(b,1)},modifier=Modifier.fillMaxWidth()){Text(b.display+" · "+stringResource(R.string.catalog_products))}
            }
            if(brand!=null){
                Text(OfficialBrand.valueOf(requireNotNull(brand)).display+" · "+pageNo,style=MaterialTheme.typography.titleMedium)
                OutlinedTextField(query,{query=it},label={Text(stringResource(R.string.catalog_search))},singleLine=true)
                // Bounded list inside the dialog's scrollable column.
                Column(Modifier.heightIn(max=240.dp).verticalScroll(rememberScrollState())){
                    for(v in links.filter{it.title.contains(query,true)||it.page.url.contains(query,true)}){
                        TextButton(enabled=!busy,onClick={loadProduct(v.page.url,v.title)},modifier=Modifier.fillMaxWidth()){Text(v.title)}
                    }
                }
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    val b=OfficialBrand.valueOf(requireNotNull(brand))
                    TextButton(enabled=!busy&&pageNo>1,onClick={loadList(b,pageNo-1)}){Text("‹ "+stringResource(R.string.back))}
                    TextButton(enabled=!busy&&pageNo<100&&OfficialProductSource.listing(b,pageNo+1)!=null,onClick={loadList(b,pageNo+1)}){Text(stringResource(R.string.catalog_next_page)+" ›")}
                }
            }
            for(b in ManufacturerDirectory.forKinds(setOf(kind)).filter{m->OfficialBrand.entries.any{it.display==m.name&&it.kind==kind}}){
                TextButton(enabled=!busy,onClick={
                    try{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(b.url)))}catch(_:Exception){failed=true}
                }){Text(b.name+" · "+stringResource(R.string.catalog_official))}
            }
            OutlinedTextField(link,{link=it;product=null;failed=false},enabled=!busy,singleLine=true,label={Text(stringResource(R.string.catalog_product_link))})
            Button(enabled=!busy&&link.isNotBlank(),onClick={loadProduct(link)},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.catalog_load_product))}
            if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(failed){
                Text(stringResource(R.string.catalog_import_failed),color=MaterialTheme.colorScheme.error)
                ManufacturerProductPicker(kind,"",!busy){v->
                    runCatching{OfficialProductSource.normalize(v.url,kind)}.onSuccess{p->
                        product=ImportedProduct(p,v.name,v.width,v.length,v.repeat,v.offset,v.pack,v.packageArea,barcode=v.barcode)
                    }
                }
            }
            product?.let{v->
                Text(v.page.brand.display+" · "+v.name,style=MaterialTheme.typography.titleMedium)
                if(v.article.isNotBlank())Text(v.article)
                if(v.width.isNotBlank()&&v.length.isNotBlank())Text(v.width+" × "+v.length+" mm")
                else Text(stringResource(R.string.catalog_incomplete),color=MaterialTheme.colorScheme.error)
                if(v.page.brand==OfficialBrand.ATLAS_CONCORDE)Text(stringResource(R.string.catalog_nominal_size),style=MaterialTheme.typography.bodySmall)
                if(kind==CatalogKind.WALLPAPER){
                    Text(stringResource(R.string.paper_repeat)+": "+v.repeat.ifBlank{"—"}+" mm")
                    Text(stringResource(R.string.paper_drop)+": "+v.offset.ifBlank{"—"}+" mm")
                }else{
                    Text(stringResource(R.string.tile_per_pack)+": "+v.pack.ifBlank{"—"})
                    if(v.packageArea.isNotBlank())Text(v.packageArea+" m²")
                }
                Text(v.page.url,style=MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.catalog_confirm_import),style=MaterialTheme.typography.bodySmall)
            }
        }
    },confirmButton={TextButton(enabled=product!=null&&!busy,onClick={product?.let(onImport);close()}){Text(stringResource(R.string.catalog_use_data))}},
        dismissButton={TextButton(onClick=::close){Text(stringResource(R.string.cancel))}})
}

/** Browser search is explicit and works for any material. Import is a separate
 * user-confirmed action limited to the already supported official product pages.
 * Neither search snippets nor an unknown barcode are treated as specifications. */
@Composable internal fun InternetMaterialSearchButton(kind:CatalogKind,enabled:Boolean,initialQuery:String="",autoOpen:Boolean=false,expectedBarcode:String="",onImport:(ImportedProduct)->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var open by rememberSaveable{mutableStateOf(autoOpen)}
    var query by rememberSaveable{mutableStateOf(initialQuery.take(240))}
    var link by rememberSaveable{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var failed by remember{mutableStateOf(false)}
    var mismatch by remember{mutableStateOf(false)}
    var product by remember{mutableStateOf<ImportedProduct?>(null)}
    var job by remember{mutableStateOf<Job?>(null)}
    val canImport=OfficialBrand.entries.any{it.kind==kind}
    val prompt=stringResource(R.string.catalog_scan)
    val scanner=rememberLauncherForActivityResult(ScanContract()){result->
        result.contents?.let{query=it.take(240);failed=false;mismatch=false;product=null}
    }
    fun close(){job?.cancel();busy=false;open=false}
    OutlinedButton(enabled=enabled,onClick={
        query=initialQuery.take(240);link="";product=null;failed=false;mismatch=false;open=true
    },modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.catalog_internet_search))}
    if(open)AlertDialog(onDismissRequest=::close,title={Text(stringResource(R.string.catalog_internet_search))},text={
        Column(Modifier.heightIn(max=if(compactWindow())220.dp else 440.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            OutlinedTextField(query,{query=it.take(240);product=null;failed=false;mismatch=false},label={Text(stringResource(R.string.catalog_internet_query))},singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
            OutlinedButton(enabled=!busy,onClick={
                try{scanner.launch(ScanOptions().apply{setDesiredBarcodeFormats(ScanOptions.ONE_D_CODE_TYPES);setPrompt(prompt);setBeepEnabled(false);setOrientationLocked(false)})}
                catch(_:Exception){failed=true}
            },modifier=Modifier.fillMaxWidth()){Text(prompt)}
            Button(enabled=!busy&&query.isNotBlank(),onClick={
                try{
                    val url=Uri.Builder().scheme("https").authority("www.google.com").path("search").appendQueryParameter("q",query.trim()).build()
                    context.startActivity(Intent(Intent.ACTION_VIEW,url));failed=false;mismatch=false
                }catch(_:Exception){failed=true}
            },modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.catalog_internet_search))}
            EuropeanRetailSearch(query,!busy){failed=true}
            Text(stringResource(if(canImport)R.string.catalog_internet_note else R.string.catalog_internet_manual),style=MaterialTheme.typography.bodySmall)
            if(canImport){
                OutlinedTextField(link,{link=it.take(2048);product=null;failed=false;mismatch=false},label={Text(stringResource(R.string.catalog_product_link))},singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
                OutlinedButton(enabled=!busy&&link.isNotBlank(),onClick={
                    busy=true;failed=false;mismatch=false;product=null
                    job=scope.launch{try{
                        val page=OfficialProductSource.normalize(link,kind)
                        val v=runInterruptible(Dispatchers.IO){fetchProduct(page)}
                        val expected=expectedBarcode.takeIf{MaterialLabelParser.gtin(it)!=null}?:query.takeIf{MaterialLabelParser.gtin(it)!=null}.orEmpty()
                        ProductBarcode.verify(expected,v.barcode)
                        product=v
                    }catch(e:CancellationException){throw e}catch(_:ProductBarcodeMismatch){mismatch=true}catch(_:Exception){failed=true}finally{busy=false}}
                },modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.catalog_load_product))}
            }
            if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(mismatch)Text(stringResource(R.string.catalog_gtin_unconfirmed),color=MaterialTheme.colorScheme.error)
            if(failed)Text(stringResource(R.string.catalog_import_failed),color=MaterialTheme.colorScheme.error)
            product?.let{v->
                Text(v.page.brand.display+" · "+v.name,style=MaterialTheme.typography.titleMedium)
                if(v.article.isNotBlank())Text(v.article)
                if(v.barcode.isNotBlank())Text(v.barcode)
                Text(v.width.ifBlank{"—"}+" × "+v.length.ifBlank{"—"}+" mm")
                if(kind==CatalogKind.WALLPAPER){
                    Text(stringResource(R.string.paper_repeat)+": "+v.repeat.ifBlank{"—"}+" mm")
                    Text(stringResource(R.string.paper_drop)+": "+v.offset.ifBlank{"—"}+" mm")
                }else Text(stringResource(R.string.tile_per_pack)+": "+v.pack.ifBlank{"—"})
                Text(v.page.url,style=MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.catalog_confirm_import),style=MaterialTheme.typography.bodySmall)
            }
        }
    },confirmButton={TextButton(enabled=product!=null&&!busy,onClick={product?.let(onImport);close()}){Text(stringResource(R.string.catalog_use_data))}},dismissButton={TextButton(onClick=::close){Text(stringResource(R.string.cancel))}})
}
