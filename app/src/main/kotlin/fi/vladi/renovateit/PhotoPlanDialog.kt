package fi.vladi.renovateit

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.content.FileProvider
import java.io.File
import android.net.Uri
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.math.DecimalInput
import fi.vladi.renovateit.settings.UnitSystem
import kotlinx.coroutines.*
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.roundToInt

private data class PhotoFit(val x:Float,val y:Float,val w:Float,val h:Float){
    fun toPoint(p:Offset):ImagePoint?{
        if(w<=0f||h<=0f||p.x<x||p.y<y||p.x>x+w||p.y>y+h)return null
        return ImagePoint(((p.x-x)/w).toDouble().coerceIn(0.0,1.0),((p.y-y)/h).toDouble().coerceIn(0.0,1.0))
    }
    fun toOffset(p:ImagePoint)=Offset(x+p.x.toFloat()*w,y+p.y.toFloat()*h)
}
private fun fit(w:Float,h:Float,b:Bitmap):PhotoFit{
    val scale=minOf(w/b.width,h/b.height)
    val iw=b.width*scale;val ih=b.height*scale
    return PhotoFit((w-iw)/2,(h-ih)/2,iw,ih)
}
@Composable internal fun PhotoPlanDialog(units:UnitSystem,replacing:Boolean,close:()->Unit,autoCapture:Boolean=false,onAutoCapture:()->Unit={},accept:(RoomPlan)->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var bitmap by remember{mutableStateOf<Bitmap?>(null)}
    var reference by remember{mutableStateOf<List<ImagePoint>>(emptyList())}
    var outline by remember{mutableStateOf<List<ImagePoint>>(emptyList())}
    var mode by remember{mutableStateOf(0)}
    var length by remember{mutableStateOf("")}
    var depth by remember{mutableStateOf("")}
    var perspective by remember{mutableStateOf(false)}
    val requiredPoints=if(perspective)4 else 2
    var pendingFile by rememberSaveable{mutableStateOf<String?>(null)}
    var height by remember{mutableStateOf(if(units==UnitSystem.METRIC)"2500" else "98.4252")}
    var failed by remember{mutableStateOf(false)}
    var loading by remember{mutableStateOf(false)}
    fun replace(b:Bitmap){bitmap=b;reference=emptyList();outline=emptyList();mode=0;failed=false}
    fun load(uri:Uri,cleanup:File?=null){
        run {
            loading=true;failed=false
            scope.launch{
                try{
                    val b=withContext(Dispatchers.IO){
                        val resolver=context.contentResolver
                        if(Build.VERSION.SDK_INT>=28){
                            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver,uri)){decoder,info,_->
                                val s=maxOf(info.size.width,info.size.height)
                                val scale=(2048.0/s).coerceAtMost(1.0)
                                decoder.setTargetSize((info.size.width*scale).roundToInt().coerceAtLeast(1),(info.size.height*scale).roundToInt().coerceAtLeast(1))
                                decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
                            }
                        }else{
                            val options=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                            resolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,options)}
                            require(options.outWidth>0&&options.outHeight>0)
                            var sample=1
                            while(maxOf(options.outWidth,options.outHeight)/sample>2048)sample*=2
                            options.inJustDecodeBounds=false;options.inSampleSize=sample
                            requireNotNull(resolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,options)})
                        }
                    }
                    replace(b)
                }catch(e:CancellationException){throw e}catch(_:Exception){failed=true}finally{loading=false;cleanup?.delete()}
            }
        }
    }
    val gallery=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->if(uri!=null)load(uri)}
    val camera=rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()){ok->
        val file=pendingFile?.let(::File);pendingFile=null
        if(file!=null){if(ok)load(FileProvider.getUriForFile(context,context.packageName+".photo",file),file)else file.delete()}
    }
    fun capture(){
        var file:File?=null
        try{
            val dir=File(context.cacheDir,"photo-plans").apply{mkdirs()}
            val target=File.createTempFile("capture-",".jpg",dir);file=target;pendingFile=target.absolutePath
            camera.launch(FileProvider.getUriForFile(context,context.packageName+".photo",target))
        }catch(_:Exception){file?.delete();pendingFile=null;failed=true}
    }
    LaunchedEffect(autoCapture){if(autoCapture){onAutoCapture();capture()}}
    fun physical(s:String)=DecimalInput.parse(s).multiply(BigDecimal.valueOf(if(units==UnitSystem.METRIC)1000L else 25400L)).setScale(0,RoundingMode.HALF_UP).longValueExact()
    val b=bitmap
    val measure=if(units==UnitSystem.METRIC)"mm" else "in"
    AlertDialog(onDismissRequest={if(!loading)close()},title={Text(stringResource(R.string.photo_plan))},text={
        Column(Modifier.heightIn(max=if(compactWindow())220.dp else 520.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                FilterChip(selected=!perspective,onClick={perspective=false;reference=emptyList();mode=0},label={Text(stringResource(R.string.photo_flat_mode))})
                FilterChip(selected=perspective,onClick={perspective=true;reference=emptyList();mode=0},label={Text(stringResource(R.string.photo_perspective_mode))})
            }
            Text(stringResource(if(perspective)R.string.photo_perspective_note else R.string.photo_flat_note))
            if(replacing)Text(stringResource(R.string.photo_replace_note),color=MaterialTheme.colorScheme.error)
            Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                TextButton(enabled=!loading,onClick={try{capture()}catch(_:Exception){failed=true}}){Text(stringResource(R.string.photo_capture))}
                TextButton(enabled=!loading,onClick={try{gallery.launch("image/*")}catch(_:Exception){failed=true}}){Text(stringResource(R.string.photo_gallery))}
            }
            if(loading)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(failed)Text(stringResource(R.string.invalid_plan),color=MaterialTheme.colorScheme.error)
            if(b!=null){
                Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    FilterChip(selected=mode==0,onClick={mode=0},label={Text(stringResource(R.string.photo_reference))})
                    FilterChip(selected=mode==1,onClick={mode=1},label={Text(stringResource(R.string.photo_outline))})
                }
                Text(stringResource(if(mode==0){if(perspective)R.string.photo_rectangle_note else R.string.photo_reference_note}else R.string.photo_outline_note))
                val image=remember(b){b.asImageBitmap()}
                Canvas(Modifier.fillMaxWidth().height(220.dp).pointerInput(b,mode,perspective){
                    detectTapGestures{tap->
                        fit(size.width.toFloat(),size.height.toFloat(),b).toPoint(tap)?.let{p->
                            if(mode==0){reference=if(reference.size==requiredPoints)listOf(p) else reference+p}
                            else if(outline.size<128)outline=outline+p
                            failed=false
                        }
                    }
                }){
                    val f=fit(size.width,size.height,b)
                    drawImage(image,dstOffset=IntOffset(f.x.roundToInt(),f.y.roundToInt()),dstSize=IntSize(f.w.roundToInt().coerceAtLeast(1),f.h.roundToInt().coerceAtLeast(1)))
                    reference.zipWithNext().forEach{(a,z)->drawLine(Color.Yellow,f.toOffset(a),f.toOffset(z),3.dp.toPx())}
                    if(perspective&&reference.size==4)drawLine(Color.Yellow,f.toOffset(reference.last()),f.toOffset(reference.first()),3.dp.toPx())
                    reference.forEach{drawCircle(Color.Yellow,5.dp.toPx(),f.toOffset(it))}
                    outline.zipWithNext().forEach{(a,z)->drawLine(Color.Cyan,f.toOffset(a),f.toOffset(z),3.dp.toPx())}
                    if(outline.size>=3)drawLine(Color.Cyan,f.toOffset(outline.last()),f.toOffset(outline.first()),2.dp.toPx())
                    outline.forEach{drawCircle(Color.Cyan,4.dp.toPx(),f.toOffset(it))}
                }
                Row{
                    TextButton(onClick={if(mode==0)reference=reference.dropLast(1)else outline=outline.dropLast(1)}){Text(stringResource(R.string.undo))}
                    TextButton(onClick={if(mode==0)reference=emptyList()else outline=emptyList()}){Text(stringResource(R.string.photo_clear))}
                }
                OutlinedTextField(length,{length=it},label={Text(stringResource(R.string.photo_known_length)+" ("+measure+")")},singleLine=true)
                if(perspective)OutlinedTextField(depth,{depth=it},label={Text(stringResource(R.string.photo_known_depth)+" ("+measure+")")},singleLine=true)
                OutlinedTextField(height,{height=it},label={Text(stringResource(R.string.wall_height)+" ("+measure+")")},singleLine=true)
            }
        }
    },confirmButton={TextButton(enabled=!loading&&b!=null&&reference.size==requiredPoints&&outline.size>=3,onClick={
        try{val image=requireNotNull(b);val model=if(perspective)PhotoPlanGeometry.perspective(outline,reference,physical(length),physical(depth),physical(height))else PhotoPlanGeometry.trace(outline,reference[0],reference[1],physical(length),physical(height),image.width.toDouble()/image.height);accept(model)}catch(_:Exception){failed=true}
    }){Text(stringResource(R.string.edit_plan))}},dismissButton={TextButton(enabled=!loading,onClick=close){Text(stringResource(R.string.cancel))}})
}
