package fi.vladi.renovateit

import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.webkit.WebView
import android.view.Window
import android.view.PixelCopy
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import fi.vladi.renovateit.math.*
import java.net.URI
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import java.io.ByteArrayOutputStream

/** No arbitrary URL fetch: only a public image on the exact approved site or
 * its subdomain. No cookies, credentials, redirects or unbounded downloads. */
internal fun storeImage(pageUrl:String,html:String,kind:CatalogKind,barcode:String):String{
    val host=URI(pageUrl).host?.removePrefix("www.")?:return ""
    val approved=runCatching{RetailProductSource.normalize(pageUrl)}.isSuccess||
        runCatching{OfficialProductSource.normalize(pageUrl,kind)}.isSuccess
    if(!approved)return ""
    val structured=runCatching{RenderedProductSource.imageUrls(pageUrl,html,barcode)}.getOrDefault(emptyList())
    val hints=if(barcode.isBlank()||structured.isNotEmpty())runCatching{Regex("""<img data-renovate-product-image="1" src="([^"]{1,2048})">""").findAll(html).take(6).mapNotNull{m->runCatching{SharedProductLink.normalize(URI(pageUrl).resolve(m.groupValues[1].replace("&amp;","&")).toString())}.getOrNull()}.toList()}.getOrDefault(emptyList())else emptyList()
    val urls=(structured+hints).distinct()
    for(url in urls.take(2)){
        if(Thread.currentThread().isInterrupted)throw InterruptedException()
        val imageHost=URI(url).host.orEmpty().removePrefix("www.")
        if(imageHost!=host&&!imageHost.endsWith("."+host))continue
        try{
            val conn=URL(url).openConnection() as HttpsURLConnection
            conn.instanceFollowRedirects=false
            conn.connectTimeout=5000;conn.readTimeout=5000
            conn.setRequestProperty("Accept","image/jpeg,image/png,image/webp")
            try{
                require(conn.responseCode==200)
                require(conn.contentType.orEmpty().substringBefore(';').lowercase() in setOf("image/jpeg","image/png","image/webp"))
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
                val bytes=out.toByteArray()
                val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
                require(bounds.outWidth in 64..12000&&bounds.outHeight in 64..12000)
                var sample=1
                while(maxOf(bounds.outWidth,bounds.outHeight)/sample>720)sample*=2
                val bmp=requireNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply{inSampleSize=sample}))
                try{return thumbnail(bmp)}finally{bmp.recycle()}
            }finally{conn.disconnect()}
        }catch(e:InterruptedException){throw e}
        catch(_:Exception){}
    }
    return ""
}

/** Re-encode browser-provided JPEG data; never save raw arbitrary data or SVG. */
internal fun browserProductPhoto(data:String):String{
    if(!data.startsWith("data:image/jpeg;base64,")||data.length>160000)return ""
    return runCatching{
        val bytes=android.util.Base64.decode(data.substringAfter(','),android.util.Base64.DEFAULT)
        val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
        require(opts.outWidth in 64..360&&opts.outHeight in 64..360)
        val bmp=requireNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size))
        try{thumbnail(bmp)}finally{bmp.recycle()}
    }.getOrDefault("")
}

/** Local fallback for CDN images which cannot be read through a web canvas.
 * Draw only the bounded visible image rectangle, not the whole web page. */
internal fun visibleProductPhoto(view:WebView,rect:JSONObject?):String{
    if(rect==null||view.width<=0||view.height<=0)return ""
    return runCatching{
        val vw=rect.getDouble("viewportWidth");val vh=rect.getDouble("viewportHeight")
        val x=rect.getDouble("left");val y=rect.getDouble("top")
        val w=rect.getDouble("width");val h=rect.getDouble("height")
        require(listOf(vw,vh,x,y,w,h).all{it.isFinite()})
        require(vw>0&&vh>0&&w>=64&&h>=64&&x>=0&&y>=0&&x+w<=vw&&y+h<=vh)
        val scale=view.width/vw
        require(scale>0&&x*scale+w*scale<=view.width+1&&y*scale+h*scale<=view.height+1)
        val factor=minOf(1.0,360.0/maxOf(w*scale,h*scale))
        val out=Bitmap.createBitmap((w*scale*factor).toInt().coerceIn(1,360),(h*scale*factor).toInt().coerceIn(1,360),Bitmap.Config.ARGB_8888)
        try{
            val canvas=Canvas(out);canvas.drawColor(Color.WHITE)
            canvas.scale(factor.toFloat(),factor.toFloat())
            canvas.translate((-x*scale).toFloat(),(-y*scale).toFloat())
            view.draw(canvas)
            thumbnail(out)
        }finally{out.recycle()}
    }.getOrDefault("")
}


internal fun copyVisibleProductPhoto(view:WebView,window:Window?,rect:JSONObject?,done:(String)->Unit){
    if(window==null||rect==null){done(visibleProductPhoto(view,rect));return}
    val prepared=runCatching{
        val vw=rect.getDouble("viewportWidth")
        val vh=rect.getDouble("viewportHeight")
        val x=rect.getDouble("left");val y=rect.getDouble("top")
        val w=rect.getDouble("width");val h=rect.getDouble("height")
        require(listOf(vw,vh,x,y,w,h).all{it.isFinite()})
        require(vw>0&&vh>0&&w>=64&&h>=64&&x>=0&&y>=0&&x+w<=vw&&y+h<=vh)
        val scale=view.width/vw
        require(scale>0&&y*scale+h*scale<=view.height+1)
        val loc=IntArray(2);view.getLocationInWindow(loc)
        val bounds=Rect(loc[0]+(x*scale).toInt(),loc[1]+(y*scale).toInt(),loc[0]+((x+w)*scale).toInt(),loc[1]+((y+h)*scale).toInt())
        require(bounds.width()>0&&bounds.height()>0)
        val factor=minOf(1.0,360.0/maxOf(bounds.width(),bounds.height()))
        bounds to Bitmap.createBitmap((bounds.width()*factor).toInt().coerceAtLeast(1),(bounds.height()*factor).toInt().coerceAtLeast(1),Bitmap.Config.ARGB_8888)
    }.getOrNull()
    if(prepared==null){done("");return}
    val (bounds,bitmap)=prepared
    try{
        PixelCopy.request(window,bounds,bitmap,{status->
            val result=try{if(status==PixelCopy.SUCCESS)runCatching{thumbnail(bitmap)}.getOrDefault("")else ""}finally{bitmap.recycle()}
            done(result.ifBlank{visibleProductPhoto(view,rect)})
        },Handler(Looper.getMainLooper()))
    }catch(_:Exception){bitmap.recycle();done(visibleProductPhoto(view,rect))}
}
