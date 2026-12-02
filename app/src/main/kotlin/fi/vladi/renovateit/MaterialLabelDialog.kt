package fi.vladi.renovateit

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import fi.vladi.renovateit.math.CatalogKind
import fi.vladi.renovateit.math.CatalogMaterial
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

internal data class MaterialLabel(val text:String,val query:String,val barcode:String,val photo:String,val volume:String,val rate:String)

private class LabelCamera:ActivityResultContracts.TakePicture(){
    override fun createIntent(context:Context,input:Uri):Intent=super.createIntent(context,input).apply{
        clipData=ClipData.newRawUri("material",input)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    }
}

/** Only an unambiguous explicitly printed number is suggested. For ranges or
 * conflicting values leave the field blank; the user must verify every value. */
private fun singleNumber(text:String,pattern:Regex):String=
    pattern.findAll(text).map{it.groupValues[1].replace(',','.')}.distinct().toList().singleOrNull().orEmpty()

private fun labelValues(text:String,barcode:String,photo:String):MaterialLabel{
    val volume=singleNumber(text,Regex("""(?im)(?<![\d.,–-])(\d+(?:[.,]\d+)?)\s*(?:l|litres?|liters?)\b(?!\s*/)(?!\s*[-–])"""))
    val rate=if(Regex("""\d\s*[-–]\s*\d""").containsMatchIn(text))"" else singleNumber(text,Regex("""(?i)(?<![\d.,])(\d+(?:[.,]\d+)?)\s*m[²2]\s*/\s*l\b"""))
    val query=text.lineSequence().map{it.trim()}.filter{it.any(Char::isLetter)}.take(3).joinToString(" ").take(240)
    return MaterialLabel(text.take(4000),query,barcode,photo,volume,rate)
}

private fun readLabelBitmap(context:Context,uri:Uri):Bitmap{
    val resolver=context.contentResolver
    if(Build.VERSION.SDK_INT>=28)return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver,uri)){decoder,info,_->
        val scale=(2048.0/maxOf(info.size.width,info.size.height)).coerceAtMost(1.0)
        decoder.setTargetSize((info.size.width*scale).toInt().coerceAtLeast(1),(info.size.height*scale).toInt().coerceAtLeast(1))
        decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
    }
    val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
    resolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,opts)}
    require(opts.outWidth>0&&opts.outHeight>0)
    var sample=1
    while(maxOf(opts.outWidth,opts.outHeight)/sample>2048)sample*=2
    opts.inJustDecodeBounds=false;opts.inSampleSize=sample
    return requireNotNull(resolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,opts)})
}

private fun recognizeLabel(context:Context,uri:Uri):MaterialLabel{
    val bitmap=readLabelBitmap(context,uri)
    val pixels=IntArray(bitmap.width*bitmap.height)
    bitmap.getPixels(pixels,0,bitmap.width,0,0,bitmap.width,bitmap.height)
    val barcode=runCatching{MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(bitmap.width,bitmap.height,pixels)))).text}
        .getOrDefault("").takeIf{it.matches(Regex("""\d{8}|\d{12,14}"""))}.orEmpty()
    val client=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    val text=try{Tasks.await(client.process(InputImage.fromBitmap(bitmap,0)),25,TimeUnit.SECONDS).text}
        finally{client.close()}
    return labelValues(text,barcode,thumbnail(bitmap))
}

private fun labelCandidates(kind:CatalogKind,label:MaterialLabel):List<CatalogMaterial>{
    fun match(name:String,brand:String,code:String):Boolean{
        if(label.barcode.isNotBlank()&&code.isNotBlank())return label.barcode==code
        val text=label.text.lowercase()
        return brand.isNotBlank()&&name.isNotBlank()&&text.contains(brand.lowercase())&&text.contains(name.lowercase())
    }
    val paints=builtinPaintCards().filter{it.kind==kind&&match(it.name,it.brand,it.barcode)}
    val others=ManufacturerDirectory.products.filter{it.kind==kind&&match(it.name,it.brand,it.barcode)}.map{
        CatalogMaterial(UUID.randomUUID().toString(),it.kind,it.name,it.brand,it.barcode,width=it.width,length=it.length,pack=it.pack,repeat=it.repeat,offset=it.offset,sourceUrl=it.url)
    }
    return (paints+others).take(20)
}

/** On-device OCR; photo stays local. Only a user-reviewed text query is sent to
 * the external browser. No credentials, account, cloud OCR or paid service. */
