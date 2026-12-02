package fi.vladi.renovateit

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.math.*
import java.util.Locale

/** Search preference only: never changes the saved project market or currency. */
internal val LocalStoreCountry=staticCompositionLocalOf{""}

@Composable internal fun StoreCountryChoice(country:String,onChange:(String)->Unit){
    val locale=LocalConfiguration.current.locales[0]
    val all=stringResource(R.string.store_country_all)
    fun name(code:String)=if(code.isEmpty())all else Locale("",code).getDisplayCountry(locale)
    var open by rememberSaveable{mutableStateOf(false)}
    OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth()){Text(name(country)+" ▾")}
    if(open)AlertDialog(onDismissRequest={open=false},title={Text(stringResource(R.string.catalog_search_country))},text={
        Column(Modifier.heightIn(max=460.dp).verticalScroll(rememberScrollState())){
            for(code in listOf("")+EuropeanRetailers.countries.sortedBy{ name(it).lowercase(locale) }){
                TextButton(onClick={open=false;onChange(code)},modifier=Modifier.fillMaxWidth()){
                    Text(name(code)+(if(code==country)" ✓" else ""))
                }
            }
        }
    },confirmButton={TextButton(onClick={open=false}){Text(stringResource(R.string.cancel))}})
}

/** Store choice, browsing and import are one workflow. */
@Composable internal fun EuropeanRetailSearch(query:String,enabled:Boolean,kinds:Set<CatalogKind>,expectedBarcode:String="",autoOpen:Boolean=false,onProduct:(CatalogMaterial)->Unit,onError:()->Unit){
    val locale=LocalConfiguration.current.locales[0]
    val country=LocalStoreCountry.current
    val countryName=if(country.isEmpty())stringResource(R.string.store_country_all) else Locale("",country).getDisplayCountry(locale)
    val shops=remember(country){if(country.isEmpty())EuropeanRetailers.shops else EuropeanRetailers.forCountry(country)}
    var mode by rememberSaveable{mutableStateOf(if(autoOpen)"shops" else "")}
    var browserUrl by rememberSaveable{mutableStateOf("")}
    var selectedUrl by rememberSaveable{mutableStateOf("")}
    var selectedTitle by rememberSaveable{mutableStateOf("")}
    var selectedHtml by remember{mutableStateOf("")}
    var selectedPhoto by rememberSaveable{mutableStateOf("")}
    var selectedVisible by remember{mutableStateOf("")}
    var selectedQuantityOne by remember{mutableStateOf(false)}
    fun selectPage(v:SelectedStorePage){selectedUrl=v.url;selectedTitle=v.title;selectedHtml=v.html;selectedPhoto=v.photo;selectedVisible=v.visible;selectedQuantityOne=v.quantityOne}
    fun clearPage(){selectedUrl="";selectedTitle="";selectedHtml="";selectedPhoto="";selectedVisible="";selectedQuantityOne=false}
    var text by rememberSaveable{mutableStateOf(query.take(240))}
    LaunchedEffect(autoOpen,query){if(autoOpen&&mode.isEmpty()&&browserUrl.isBlank()&&selectedUrl.isBlank()){text=query.take(240);mode="shops"}}
    var other by rememberSaveable{mutableStateOf("")}
    val shareReceiver=LocalStoreShareReceiver.current
    DisposableEffect(browserUrl,shareReceiver){
        val handler:(String)->Unit={url->browserUrl="";mode="";selectPage(SelectedStorePage(url))}
        if(browserUrl.isNotBlank())shareReceiver?.receive=handler
        onDispose{shareReceiver?.let{if(it.receive===handler)it.receive=null}}
    }
    fun launchSearch(value:String){
        try{
            val url=Uri.Builder().scheme("https").authority("www.google.com").path("search").appendQueryParameter("q",value.trim()).build()
            mode="";browserUrl=url.toString()
        }catch(_:Exception){onError()}
    }
    fun open(value:String){text=query.take(240);other="";mode=value}
    OutlinedButton(enabled=enabled,onClick={open("shops")},modifier=Modifier.fillMaxWidth()){
        Text(stringResource(R.string.catalog_store_search)+" · "+countryName)
    }
    OutlinedButton(enabled=enabled,onClick={open("other")},modifier=Modifier.fillMaxWidth()){
        Text(stringResource(R.string.store_other))
    }
    if(browserUrl.isNotBlank())StoreBrowser(browserUrl,close={browserUrl="";clearPage()}){v->selectPage(v)}
    if(selectedUrl.isNotBlank())StorePageReview(SelectedStorePage(selectedUrl,selectedTitle,selectedHtml,selectedPhoto,selectedVisible,selectedQuantityOne),kinds,expectedBarcode.ifBlank{text.takeIf{MaterialLabelParser.gtin(it)!=null}.orEmpty()},close={val back=selectedUrl;clearPage();if(browserUrl.isBlank())browserUrl=back}){card->browserUrl="";clearPage();onProduct(card)}
    if(mode.isNotEmpty())AlertDialog(onDismissRequest={mode=""},title={Text(stringResource(if(mode=="other")R.string.store_other else R.string.catalog_store_search))},text={
        Column(Modifier.heightIn(max=if(compactWindow())220.dp else 460.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(4.dp)){
            OutlinedTextField(text,{text=it.take(240)},label={Text(stringResource(R.string.catalog_internet_query))},singleLine=true,modifier=Modifier.fillMaxWidth())
            if(mode=="other"){
                OutlinedTextField(other,{other=it.take(120)},label={Text(stringResource(R.string.store_name_or_site))},singleLine=true,modifier=Modifier.fillMaxWidth())
                Button(enabled=text.isNotBlank()||other.isNotBlank(),onClick={
                    val direct=runCatching{SharedProductLink.normalize(if(other.startsWith("https://"))other.trim() else "https://"+other.trim())}.getOrNull()
                    if(text.isBlank()&&direct!=null){mode="";browserUrl=direct}else launchSearch(listOf(text.trim(),other.trim()).filter{it.isNotBlank()}.joinToString(" "))},modifier=Modifier.fillMaxWidth()){
                    Text(stringResource(R.string.catalog_internet_search))
                }
            }else{
                Text(countryName,style=MaterialTheme.typography.bodySmall)
                for(shop in shops)OutlinedButton(onClick={if(text.isBlank()){mode="";browserUrl="https://"+shop.domain}else launchSearch("site:"+shop.domain+" "+text.trim())},modifier=Modifier.fillMaxWidth()){
                    Text(shop.name+" · "+shop.domain)
                }
                TextButton(onClick={mode="other"},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.store_other))}
            }
        }
    },confirmButton={TextButton(onClick={mode=""}){Text(stringResource(R.string.cancel))}})
}
