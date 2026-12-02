package fi.vladi.renovateit

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.math.EuropeanRetailers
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

/** Other shops are searched through the browser only; arbitrary hosts are
 * never downloaded by the app. Existing allowlisted product import is unchanged. */
@Composable internal fun EuropeanRetailSearch(query:String,enabled:Boolean,onError:()->Unit){
    val context=LocalContext.current
    val locale=LocalConfiguration.current.locales[0]
    val country=LocalStoreCountry.current
    val countryName=if(country.isEmpty())stringResource(R.string.store_country_all) else Locale("",country).getDisplayCountry(locale)
    val shops=remember(country){if(country.isEmpty())EuropeanRetailers.shops else EuropeanRetailers.forCountry(country)}
    var mode by rememberSaveable{mutableStateOf("")}
    var text by rememberSaveable{mutableStateOf("")}
    var other by rememberSaveable{mutableStateOf("")}
    fun launchSearch(value:String){
        try{
            val url=Uri.Builder().scheme("https").authority("www.google.com").path("search").appendQueryParameter("q",value.trim()).build()
            context.startActivity(Intent(Intent.ACTION_VIEW,url))
        }catch(_:Exception){onError()}
    }
    fun open(value:String){text=query.take(240);other="";mode=value}
    OutlinedButton(enabled=enabled,onClick={open("shops")},modifier=Modifier.fillMaxWidth()){
        Text(stringResource(R.string.catalog_store_search)+" · "+countryName)
    }
    OutlinedButton(enabled=enabled,onClick={open("other")},modifier=Modifier.fillMaxWidth()){
        Text(stringResource(R.string.store_other))
    }
    if(mode.isNotEmpty())AlertDialog(onDismissRequest={mode=""},title={Text(stringResource(if(mode=="other")R.string.store_other else R.string.catalog_store_search))},text={
        Column(Modifier.heightIn(max=if(compactWindow())220.dp else 460.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(4.dp)){
            OutlinedTextField(text,{text=it.take(240)},label={Text(stringResource(R.string.catalog_internet_query))},singleLine=true,modifier=Modifier.fillMaxWidth())
            if(mode=="other"){
                OutlinedTextField(other,{other=it.take(120)},label={Text(stringResource(R.string.store_name_or_site))},singleLine=true,modifier=Modifier.fillMaxWidth())
                Button(enabled=text.isNotBlank(),onClick={launchSearch(listOf(text.trim(),other.trim()).filter{it.isNotBlank()}.joinToString(" "))},modifier=Modifier.fillMaxWidth()){
                    Text(stringResource(R.string.catalog_internet_search))
                }
            }else{
                Text(countryName,style=MaterialTheme.typography.bodySmall)
                for(shop in shops)OutlinedButton(enabled=text.isNotBlank(),onClick={launchSearch("site:"+shop.domain+" "+text.trim())},modifier=Modifier.fillMaxWidth()){
                    Text(shop.name+" · "+shop.domain)
                }
                TextButton(onClick={mode="other"},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.store_other))}
            }
        }
    },confirmButton={TextButton(onClick={mode=""}){Text(stringResource(R.string.cancel))}})
}
