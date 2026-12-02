package fi.vladi.renovateit

import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import fi.vladi.renovateit.settings.UnitSystem
import fi.vladi.renovateit.math.*
import fi.vladi.renovateit.settings.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID
import java.util.Base64
import java.io.ByteArrayOutputStream

internal fun kindLabel(k:CatalogKind)=when(k){
    CatalogKind.TILE->R.string.tiles
    CatalogKind.PARQUET->R.string.floor_parquet
    CatalogKind.LAMINATE->R.string.floor_laminate
    CatalogKind.VINYL->R.string.floor_vinyl
    CatalogKind.WALLPAPER->R.string.wallpaper
    CatalogKind.PAINT->R.string.paint
    CatalogKind.PRIMER->R.string.paint_primer
    CatalogKind.WATERPROOFING->R.string.catalog_waterproofing
}
internal fun tileUseLabel(use:TileUse)=when(use){TileUse.FLOOR->R.string.tile_floor;TileUse.WALL->R.string.catalog_tile_walls;TileUse.BOTH->R.string.catalog_tile_both}
internal fun catalogDimension(value:String,units:UnitSystem)=BigDecimal(value).divide(
    if(units==UnitSystem.METRIC)BigDecimal.ONE else BigDecimal("25.4"),7,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

private fun ProductTemplate.card()=CatalogMaterial(
    UUID.randomUUID().toString(),kind,name,brand,barcode,width=width,length=length,pack=pack,
    repeat=repeat,offset=offset,sourceUrl=url)
internal fun ImportedProduct.card()=CatalogMaterial(
    UUID.randomUUID().toString(),page.brand.kind,(name+if(article.isBlank())""else " · "+article).take(120),page.brand.display,barcode,
    width=width,length=length,pack=pack,repeat=repeat,offset=offset,sourceUrl=page.url)
/** Exact, validated catalog barcode only. Never infer a product from a prefix. */
private fun builtinBarcodeCard(code:String,kind:CatalogKind):CatalogMaterial?{
    if(MaterialLabelParser.gtin(code)==null)return null
    return ManufacturerDirectory.products.filter{it.kind==kind&&MaterialLabelParser.sameCode(it.barcode,code)}
        .singleOrNull()?.let{it.card()}
}
private fun scanOptions(prompt:String)=ScanOptions().apply{
    setDesiredBarcodeFormats(ScanOptions.ONE_D_CODE_TYPES)
    setPrompt(prompt);setBeepEnabled(false);setOrientationLocked(false)
}
internal fun thumbnail(bitmap:Bitmap):String{
    val scale=minOf(1f,360f/maxOf(bitmap.width,bitmap.height))
    val small=Bitmap.createScaledBitmap(bitmap,(bitmap.width*scale).toInt().coerceAtLeast(1),(bitmap.height*scale).toInt().coerceAtLeast(1),true)
    return try{
        for(quality in listOf(70,50,30,15)){
            val out=ByteArrayOutputStream()
            check(small.compress(Bitmap.CompressFormat.JPEG,quality,out))
            if(out.size()<=36000)return Base64.getEncoder().encodeToString(out.toByteArray())
        }
        error("Thumbnail too large")
    }finally{if(small!==bitmap)small.recycle()}
}
@Composable internal fun CatalogPhoto(raw:String){
    if(raw.isBlank())return
    val bmp=remember(raw){runCatching{
        val bytes=Base64.getDecoder().decode(raw)
        val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
        require(opts.outWidth in 1..360&&opts.outHeight in 1..360)
        BitmapFactory.decodeByteArray(bytes,0,bytes.size)
    }.getOrNull()}
    bmp?.let{Image(it.asImageBitmap(),contentDescription=stringResource(R.string.catalog_photo),modifier=Modifier.size(64.dp))}
}
@Composable private fun CatalogRow(v:CatalogMaterial,onDelete:(()->Unit)?=null,deleteEnabled:Boolean=true,onClick:()->Unit){
    OutlinedCard(onClick=onClick,modifier=Modifier.fillMaxWidth()){
        Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
            CatalogPhoto(v.photo)
            Column(Modifier.weight(1f)){
                Text(v.displayName,style=MaterialTheme.typography.titleMedium)
                if(!v.readyForCalculation)Text(stringResource(R.string.catalog_incomplete),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                Text(stringResource(kindLabel(v.kind))+(if(v.kind==CatalogKind.TILE)" · "+stringResource(tileUseLabel(v.tileUse))else ""),style=MaterialTheme.typography.bodySmall)
                if(v.barcode.isNotBlank())Text(v.barcode,style=MaterialTheme.typography.bodySmall)
                Text(when(v.kind){
                    CatalogKind.PAINT,CatalogKind.PRIMER->v.volume+" L · "+v.rate+" m²/L"
                    CatalogKind.WALLPAPER->v.width+" × "+v.length+" mm"
                    CatalogKind.WATERPROOFING->v.pack+" "+catalogWetUnit(v.wetUnit)+(if(v.rate.isNotBlank())" · "+v.rate+" "+catalogWetUnit(v.wetUnit)+"/m²" else "")+(if(v.color.isNotBlank())" · "+v.color else "")
                    else->v.width+" × "+v.length+" mm · "+v.pack
                }+" · "+v.price+" "+v.currency,style=MaterialTheme.typography.bodySmall)
            }
            if(onDelete!=null)IconButton(enabled=deleteEnabled,onClick=onDelete){
                Icon(painterResource(R.drawable.ic_catalog_delete),contentDescription=stringResource(R.string.delete)+" · "+v.displayName,tint=MaterialTheme.colorScheme.error)
            }
        }
    }
}
@Composable internal fun MaterialCatalogScreen(repo:SettingsRepository,onBackHandler:((()->Boolean)?)->Unit){
    val values by repo.materials.collectAsState(initial=emptyList())
    val scope=rememberCoroutineScope()
    var category by rememberSaveable{mutableStateOf<String?>(null)}
    var storeMode by rememberSaveable{mutableStateOf(false)}
    var tileFilter by rememberSaveable{mutableStateOf("ALL")}
    var query by rememberSaveable{mutableStateOf("")}
    var editId by rememberSaveable{mutableStateOf<String?>(null)}
    // Encode the small import draft so rotation preserves the selected product and intended surface.
    var importedDraft by rememberSaveable{mutableStateOf("")}
    var newCode by rememberSaveable{mutableStateOf("")}
    var photoFirst by rememberSaveable{mutableStateOf(false)}
    LaunchedEffect(editId){if(editId==null)photoFirst=false}
    var failure by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var removeId by rememberSaveable{mutableStateOf<String?>(null)}
    var savedName by rememberSaveable{mutableStateOf("")}
    val k=category?.let(CatalogKind::valueOf)
    fun saveSelected(v:CatalogMaterial){
        if(storeMode||v.kind==CatalogKind.TILE||v.kind==CatalogKind.WATERPROOFING){
            val use=if(v.kind==CatalogKind.TILE&&tileFilter!="ALL")TileUse.valueOf(tileFilter)else v.tileUse
            importedDraft=CatalogCodec.encode(listOf(v.copy(tileUse=use)));newCode="";failure=false;editId="";return
        }
        busy=true;failure=false;savedName=""
        scope.launch{try{
            repo.saveMaterial(v)
            // Confirm the same stored record is visible to every editor before showing success.
            check(repo.catalogSnapshot().any{it==v})
            query="";savedName=v.displayName
        }catch(e:CancellationException){throw e}catch(_:Exception){failure=true}finally{busy=false}}
    }
    fun back():Boolean{
        if(busy)return true
        if(removeId!=null){removeId=null;return true}
        if(editId!=null){editId=null;importedDraft="";failure=false;return true}
        if(category!=null){category=null;query="";savedName="";failure=false;return true}
        if(storeMode){storeMode=false;query="";savedName="";failure=false;return true}
        return false
    }
    SideEffect{onBackHandler(::back)}
    DisposableEffect(Unit){onDispose{onBackHandler(null)}}
    val prompt=stringResource(R.string.catalog_scan)
    val scanner=rememberLauncherForActivityResult(ScanContract()){r->
        r.contents?.let{code->
            failure=false;importedDraft=""
            val matches=values.filter{MaterialLabelParser.sameCode(it.barcode,code)&&it.kind==k}
            val existing=matches.singleOrNull()
            if(matches.size>1){query=code;editId=null}
            else {
                val candidate=if(existing==null&&k!=null)builtinBarcodeCard(code,k) else null
                if(candidate!=null){
                    val use=if(candidate.kind==CatalogKind.TILE&&tileFilter!="ALL")TileUse.valueOf(tileFilter)else candidate.tileUse
                    importedDraft=CatalogCodec.encode(listOf(candidate.copy(tileUse=use)));newCode="";editId=""
                }
                else{newCode=if(existing==null)code else "";editId=existing?.id?:""}
            }
        }
    }
    val id=editId
    if(id!=null&&k!=null){
        val initial=if(id.isEmpty()&&importedDraft.isNotBlank())CatalogCodec.decode(importedDraft).single()else values.firstOrNull{it.id==id}
        if(id.isEmpty()||initial!=null)key(id,k){
            CatalogEdit(initial,newCode,setOf(k),busy,failure,{editId=null;importedDraft="";failure=false},if(id.isEmpty())null else { {removeId=id} },fullPage=true,autoLabel=photoFirst,physicalStore=storeMode,defaultTileUse=if(tileFilter=="ALL")TileUse.BOTH else TileUse.valueOf(tileFilter)){v->
                busy=true;failure=false
                scope.launch{try{repo.saveMaterial(v);check(repo.catalogSnapshot().any{it==v});query="";savedName=v.displayName;editId=null;importedDraft="";if(v.kind==CatalogKind.TILE&&tileFilter!="ALL")tileFilter=v.tileUse.name}catch(e:CancellationException){throw e}catch(_:Exception){failure=true}finally{busy=false}}
            }
        }
    }else if(k==null){
        LazyColumn(Modifier.fillMaxSize().padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            item{
                if(storeMode){
                    Text(stringResource(R.string.helper_store),style=MaterialTheme.typography.headlineSmall)
                    Text(stringResource(R.string.catalog_store_note),style=MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick={storeMode=false},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.back))}
                }else Button(onClick={storeMode=true;query="";tileFilter="ALL";savedName="";failure=false},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.helper_store))}
            }
            items(CatalogKind.entries.toList()){kind->
                OutlinedCard(onClick={category=kind.name;query="";tileFilter="ALL";failure=false},modifier=Modifier.fillMaxWidth()){
                    Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically){
                        Text(stringResource(kindLabel(kind)),style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
                        Text(values.count{it.kind==kind}.toString(),style=MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.width(10.dp));Text("›")
                    }
                }
            }
        }
    }else{
        LazyColumn(Modifier.fillMaxSize().padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            item{
                if(storeMode)Text(stringResource(R.string.helper_store),style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.primary)
                Text(stringResource(kindLabel(k))+" · "+values.count{it.kind==k},style=MaterialTheme.typography.headlineSmall)
                if(k==CatalogKind.TILE)TileUseFilter(tileFilter){tileFilter=it}
                if(storeMode){
                    Button(enabled=!busy,onClick={failure=false;newCode="";importedDraft="";photoFirst=true;editId=""},modifier=Modifier.fillMaxWidth()){
                        Text(stringResource(R.string.material_label_photo))
                    }
                }else{
                EuropeanRetailSearch(query,!busy,setOf(k),onProduct={v->
                    importedDraft=CatalogCodec.encode(listOf(v.copy(tileUse=if(k==CatalogKind.TILE&&tileFilter!="ALL")TileUse.valueOf(tileFilter)else v.tileUse)));newCode="";failure=false;photoFirst=false;editId=""
                }){failure=true}
                OutlinedButton(enabled=!busy,onClick={failure=false;newCode="";importedDraft="";photoFirst=true;editId=""},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.material_label_photo))}
                Button(enabled=!busy,onClick={failure=false;newCode="";importedDraft="";photoFirst=false;editId=""},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.catalog_add))}
                if(k==CatalogKind.PAINT||k==CatalogKind.PRIMER)BuiltinPaintPicker(setOf(k),!busy){v->saveSelected(v)}
            if(k==CatalogKind.WATERPROOFING)WetCatalogProductPicker(!busy){v->saveSelected(v)}
                ManufacturerProductPicker(k,"",!busy){v->try{saveSelected(v.card())}catch(_:Exception){failure=true}}
                if(!storeMode)InternetMaterialSearchButton(k,!busy,query){v->try{saveSelected(v.card())}catch(_:Exception){failure=true}}
                RetailImportButton(k,!busy,query.takeIf{MaterialLabelParser.gtin(it)!=null}.orEmpty()){v->
                    importedDraft=CatalogCodec.encode(listOf(v.copy(tileUse=if(k==CatalogKind.TILE&&tileFilter!="ALL")TileUse.valueOf(tileFilter)else v.tileUse)));newCode="";failure=false;editId=""
                }
                OfficialImportButton(k,!busy){v->try{saveSelected(v.card())}catch(_:Exception){failure=true}}
                OutlinedButton(enabled=!busy,onClick={try{scanner.launch(scanOptions(prompt))}catch(_:Exception){failure=true}},modifier=Modifier.fillMaxWidth()){Text(prompt)}
                }
                if(!storeMode)OutlinedTextField(query,{query=it},label={Text(stringResource(R.string.catalog_search))},singleLine=true,modifier=Modifier.fillMaxWidth())
                if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
                if(savedName.isNotBlank())Text(stringResource(R.string.tile_saved)+" · "+savedName,color=MaterialTheme.colorScheme.primary)
                if(failure)Text(stringResource(R.string.operation_failed),color=MaterialTheme.colorScheme.error)
            }
            val filtered=values.filter{it.kind==k&&(k!=CatalogKind.TILE||tileFilter=="ALL"||it.tileUse==TileUse.valueOf(tileFilter))&&((it.displayName+" "+it.barcode+" "+it.color).contains(query,true)||MaterialLabelParser.sameCode(it.barcode,query))}
            if(filtered.isEmpty())item{Text(stringResource(R.string.catalog_empty))}
            items(filtered,key={it.id}){v->CatalogRow(v,onDelete={removeId=v.id},deleteEnabled=!busy){if(!busy){failure=false;importedDraft="";editId=v.id;newCode=""}}}
        }
    }
    removeId?.let{rid->AlertDialog(onDismissRequest={removeId=null},title={Text(stringResource(R.string.delete))},
        text={Text(values.firstOrNull{it.id==rid}?.displayName.orEmpty())},
        confirmButton={TextButton(onClick={removeId=null;busy=true;scope.launch{
            try{repo.deleteMaterial(rid);editId=null}catch(e:CancellationException){throw e}catch(_:Exception){failure=true}finally{busy=false}
        }}){Text(stringResource(R.string.delete))}},dismissButton={TextButton(onClick={removeId=null}){Text(stringResource(R.string.cancel))}})}
}

