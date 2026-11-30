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
internal data class ProductTemplate(val brand:String,val name:String,val kind:CatalogKind,val url:String,val width:String,val length:String,
    val pack:String="",val repeat:String="0",val offset:String="0",val barcode:String="",val packageArea:String="")
internal object ManufacturerDirectory {
    // Official catalogs only. Brand choice is not a product specification.
    private val wallpaper=listOf(
        Manufacturer("Pihlgren & Ritola","https://www.tapettitehdas.fi/"),
        Manufacturer("Boråstapeter","https://www.borastapeter.com/en/collections"),
        Manufacturer("Sandberg","https://sandbergwallpaper.com/wallpaper-for-walls"),
        Manufacturer("Rasch","https://rasch.de/eu/Collections/"),
        Manufacturer("Cole & Son","https://cole-and-son.com/en-eu/collections"),
        Manufacturer("A.S. Création","https://www.as-creation.com/en/wallpaper-highlights"),
        Manufacturer("Erismann","https://www.erismann.de/en"),
        Manufacturer("Arte","https://www.arte-international.com/en/products")
    )
    private val parquet=listOf(
        Manufacturer("Kährs","https://www.kahrs.com/global/b2b/floors/wood-flooring"),
        Manufacturer("Karelia","https://www.kareliafloors.com/fi-fi/"),
        Manufacturer("Timberwise","https://timberwise.fi/"),
        Manufacturer("Tarkett","https://tarkett.fi/c/tuotteet/parketti-ja-parkettilattia"),
        Manufacturer("BOEN","https://boen.com/en/parquet"),
        Manufacturer("Pergo","https://int.pergo.com/en/wood"),
        Manufacturer("Quick-Step","https://int.quick-step.com/en/find-your-floor"),
        Manufacturer("HARO","https://www.haro.com/en/products/parquet/assortment/")
    )
    private val tiles=listOf(
        Manufacturer("Atlas Concorde","https://www.atlasconcorde.com/en/floors-walls/floor-tiles"),
        Manufacturer("Marazzi","https://www.marazzigroup.com/collections/"),
        Manufacturer("Ceramika Paradyż","https://www.paradyz.com/en/products"),
        Manufacturer("RAKO","https://www.rako.cz/en/products"),
        Manufacturer("Porcelanosa","https://store.porcelanosa.com/uk/catalogues"),
        Manufacturer("Flaviker","https://www.flavikerpisa.it/en/collection/midi")
    )
    private val resilient=listOf(Manufacturer("Quick-Step","https://int.quick-step.com/en/find-your-floor"),Manufacturer("Pergo","https://int.pergo.com/en"))
    private val vinyl=listOf(Manufacturer("Forbo","https://www.forbo.com/flooring/en-gl/products/pfrv6u"))
    private val laminate=listOf(Manufacturer("HARO","https://www.haro.com/en/products/laminate/assortment/"),Manufacturer("EGGER","https://www.egger.com/en/flooring/flooring-collection-25"))
    // Technical data from the linked product pages, checked 2026-11-30.
    // The two original Kährs/Karelia floor pack counts are inferred from the stated rounded pack area
    // and board dimensions (3.4 / .4846 = 7; 3.41 / .426008 = 8).
    val products=listOf(
        ProductTemplate("Ceramika Paradyż","Invisible White P108162",CatalogKind.TILE,"https://www.paradyz.com/en/products/p108162-invisible-white-gres-szkl-rekt-mat-598x1198-g1","1198","598",pack="2",packageArea="1.43"),
        ProductTemplate("Ceramika Paradyż","Pure Art Sand P38876",CatalogKind.TILE,"https://www.paradyz.com/en/products/p38876-pure-art-sand-gres-szkl-mat-30x60-g1","600","300",pack="8",packageArea="1.44"),
        ProductTemplate("Ceramika Paradyż","Scratch Grys P39064",CatalogKind.TILE,"https://www.paradyz.com/en/products/p39064-scratch-grys-gres-szkl-rekt-mat-598x598-g1","598","598",pack="4",packageArea="1.43"),
        ProductTemplate("RAKO","System WAAMB000",CatalogKind.TILE,"https://www.rako.cz/en/waamb000","398","198",pack="20"),
        ProductTemplate("Pergo","Lofoten Natural Oak W1216-04003-3",CatalogKind.PARQUET,"https://int.pergo.com/en/wood/lofoten/w1216-04003-3_natural-oak","190","1820",pack="6",packageArea="2.075"),
        ProductTemplate("Pergo","Odense Clear Oak L0363-06795",CatalogKind.LAMINATE,"https://int.pergo.com/en/laminate/odense/l0363-06795_clear-oak","240","2050",pack="6"),
        ProductTemplate("Quick-Step","Oro Black Slate AVSTU40035",CatalogKind.VINYL,"https://int.quick-step.com/en/vinyl/oro/avstu40035_black-slate","303","610",pack="10",packageArea="1.848"),
        ProductTemplate("Cole & Son","Clandon",CatalogKind.WALLPAPER,"https://cole-and-son.com/en-eu/collections/traditional-wallpaper-patterns/products/clandon-roll","530","10050",repeat="140"),
        ProductTemplate("Cole & Son","Moire",CatalogKind.WALLPAPER,"https://cole-and-son.com/en-eu/collections/plain-and-textured-wallpaper/products/moire-roll","530","10050",repeat="530",offset="132.5"),
        ProductTemplate("Cole & Son","Croquet Stripe",CatalogKind.WALLPAPER,"https://cole-and-son.com/en-eu/collections/striped-wallpaper/products/croquet-stripe-roll","520","10050"),
        ProductTemplate("RAKO","System WAKVK000",CatalogKind.TILE,"https://www.rako.cz/en/wakvk000","598","298",pack="8"),
        ProductTemplate("RAKO","System WAKVN000",CatalogKind.TILE,"https://www.rako.cz/en/wakvn000","898","298",pack="5"),
        ProductTemplate("RAKO","Block DAP62780",CatalogKind.TILE,"https://www.rako.cz/en/dap62780","598","598",pack="4"),
        ProductTemplate("Rasch","Ornamente Blau-Weiß 10-570533",CatalogKind.WALLPAPER,"https://rasch.de/Vliestapete-Ornamente-Blau-Weiss-570533/10-570533/","530","10050",repeat="150",offset="75"),
        ProductTemplate("BOEN","Plank 181 Oak Transparent 10156640",CatalogKind.PARQUET,"https://boen.com/en/parquet/10156640","181","2200"),
        ProductTemplate("BOEN","Chaletino Oak White 10126733",CatalogKind.PARQUET,"https://boen.com/en/parquet/10126733","300","2750"),
        ProductTemplate("Pergo","Sand Drift Oak L0371-08301",CatalogKind.LAMINATE,"https://int.pergo.com/en/laminate/visby-uc/l0371-08301_sand-drift-oak","190","1380",pack="7",packageArea="1.835"),
        ProductTemplate("Pergo","Beige Norwegian Oak V4307-40215",CatalogKind.VINYL,"https://int.pergo.com/en/vinyl/namsen-pad-pro/v4307-40215_beige-norwegian-oak","189","1251",pack="9",packageArea="2.128"),
        ProductTemplate("RAKO","Rave DAK92900",CatalogKind.TILE,"https://www.rako.cz/en/dak92900","1198","1198",pack="2",packageArea="2.88"),
        ProductTemplate("Cole & Son","Pavo Parade",CatalogKind.WALLPAPER,"https://cole-and-son.com/en-eu/products/pavo-parade-roll","520","10000",repeat="762"),
        ProductTemplate("Atlas Concorde","Boost Stone Clay A6Q5",CatalogKind.TILE,"https://www.atlasconcorde.com/en/ac-collection/boost-stone/clay/matte-sensitech-60x120-9-a6q5","600","1200"),
        ProductTemplate("Quick-Step","Luma QSPA925",CatalogKind.LAMINATE,"https://int.quick-step.com/en/laminate/paluma/qspa925_luma","215","1200",pack="9",packageArea="2.322"),
        ProductTemplate("Quick-Step","Pure valley oak AVMPBU41263",CatalogKind.VINYL,"https://int.quick-step.com/en/vinyl/alira/avmpbu41263_pure-valley-oak","228.5","1500",pack="5",packageArea="1.714"),
        ProductTemplate("Boråstapeter","Porcelain 7563",CatalogKind.WALLPAPER,"https://www.borastapeter.com/en/products/porcelain-7563","530","10050"),
        ProductTemplate("Boråstapeter","Herman 8730",CatalogKind.WALLPAPER,"https://www.borastapeter.com/en/products/herman-8730","530","10050",repeat="48.2"),
        ProductTemplate("Boråstapeter","Haga 4168",CatalogKind.WALLPAPER,"https://www.borastapeter.com/en/products/haga-4168","530","10050",repeat="380",offset="190"),
        ProductTemplate("Boråstapeter","Borosan 8633",CatalogKind.WALLPAPER,"https://www.borastapeter.com/en/products/borosan-8633-paper-wallpaper","530","11200"),
        ProductTemplate("Sandberg","Huset i Solen S10159",CatalogKind.WALLPAPER,"https://sandbergwallpaper.com/uk/huset-i-solen-folklore-blue","530","10050",repeat="530",offset="265"),
        ProductTemplate("Kährs","Tammi Clay 133N14EKHGKW240",CatalogKind.PARQUET,"https://www.kahrs.com/fi/b2b/tuote/tammi-clay","200","2423",pack="7",packageArea="3.4"),
        ProductTemplate("Karelia","Tammi Helsinki Matt 3S 5G",CatalogKind.PARQUET,"https://www.kareliafloors.com/fi-FI/puulattiat/tammi-helsinki-vanilla-matt-3s","188","2266",pack="8",barcode="7393969304771",packageArea="3.41")
    )
    fun forKinds(kinds:Set<CatalogKind>)=((if(CatalogKind.WALLPAPER in kinds)wallpaper else emptyList())+
        (if(CatalogKind.PARQUET in kinds)parquet else emptyList())+
        (if(CatalogKind.TILE in kinds)tiles else emptyList())+
        (if(CatalogKind.LAMINATE in kinds||CatalogKind.VINYL in kinds)resilient else emptyList())+
        (if(CatalogKind.LAMINATE in kinds)laminate else emptyList())+
        (if(CatalogKind.VINYL in kinds)vinyl else emptyList())).distinctBy{it.name}.sortedBy{it.name.lowercase(java.util.Locale.ROOT)}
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

@Composable internal fun ManufacturerProductPicker(kind:CatalogKind,brand:String,enabled:Boolean,select:(ProductTemplate)->Unit){
    val products=ManufacturerDirectory.products.filter{it.kind==kind&&(brand.isBlank()||it.brand.equals(brand,true))}
    if(products.isEmpty())return
    val context=LocalContext.current
    var open by rememberSaveable{mutableStateOf(false)}
    var error by remember{mutableStateOf(false)}
    OutlinedButton(enabled=enabled,onClick={open=true;error=false},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.catalog_products))}
    if(open)AlertDialog(onDismissRequest={open=false},title={Text(stringResource(R.string.catalog_products))},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(stringResource(R.string.catalog_product_note),style=MaterialTheme.typography.bodySmall)
            if(error)Text(stringResource(R.string.operation_failed),color=MaterialTheme.colorScheme.error)
            LazyColumn(Modifier.heightIn(max=300.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                items(products,key={it.url}){v->OutlinedCard(Modifier.fillMaxWidth()){
                    Column(Modifier.padding(8.dp)){
                        Text(v.brand+" · "+v.name,style=MaterialTheme.typography.titleMedium)
                        Text(v.width+" × "+v.length+" mm")
                        if(v.kind==CatalogKind.WALLPAPER)Text(stringResource(R.string.paper_repeat)+": "+v.repeat+" mm · "+stringResource(R.string.paper_drop)+": "+v.offset+" mm")
                        if(v.packageArea.isNotBlank())Text(v.packageArea+" m² · "+v.pack+" ("+stringResource(R.string.tile_per_pack)+")")
                        TextButton(onClick={try{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(v.url)))}catch(_:Exception){error=true}}){Text(stringResource(R.string.catalog_official))}
                        Button(onClick={open=false;select(v)},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.catalog_brand_select))}
                    }
                }}
            }
        }
    },confirmButton={TextButton(onClick={open=false}){Text(stringResource(R.string.cancel))}})
}
