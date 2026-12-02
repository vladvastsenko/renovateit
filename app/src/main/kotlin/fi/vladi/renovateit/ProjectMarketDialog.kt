package fi.vladi.renovateit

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
import fi.vladi.renovateit.math.EuropeanRetailers
import fi.vladi.renovateit.math.ProjectMarket
import java.util.Locale

internal val LocalProjectMarket=staticCompositionLocalOf{ProjectMarket()}
@Composable internal fun marketDisplay(market:ProjectMarket):String{
    val locale=LocalConfiguration.current.locales[0]
    return listOf(market.country.takeIf{it.isNotBlank()}?.let{Locale("",it).getDisplayCountry(locale)}.orEmpty(),market.currency).filter{it.isNotBlank()}.joinToString(" · ")
}
@Composable internal fun CurrencyChoice(value:String,enabled:Boolean,onChange:(String)->Unit){
    var open by rememberSaveable{mutableStateOf(false)}
    OutlinedButton(enabled=enabled,onClick={open=true},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.project_currency)+" · "+value)}
    if(open)AlertDialog(onDismissRequest={open=false},title={Text(stringResource(R.string.project_currency))},text={
        Column(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState())){
            for(code in ProjectMarket.currencies)TextButton(onClick={open=false;onChange(code)},modifier=Modifier.fillMaxWidth()){Text(code)}
        }
    },confirmButton={TextButton(onClick={open=false}){Text(stringResource(R.string.cancel))}})
}
@Composable internal fun ProjectMarketDialog(initial:ProjectMarket,close:()->Unit,save:(ProjectMarket)->Unit){
    var country by rememberSaveable{mutableStateOf(initial.country)}
    var currency by rememberSaveable{mutableStateOf(initial.currency)}
    var countriesOpen by rememberSaveable{mutableStateOf(false)}
    val locale=LocalConfiguration.current.locales[0]
    fun name(code:String)=if(code.isEmpty())"—" else Locale("",code).getDisplayCountry(locale)
    AlertDialog(onDismissRequest=close,title={Text(stringResource(R.string.project_market))},text={
        Column(Modifier.heightIn(max=440.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(stringResource(R.string.project_currency_locked),style=MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick={countriesOpen=!countriesOpen},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.catalog_search_country)+" · "+name(country))}
            if(countriesOpen)for(code in listOf("")+EuropeanRetailers.countries)TextButton(onClick={country=code;countriesOpen=false},modifier=Modifier.fillMaxWidth()){Text(name(code))}
            CurrencyChoice(currency,true){currency=it}
        }
    },confirmButton={TextButton(onClick={save(ProjectMarket(country,currency))}){Text(stringResource(R.string.save))}},dismissButton={TextButton(onClick=close){Text(stringResource(R.string.cancel))}})
}