/** Shared picker: manual selection, or camera scan and create a missing product. */
@Composable internal fun CatalogPicker(allowed:Set<CatalogKind>,enabled:Boolean=true,showChosen:Boolean=true,tileFloor:Boolean?=null,scanShortcut:Boolean=false,apply:(CatalogMaterial)->Unit){
    val targetCurrency=LocalProjectMarket.current.currency
    var foreignPrice by remember{mutableStateOf(false)}
    fun useInProject(v:CatalogMaterial){foreignPrice=v.currency!=targetCurrency&&v.price.toBigDecimalOrNull()?.signum()==1;apply(v.copy(price=v.priceIn(targetCurrency),currency=targetCurrency))}
    val context=LocalContext.current
    val repo=remember(context.applicationContext){(context.applicationContext as RenovateApplication).settings}
    val values by repo.materials.collectAsState(initial=emptyList())
    val scope=rememberCoroutineScope()
    var open by rememberSaveable{mutableStateOf(false)}
    var query by rememberSaveable{mutableStateOf("")}
    var code by rememberSaveable{mutableStateOf<String?>(null)}
    var photoFirst by rememberSaveable{mutableStateOf(false)}
    LaunchedEffect(code){if(code==null)photoFirst=false}
    var chosen by rememberSaveable{mutableStateOf("")}
    var editExisting by rememberSaveable(stateSaver=Saver<CatalogMaterial?,String>(save={v->v?.let{CatalogCodec.encode(listOf(it))}.orEmpty()},restore={raw->if(raw.isBlank())null else CatalogCodec.decode(raw).single()})){mutableStateOf<CatalogMaterial?>(null)}
    var suggestedBrand by rememberSaveable{mutableStateOf("")}
    var suggestedKind by rememberSaveable{mutableStateOf<String?>(null)}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf(false)}
    val prompt=stringResource(R.string.catalog_scan)
    fun accepts(v:CatalogMaterial)=v.kind in allowed&&(v.kind!=CatalogKind.TILE||tileFloor==null||v.tileUse.allows(tileFloor))
    fun reviewStoreCard(card:CatalogMaterial){
        val use=if(card.kind==CatalogKind.TILE&&tileFloor!=null){if(tileFloor)TileUse.FLOOR else TileUse.WALL}else card.tileUse
        editExisting=card.copy(tileUse=use);suggestedKind=card.kind.name;suggestedBrand="";photoFirst=false;code="";open=false;error=false
    }
    fun useCard(card:CatalogMaterial){
        val use=if(card.kind==CatalogKind.TILE&&tileFloor!=null){if(tileFloor)TileUse.FLOOR else TileUse.WALL}else card.tileUse
        val candidate=card.copy(tileUse=use)
        val existing=values.firstOrNull{it.kind==candidate.kind&&it.sourceUrl.isNotBlank()&&it.sourceUrl==candidate.sourceUrl&&it.name==candidate.name&&it.volume==candidate.volume&&it.width==candidate.width&&it.length==candidate.length&&it.pack==candidate.pack&&it.rate==candidate.rate&&it.repeat==candidate.repeat&&it.offset==candidate.offset&&it.color==candidate.color&&it.barcode==candidate.barcode&&it.currency==candidate.currency&&accepts(it)}
        val v=existing?.let{if(it.photo.isBlank()&&candidate.photo.isNotBlank())it.copy(photo=candidate.photo)else it}?:candidate
        open=false;error=false
        if(!v.readyForCalculation){editExisting=v;code="";suggestedBrand="";suggestedKind=v.kind.name;return}
        busy=true
        scope.launch{try{
            if(existing==null||existing!=v)repo.saveMaterial(v)
            useInProject(v);chosen=v.displayName
        }catch(e:CancellationException){throw e}catch(_:Exception){error=true}finally{busy=false}}
    }
    val scanner=rememberLauncherForActivityResult(ScanContract()){result->
        result.contents?.let{raw->
            error=false
            val known=values.filter{MaterialLabelParser.sameCode(it.barcode,raw)&&it.kind in allowed}
            val matches=known.filter(::accepts)
            val v=matches.singleOrNull()
            if(matches.size>1){query=raw;open=true}
            else if(v==null&&known.isNotEmpty()){error=true;open=false}
            else if(v==null){
                val candidate=allowed.mapNotNull{builtinBarcodeCard(raw,it)}.singleOrNull()
                query=raw;suggestedBrand="";suggestedKind=candidate?.kind?.name
                editExisting=candidate?.let{if(it.kind==CatalogKind.TILE&&tileFloor!=null)it.copy(tileUse=if(tileFloor)TileUse.FLOOR else TileUse.WALL)else it}
                code=raw;open=false
            }
            else{editExisting=v;code="";open=false}
        }
    }
    OutlinedButton(enabled=enabled&&!busy,onClick={query="";error=false;open=true},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.catalog_choose))}
    fun startPhoto(){editExisting=null;suggestedBrand="";suggestedKind=null;photoFirst=true;code="";open=false;error=false}
    OutlinedButton(enabled=enabled&&!busy,onClick=::startPhoto,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.material_label_photo))}
    if(scanShortcut){
        OutlinedButton(enabled=enabled&&!busy,onClick={try{scanner.launch(scanOptions(prompt))}catch(_:Exception){error=true}},modifier=Modifier.fillMaxWidth()){Text(prompt)}
        EuropeanRetailSearch(query,enabled&&!busy,allowed,onProduct=::reviewStoreCard){error=true}
        OutlinedButton(enabled=enabled&&!busy,onClick={editExisting=null;suggestedBrand="";suggestedKind=null;photoFirst=false;code="";open=false},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.store_manual_entry))}
    }
    if(foreignPrice)Text(stringResource(R.string.catalog_price_currency_note)+" ("+targetCurrency+")",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
    if(showChosen&&chosen.isNotBlank())Text(chosen,style=MaterialTheme.typography.bodySmall)
    if(error)Text(stringResource(R.string.catalog_error),color=MaterialTheme.colorScheme.error)
    if(open)AlertDialog(onDismissRequest={open=false},title={Text(stringResource(R.string.catalog_title))},text={
        Column(Modifier.heightIn(max=if(compactWindow())220.dp else 520.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
            OutlinedButton(onClick={try{scanner.launch(scanOptions(prompt))}catch(_:Exception){error=true}},modifier=Modifier.fillMaxWidth()){Text(prompt)}
            OutlinedButton(enabled=!busy,onClick=::startPhoto,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.material_label_photo))}
            OutlinedButton(onClick={editExisting=null;suggestedBrand="";suggestedKind=null;photoFirst=false;code="";open=false},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.store_manual_entry))}
            // Product selection goes directly to real cards, not an empty brand form.
            EuropeanRetailSearch(query,!busy,allowed,onProduct=::reviewStoreCard){error=true}
            for(k in allowed)key(k){
                ManufacturerProductPicker(k,"",!busy){v->useCard(v.card())}
                InternetMaterialSearchButton(k,!busy,query){v->try{useCard(v.card())}catch(_:Exception){error=true}}
                RetailImportButton(k,!busy,query.takeIf{MaterialLabelParser.gtin(it)!=null}.orEmpty(),::reviewStoreCard)
                OfficialImportButton(k,!busy){v->useCard(v.card())}
            }
            if(allowed.any{it==CatalogKind.PAINT||it==CatalogKind.PRIMER}){
                BuiltinPaintPicker(allowed,!busy,::useCard)
            }
            OutlinedTextField(query,{query=it},label={Text(stringResource(R.string.catalog_search))},singleLine=true)
            Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
                val matches=values.filter{accepts(it)&&((it.displayName+" "+it.barcode).contains(query,true)||MaterialLabelParser.sameCode(it.barcode,query))}
                if(matches.isEmpty())Text(stringResource(R.string.catalog_empty))
                for(v in matches)CatalogRow(v){
                    if(v.readyForCalculation){useInProject(v);chosen=v.displayName;open=false}
                    else{editExisting=v;code="";open=false}
                }
            }
        }
    },confirmButton={TextButton(onClick={open=false}){Text(stringResource(R.string.cancel))}})
    code?.let{raw->key(editExisting?.id){
        CatalogEdit(editExisting,raw,allowed,busy,error,{code=null;editExisting=null;error=false},null,suggestedBrand,suggestedKind,autoLabel=photoFirst,defaultTileUse=tileFloor?.let{if(it)TileUse.FLOOR else TileUse.WALL}?:TileUse.BOTH){v->
            busy=true;error=false
            scope.launch{try{
                if(v.readyForCalculation&&accepts(v)){
                    repo.saveMaterial(v);useInProject(v);chosen=v.displayName;code=null;editExisting=null
                }else{error=true}
            }catch(e:CancellationException){throw e}catch(_:Exception){error=true}finally{busy=false}}
        }
    }}
}
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun CatalogEdit(initial:CatalogMaterial?,barcode:String,allowed:Set<CatalogKind>,busy:Boolean,saveError:Boolean,close:()->Unit,remove:(()->Unit)?,suggestedBrand:String="",suggestedKind:String?=null,fullPage:Boolean=false,autoLabel:Boolean=false,defaultTileUse:TileUse=TileUse.BOTH,physicalStore:Boolean=false,save:(CatalogMaterial)->Unit){
    val id=rememberSaveable{initial?.id?:UUID.randomUUID().toString()}
    var kind by rememberSaveable{mutableStateOf((initial?.kind?:suggestedKind?.let(CatalogKind::valueOf)?.takeIf{it in allowed}?:allowed.first()).name)}
    var tileUse by rememberSaveable{mutableStateOf((initial?.tileUse?:defaultTileUse).name)}
    var name by rememberSaveable{mutableStateOf(initial?.name.orEmpty())}
    var brand by rememberSaveable{mutableStateOf(initial?.brand?:suggestedBrand)}
    var code by rememberSaveable{mutableStateOf(initial?.barcode?:barcode)}
    var color by rememberSaveable{mutableStateOf(initial?.color.orEmpty())}
    var width by rememberSaveable{mutableStateOf(initial?.width.orEmpty())}
    var length by rememberSaveable{mutableStateOf(initial?.length.orEmpty())}
    var pack by rememberSaveable{mutableStateOf(initial?.pack.orEmpty())}
    var price by rememberSaveable{mutableStateOf(initial?.price?:"0")}
    val defaultCurrency=LocalProjectMarket.current.currency
    var currency by rememberSaveable{mutableStateOf(initial?.currency?:defaultCurrency)}
    var volume by rememberSaveable{mutableStateOf(initial?.volume.orEmpty())}
    var rate by rememberSaveable{mutableStateOf(initial?.rate.orEmpty())}
    var repeat by rememberSaveable{mutableStateOf(initial?.repeat?:"0")}
    var offset by rememberSaveable{mutableStateOf(initial?.offset?:"0")}
    var photo by rememberSaveable{mutableStateOf(initial?.photo.orEmpty())}
    var sourceUrl by rememberSaveable{mutableStateOf(initial?.sourceUrl.orEmpty())}
    var wetUnit by rememberSaveable{mutableStateOf(initial?.wetUnit?.ifBlank{"KG"}?:"KG")}
    var invalid by remember{mutableStateOf(false)}
    val photoContext=LocalContext.current
    val photoScope=rememberCoroutineScope()
    var photoBusy by remember{mutableStateOf(false)}
    val picturePicker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->
        if(uri!=null){photoBusy=true;photoScope.launch{try{photo=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){val bitmap=readLabelBitmap(photoContext,uri);try{thumbnail(bitmap)}finally{bitmap.recycle()}}}catch(e:CancellationException){throw e}catch(_:Exception){invalid=true}finally{photoBusy=false}}}
    }
    val prompt=stringResource(R.string.catalog_scan)
    var labelOpen by rememberSaveable{mutableStateOf(autoLabel)}
    var scanSearch by rememberSaveable{mutableStateOf(initial==null&&MaterialLabelParser.gtin(barcode)!=null)}
    var advancedImport by rememberSaveable{mutableStateOf(false)}
    val scanner=rememberLauncherForActivityResult(ScanContract()){it.contents?.let{raw->
        if(!StoreDraft.sameVerifiedCode(code,raw)){
            name="";brand="";width="";length="";pack="";volume="";rate="";repeat="";offset="";color="";price="0";photo="";sourceUrl=""
        }
        code=raw;scanSearch=MaterialLabelParser.gtin(raw)!=null
    }}
    var labelQuery by rememberSaveable{mutableStateOf("")}
    val k=CatalogKind.valueOf(kind)
    if(labelOpen) MaterialLabelDialog(k,close={labelOpen=false},physicalStore=physicalStore,autoCapture=physicalStore){result,selected->
        val sameLabel=StoreDraft.sameVerifiedCode(code,result.barcode)
        if(selected==null&&!sameLabel){name="";brand="";width="";length="";pack="";volume="";rate="";repeat="";offset="";color="";price="0";sourceUrl="";code=""}
        photo=if(physicalStore)result.photo else selected?.photo?.ifBlank{result.photo}?:result.photo
        if(result.barcode.isNotBlank())code=result.barcode
        labelQuery=result.query
        if(selected!=null){
            name=selected.name;brand=selected.brand;sourceUrl=selected.sourceUrl
            code=if(result.barcode.isNotBlank()&&MaterialLabelParser.sameCode(result.barcode,selected.barcode))result.barcode else selected.barcode
            if(selected.kind==CatalogKind.WATERPROOFING){wetUnit=selected.wetUnit;color=selected.color}
            else color=selected.color
            price=selected.price;currency=selected.currency
            val exact=StoreDraft.sameVerifiedCode(result.barcode,selected.barcode)
            width=selected.width.ifBlank{if(exact)result.facts.width else ""};length=selected.length.ifBlank{if(exact)result.facts.length else ""};pack=selected.pack.ifBlank{if(exact&&(k!=CatalogKind.WATERPROOFING||selected.wetUnit==result.facts.wetUnit))result.facts.pack else ""}
            repeat=selected.repeat.ifBlank{if(exact)result.facts.repeat else ""};offset=selected.offset.ifBlank{if(exact)result.facts.offset else ""};volume=selected.volume.ifBlank{if(exact)result.facts.volume else ""};rate=selected.rate.ifBlank{if(exact&&(k!=CatalogKind.WATERPROOFING||selected.wetUnit==result.facts.wetUnit))result.facts.rate else ""}
        }else{
            if(brand.isBlank())brand=result.facts.brand
            if(name.isBlank())name=result.facts.article.ifBlank{result.query.takeIf{MaterialLabelParser.gtin(it)==null}.orEmpty().take(120)}
            if(k==CatalogKind.PAINT||k==CatalogKind.PRIMER){
                if(volume.isBlank())volume=result.facts.volume
                if(rate.isBlank())rate=result.facts.rate
            }else if(k==CatalogKind.WATERPROOFING){
                if(pack.isBlank()&&result.facts.wetUnit.isNotBlank()){wetUnit=result.facts.wetUnit;pack=result.facts.pack;if(rate.isBlank())rate=result.facts.rate}
            }else{
                if(width.isBlank())width=result.facts.width
                if(length.isBlank())length=result.facts.length
                if(pack.isBlank())pack=result.facts.pack
                if(k==CatalogKind.WALLPAPER){
                    if(!sameLabel||repeat.isBlank())repeat=result.facts.repeat
                    if(!sameLabel||offset.isBlank())offset=result.facts.offset
                }
            }
        }
        labelOpen=false
    }
    fun applyStoreCard(v:CatalogMaterial){
                val same=StoreDraft.sameVerifiedCode(code,v.barcode)
                name=v.name;brand=v.brand;code=v.barcode.ifBlank{if(same)code else ""};sourceUrl=v.sourceUrl
                width=v.width.ifBlank{if(same)width else ""};length=v.length.ifBlank{if(same)length else ""};pack=v.pack.ifBlank{if(same&&(k!=CatalogKind.WATERPROOFING||v.wetUnit==wetUnit))pack else ""}
                volume=v.volume.ifBlank{if(same)volume else ""};rate=v.rate.ifBlank{if(same&&(k!=CatalogKind.WATERPROOFING||v.wetUnit==wetUnit))rate else ""}
                if(!same){price="0";color="";photo="";currency=v.currency}
                if(v.photo.isNotBlank())photo=v.photo
                if(k==CatalogKind.WALLPAPER){repeat=v.repeat;offset=v.offset}
                if(k==CatalogKind.WATERPROOFING){if(v.wetUnit.isNotBlank())wetUnit=v.wetUnit else if(!same)wetUnit="KG"}
    }
    fun decimal(v:String)=if(v.isBlank())""else DecimalInput.parse(v).stripTrailingZeros().toPlainString()
    val defaultName=stringResource(kindLabel(k))
    val fields:@Composable ()->Unit={
        Column(Modifier.then(if(fullPage)Modifier.fillMaxWidth() else Modifier.heightIn(max=if(compactWindow())220.dp else 520.dp)).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
            if(fullPage)Text(stringResource(kindLabel(k)),style=MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.catalog_draft_note),style=MaterialTheme.typography.bodySmall)
            if(initial==null&&MaterialLabelParser.gtin(barcode)!=null&&sourceUrl.isBlank())Text(stringResource(R.string.store_product_not_found),color=MaterialTheme.colorScheme.error)
            if(allowed.size>1)FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){for(v in allowed)FilterChip(selected=k==v,onClick={kind=v.name;color="";sourceUrl=""},enabled=!busy,label={Text(stringResource(kindLabel(v)))})}
            if(k==CatalogKind.TILE){
                Text(stringResource(R.string.catalog_tile_use))
                TileUseFilter(tileUse,includeAll=false,enabled=!busy){tileUse=it}
            }
            OutlinedButton(enabled=!busy,onClick={labelOpen=true},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.material_label_photo))}
            OutlinedTextField(name,{name=it},label={Text(stringResource(R.string.name))},enabled=!busy,singleLine=true)
            OutlinedTextField(brand,{brand=it},label={Text(stringResource(R.string.catalog_brand))},enabled=!busy,singleLine=true)
            if(!physicalStore){
            EuropeanRetailSearch(code.ifBlank{labelQuery.ifBlank{listOf(brand,name).filter{it.isNotBlank()}.joinToString(" ")}},!busy,setOf(k),expectedBarcode=code,autoOpen=scanSearch&&!labelOpen,onProduct={v->scanSearch=false;applyStoreCard(v)}){invalid=true}
            TextButton(enabled=!busy,onClick={advancedImport=!advancedImport}){Text(stringResource(R.string.repair_advanced)+(if(advancedImport)" −" else " +"))}
            if(advancedImport){

            if(k==CatalogKind.WATERPROOFING)WetCatalogProductPicker(!busy){v->
                name=v.name;brand=v.brand;pack=v.pack;rate=v.rate;wetUnit=v.wetUnit;color=v.color;code="";price="0";photo="";sourceUrl=v.sourceUrl
            }
            if(k==CatalogKind.PAINT||k==CatalogKind.PRIMER)BuiltinPaintPicker(setOf(k),!busy){v->
                name=v.name;brand=v.brand;volume=v.volume;rate=v.rate;color=v.color;code="";price="0";sourceUrl=v.sourceUrl
            }
            ManufacturerPicker(setOf(k),!busy){brand=it}
            ManufacturerProductPicker(k,brand,!busy){v->
                name=v.name;brand=v.brand;width=v.width;length=v.length
                pack=v.pack
                repeat=v.repeat;offset=v.offset
                code=v.barcode
                color="";price="";photo="";sourceUrl=runCatching{OfficialProductSource.normalize(v.url,k).url}.getOrDefault("")
            }
            InternetMaterialSearchButton(k,!busy,code.ifBlank{labelQuery.ifBlank{listOf(brand,name).filter{it.isNotBlank()}.joinToString(" ")}},autoOpen=false,expectedBarcode=code){v->
                name=(v.name+if(v.article.isBlank())""else " · "+v.article).take(120)
                brand=v.page.brand.display;width=v.width;length=v.length
                repeat=v.repeat;offset=v.offset;pack=v.pack
                code=v.barcode.takeIf{MaterialLabelParser.gtin(it)!=null}.orEmpty()
                price="";color="";photo="";sourceUrl=v.page.url
            }

            RetailImportButton(k,!busy,code,::applyStoreCard)
            OfficialImportButton(k,!busy){v->
                name=(v.name+if(v.article.isBlank())""else " · "+v.article).take(120)
                brand=v.page.brand.display;width=v.width;length=v.length
                repeat=v.repeat;offset=v.offset;pack=v.pack
                code=v.barcode;price="";color="";photo="";sourceUrl=v.page.url
            }
            }
            }
            if(sourceUrl.isNotBlank()){
                Text(sourceUrl,style=MaterialTheme.typography.bodySmall)
                TextButton(onClick={sourceUrl=""}){Text(stringResource(R.string.delete)+" · "+stringResource(R.string.catalog_product_link))}
            }
            OutlinedTextField(code,{code=it},label={Text(stringResource(R.string.catalog_barcode))},enabled=!busy,singleLine=true)
            if(!physicalStore)OutlinedButton(enabled=!busy,onClick={try{scanner.launch(scanOptions(prompt))}catch(_:Exception){invalid=true}}){Text(prompt)}
            CatalogPhoto(photo)
            OutlinedButton(enabled=!busy&&!photoBusy,onClick={try{picturePicker.launch("image/*")}catch(_:Exception){invalid=true}},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.photo_gallery)+" · "+stringResource(R.string.catalog_photo))}
            if(photoBusy)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(photo.isNotEmpty())TextButton(enabled=!busy,onClick={photo=""}){Text(stringResource(R.string.delete)+" · "+stringResource(R.string.catalog_photo))}
            val liquid=k==CatalogKind.PAINT||k==CatalogKind.PRIMER
            OutlinedTextField(color,{color=it},label={Text(stringResource(if(k==CatalogKind.WATERPROOFING)R.string.wet_variant else if(liquid)R.string.paint_color else R.string.catalog_color))},enabled=!busy,singleLine=true)
            if(k==CatalogKind.WATERPROOFING){
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    for(u in listOf("KG","L","M","PIECE"))FilterChip(selected=wetUnit==u,onClick={wetUnit=u;pack="";rate=""},enabled=!busy,label={Text(catalogWetUnit(u))})
                }
                OutlinedTextField(pack,{pack=it},label={Text(stringResource(R.string.shop_package_size)+" ("+catalogWetUnit(wetUnit)+")")},enabled=!busy,singleLine=true)
                if(wetUnit=="KG"||wetUnit=="L")OutlinedTextField(rate,{rate=it},label={Text(stringResource(R.string.wet_rate)+" ("+catalogWetUnit(wetUnit)+"/m²)")},enabled=!busy,singleLine=true)
            }else if(liquid){
                OutlinedTextField(volume,{volume=it},label={Text(stringResource(R.string.paint_package_volume)+" (L)")},enabled=!busy,singleLine=true)
                OutlinedTextField(rate,{rate=it},label={Text(stringResource(R.string.paint_rate)+" (m²/L)")},enabled=!busy,singleLine=true)
            }else{
                DimensionField(width,{width=it},R.string.tile_width,UnitSystem.METRIC,600,!busy)
                DimensionField(length,{length=it},if(k==CatalogKind.TILE)R.string.tile_height else if(k==CatalogKind.WALLPAPER)R.string.paper_roll_length else R.string.floor_board_length,UnitSystem.METRIC,if(k==CatalogKind.WALLPAPER)10050 else 1200,!busy)
                if(k==CatalogKind.WALLPAPER){
                    OutlinedTextField(repeat,{repeat=it},label={Text(stringResource(R.string.paper_repeat)+" (mm)")},enabled=!busy,singleLine=true)
                    OutlinedTextField(offset,{offset=it},label={Text(stringResource(R.string.paper_drop)+" (mm)")},enabled=!busy,singleLine=true)
                }else OutlinedTextField(pack,{pack=it},label={Text(stringResource(R.string.tile_per_pack))},enabled=!busy,singleLine=true)
            }
            CurrencyChoice(currency,!busy){currency=it;price="0"}
            OutlinedTextField(price,{price=it},label={Text(stringResource(R.string.tile_price)+" ("+currency+")")},enabled=!busy,singleLine=true)
            if(invalid||saveError)Text(stringResource(R.string.catalog_error),color=MaterialTheme.colorScheme.error)
            if(remove!=null)TextButton(enabled=!busy,onClick=remove){Text(stringResource(R.string.delete))}
        }
    }
    fun submit(){
        try{
            val liquid=k==CatalogKind.PAINT||k==CatalogKind.PRIMER
            val wet=k==CatalogKind.WATERPROOFING
            val v=CatalogMaterial(id,k,name.trim().ifBlank{if(wet)defaultName else defaultName+" "+if(liquid)volume+" L" else width+" × "+length},brand.trim(),code.trim(),color.trim(),
                if(liquid||wet)"" else decimal(width),if(liquid||wet)"" else decimal(length),
                if(wet)decimal(pack)else if(liquid||k==CatalogKind.WALLPAPER)"" else pack.trim(),decimal(price).ifBlank{"0"},
                if(liquid)decimal(volume)else"",if(liquid||(wet&&wetUnit in setOf("KG","L")))decimal(rate)else"",
                if(k==CatalogKind.WALLPAPER)decimal(repeat)else"0",if(k==CatalogKind.WALLPAPER)decimal(offset)else"0",photo,sourceUrl,if(wet)wetUnit else "",if(k==CatalogKind.TILE)TileUse.valueOf(tileUse)else TileUse.BOTH,currency)
            invalid=false;save(v)
        }catch(_:Exception){invalid=true}
    }
    if(fullPage){
        Column(Modifier.fillMaxSize().padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Box(Modifier.weight(1f)){fields()}
            if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(invalid||saveError)Text(stringResource(R.string.catalog_error),color=MaterialTheme.colorScheme.error)
            Button(enabled=!busy&&!photoBusy,onClick=::submit,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.save))}
        }
    }else AlertDialog(onDismissRequest={if(!busy)close()},title={Text(stringResource(R.string.catalog_title))},text=fields,
        confirmButton={TextButton(enabled=!busy&&!photoBusy,onClick=::submit){Text(stringResource(R.string.save))}},
        dismissButton={TextButton(enabled=!busy,onClick=close){Text(stringResource(R.string.cancel))}})
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun TileUseFilter(value:String,includeAll:Boolean=true,enabled:Boolean=true,select:(String)->Unit){
    FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
        if(includeAll)FilterChip(selected=value=="ALL",onClick={select("ALL")},enabled=enabled,label={Text(stringResource(R.string.catalog_tile_all))})
        for(use in TileUse.entries)FilterChip(selected=value==use.name,onClick={select(use.name)},enabled=enabled,label={Text(stringResource(tileUseLabel(use)))})
    }
}