@Composable internal fun MaterialLabelDialog(kind:CatalogKind,close:()->Unit,accept:(MaterialLabel,CatalogMaterial?)->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var result by remember{mutableStateOf<MaterialLabel?>(null)}
    var selected by remember{mutableStateOf<CatalogMaterial?>(null)}
    var query by rememberSaveable{mutableStateOf("")}
    var pending by rememberSaveable{mutableStateOf<String?>(null)}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableIntStateOf(0)}
    fun load(uri:Uri,file:File?=null){
        busy=true;error=0;selected=null;result=null
        scope.launch{
            try{
                val found=withContext(Dispatchers.IO){recognizeLabel(context,uri)}
                result=found;query=found.query.ifBlank{found.barcode}
            }catch(e:CancellationException){throw e}
            catch(_:Exception){error=R.string.photo_read_failed}
            finally{busy=false;file?.delete()}
        }
    }
    val gallery=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->if(uri!=null)load(uri)}
    val camera=rememberLauncherForActivityResult(remember{LabelCamera()}){ok->
        val file=pending?.let(::File);pending=null
        if(file!=null){
            if(ok&&file.length()>0)try{load(FileProvider.getUriForFile(context,context.packageName+".photo",file),file)}
            catch(_:Exception){file.delete();error=R.string.photo_read_failed}
            else{file.delete();if(ok)error=R.string.photo_camera_failed}
        }
    }
    fun capture(){
        if(busy||pending!=null)return
        var file:File?=null
        try{
            val dir=File(context.cacheDir,"photo-plans").apply{mkdirs()}
            val target=File.createTempFile("material-",".jpg",dir);file=target;pending=target.absolutePath
            camera.launch(FileProvider.getUriForFile(context,context.packageName+".photo",target))
        }catch(_:Exception){file?.delete();pending=null;error=R.string.photo_camera_failed}
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->
        if(granted)capture()else error=R.string.photo_camera_permission
    }
    val blocked=busy||pending!=null
    val found=result
    val candidates=remember(found,kind){found?.let{labelCandidates(kind,it)}.orEmpty()}
    AlertDialog(onDismissRequest={if(!blocked)close()},title={Text(stringResource(R.string.material_label_photo))},text={
        Column(Modifier.heightIn(max=if(compactWindow())220.dp else 480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(stringResource(R.string.material_label_note),style=MaterialTheme.typography.bodySmall)
            Button(enabled=!blocked,onClick={
                if(ContextCompat.checkSelfPermission(context,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)capture()
                else try{permission.launch(Manifest.permission.CAMERA)}catch(_:Exception){error=R.string.photo_camera_permission}
            },modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.photo_capture))}
            OutlinedButton(enabled=!blocked,onClick={try{gallery.launch("image/*")}catch(_:Exception){error=R.string.photo_read_failed}},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.photo_gallery))}
            if(blocked)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(error!=0)Text(stringResource(error),color=MaterialTheme.colorScheme.error)
            if(found!=null){
                Text(found.text.ifBlank{found.barcode}.take(1200),style=MaterialTheme.typography.bodySmall)
                if(found.barcode.isNotBlank())Text(found.barcode)
                OutlinedTextField(query,{query=it.take(240)},label={Text(stringResource(R.string.catalog_internet_query))},modifier=Modifier.fillMaxWidth())
                Button(enabled=query.isNotBlank()&&!blocked,onClick={
                    try{
                        val url=Uri.Builder().scheme("https").authority("www.google.com").path("search").appendQueryParameter("q",query.trim()).build()
                        context.startActivity(Intent(Intent.ACTION_VIEW,url))
                    }catch(_:Exception){error=R.string.catalog_import_failed}
                },modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.catalog_internet_search))}
                if(found.volume.isNotBlank()&&(kind==CatalogKind.PAINT||kind==CatalogKind.PRIMER))Text(found.volume+" L")
                if(found.rate.isNotBlank()&&(kind==CatalogKind.PAINT||kind==CatalogKind.PRIMER))Text(found.rate+" m²/L")
                for(v in candidates)FilterChip(selected=selected?.id==v.id,onClick={selected=if(selected?.id==v.id)null else v},label={Text(v.displayName+" "+listOf(v.volume,v.width,v.length).filter{it.isNotBlank()}.joinToString(" "))})
                Text(stringResource(R.string.catalog_confirm_import),style=MaterialTheme.typography.bodySmall)
            }
        }
    },confirmButton={TextButton(enabled=found!=null&&!blocked,onClick={found?.let{accept(it.copy(query=query.trim()),selected)}}){Text(stringResource(R.string.catalog_use_data))}},
        dismissButton={TextButton(enabled=!blocked,onClick=close){Text(stringResource(R.string.cancel))}})
}
