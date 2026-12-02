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

@Composable internal fun EuropeanRetailSearch(query:String,enabled:Boolean,onError:()->Unit){
    val context=LocalContext.current
    val locale=LocalConfiguration.current.locales[0]
    val defaultCountry=LocalProjectMarket.current.country.ifBlank{Locale.getDefault().country.takeIf{it in EuropeanRetailers.countries}.orEmpty()}
    var country by rememberSaveable{mutableStateOf(defaultCountry)}
    var open by rememberSaveable{mutableStateOf(false)}
    fun countryName(code:String)=Locale("",code).getDisplayCountry(locale)
    OutlinedButton(enabled=enabled&&query.isNotBlank(),onClick={open=true},modifier=Modifier.fillMaxWidth()){
        Text(stringResource(R.string.catalog_store_search))
    }
    if(open)AlertDialog(onDismissRequest={open=false},title={Text(stringResource(R.string.catalog_store_search))},text={
        Column(Modifier.heightIn(max=if(compactWindow())220.dp else 460.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(4.dp)){
            Text(stringResource(R.string.catalog_search_country))
            if(country.isNotBlank()){
                TextButton(onClick={country=""}){Text(countryName(country)+" · "+stringResource(R.string.back))}
                for(shop in EuropeanRetailers.forCountry(country))OutlinedButton(enabled=query.isNotBlank(),onClick={
                    try{
                        val url=Uri.Builder().scheme("https").authority("www.google.com").path("search").appendQueryParameter("q","site:"+shop.domain+" "+query.trim()).build()
                        context.startActivity(Intent(Intent.ACTION_VIEW,url))
                    }catch(_:Exception){onError()}
                },modifier=Modifier.fillMaxWidth()){Text(shop.name+" · "+shop.domain)}
            }else for(code in EuropeanRetailers.countries)TextButton(onClick={country=code},modifier=Modifier.fillMaxWidth()){Text(countryName(code)+" ("+code+")")}
        }
    },confirmButton={TextButton(onClick={open=false}){Text(stringResource(R.string.cancel))}})
}
