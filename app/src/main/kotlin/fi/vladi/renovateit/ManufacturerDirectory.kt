package fi.vladi.renovateit

import android.content.Intent
import android.net.Uri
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
import fi.vladi.renovateit.math.CatalogKind
import fi.vladi.renovateit.math.DecimalInput
import fi.vladi.renovateit.settings.UnitSystem

internal data class Manufacturer(val name:String,val url:String)
internal object ManufacturerDirectory {
    // Official catalogs only. Brand choice is not a product specification.
    private val wallpaper=listOf(
        Manufacturer("Pihlgren & Ritola","https://www.tapettitehdas.fi/"),
        Manufacturer("Boråstapeter","https://www.borastapeter.com/en/collections"),
        Manufacturer("Sandberg","https://sandbergwallpaper.com/fi"),
        Manufacturer("Rasch","https://rasch.de/eu/Collections/")
    )
    private val parquet=listOf(
        Manufacturer("Kährs","https://www.kahrs.com/fi/b2b"),
        Manufacturer("Karelia","https://www.kareliafloors.com/fi-fi/"),
        Manufacturer("Timberwise","https://timberwise.fi/"),
        Manufacturer("Tarkett","https://tarkett.fi/c/tuotteet/parketti-ja-parkettilattia"),
        Manufacturer("BOEN","https://boen.com/en")
    )
    fun forKinds(kinds:Set<CatalogKind>)=(if(CatalogKind.WALLPAPER in kinds)wallpaper else emptyList())+
        (if(CatalogKind.PARQUET in kinds)parquet else emptyList())
}
@Composable internal fun ManufacturerPicker(kinds:Set<CatalogKind>,enabled:Boolean=true,select:(String)->Unit){
    val brands=ManufacturerDirectory.forKinds(kinds)
    if(brands.isEmpty())return
    val context=LocalContext.current
    var open by rememberSaveable{mutableStateOf(false)}
    var error by remember{mutableStateOf(false)}
    OutlinedButton(enabled=enabled,onClick={open=true;error=false},modifier=Modifier.fillMaxWidth()){
        Text(stringResource(R.string.catalog_manufacturers))
    }
    if(open)AlertDialog(onDismissRequest={open=false},title={Text(stringResource(R.string.catalog_manufacturers))},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(stringResource(R.string.catalog_brand_note),style=MaterialTheme.typography.bodySmall)
            if(error)Text(stringResource(R.string.operation_failed),color=MaterialTheme.colorScheme.error)
            LazyColumn(Modifier.heightIn(max=300.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                items(brands,key={it.name}){brand->
                    OutlinedCard(Modifier.fillMaxWidth()){
                        Column(Modifier.padding(8.dp)){
                            Text(brand.name,style=MaterialTheme.typography.titleMedium)
                            TextButton(onClick={try{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(brand.url)))}catch(_:Exception){error=true}}){Text(stringResource(R.string.catalog_official))}
                            Button(onClick={open=false;select(brand.name)},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.catalog_brand_select))}
                        }
                    }
                }
            }
        }
    },confirmButton={TextButton(onClick={open=false}){Text(stringResource(R.string.cancel))}})
}

/** A temporary dimension override, not a catalog record. The original advanced
 * inputs remain available, including pack quantity, price and other settings. */
@Composable internal fun ManualMaterialSize(width:String,length:String,widthLabel:Int,lengthLabel:Int,units:UnitSystem,enabled:Boolean,apply:(String,String)->Unit){
    var open by rememberSaveable{mutableStateOf(false)}
    var a by rememberSaveable{mutableStateOf("")}
    var b by rememberSaveable{mutableStateOf("")}
    var invalid by remember{mutableStateOf(false)}
    val unit=if(units==UnitSystem.METRIC)"mm" else "in"
    OutlinedButton(enabled=enabled,onClick={a=width;b=length;invalid=false;open=true},modifier=Modifier.fillMaxWidth()){
        Text(stringResource(R.string.catalog_manual_size))
    }
    if(open)AlertDialog(onDismissRequest={open=false},title={Text(stringResource(R.string.catalog_manual_size))},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            OutlinedTextField(a,{a=it},label={Text(stringResource(widthLabel)+" ("+unit+")")},singleLine=true)
            OutlinedTextField(b,{b=it},label={Text(stringResource(lengthLabel)+" ("+unit+")")},singleLine=true)
            if(invalid)Text(stringResource(R.string.invalid_plan),color=MaterialTheme.colorScheme.error)
        }
    },confirmButton={TextButton(onClick={
        try{
            val x=DecimalInput.parse(a);val y=DecimalInput.parse(b)
            val factor=if(units==UnitSystem.METRIC)java.math.BigDecimal("1000")else java.math.BigDecimal("25400")
            val max=java.math.BigDecimal.valueOf(fi.vladi.renovateit.geometry.MAX_COORD)
            require(x.signum()>0&&y.signum()>0&&x*factor<=max&&y*factor<=max)
            require(x*factor>=java.math.BigDecimal.ONE&&y*factor>=java.math.BigDecimal.ONE)
            apply(x.stripTrailingZeros().toPlainString(),y.stripTrailingZeros().toPlainString());open=false
        }catch(_:Exception){invalid=true}
    }){Text(stringResource(R.string.save))}},dismissButton={TextButton(onClick={open=false}){Text(stringResource(R.string.cancel))}})
}
