package fi.vladi.renovateit

import android.annotation.SuppressLint
import android.content.Intent
import androidx.activity.compose.LocalActivity
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceError
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebSettings
import android.webkit.PermissionRequest
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import fi.vladi.renovateit.math.*
import kotlinx.coroutines.*
import org.json.JSONTokener
import java.util.UUID

internal class StoreShareReceiver{
    var receive:((String)->Unit)?=null
}
internal val LocalStoreShareReceiver=staticCompositionLocalOf<StoreShareReceiver?>{null}

internal data class SelectedStorePage(val url:String,val title:String="",val html:String="",val photo:String="",val visible:String="",val quantityOne:Boolean=false)

/** Import a single selected public product, never a search result or arbitrary host.
 * Rendered DOM is used only after the user presses Add; no injected JS bridge. */
internal fun selectedProduct(page:SelectedStorePage,kind:CatalogKind,expected:String,currency:String):CatalogMaterial{
    val code=expected.takeIf{MaterialLabelParser.gtin(it)!=null}.orEmpty()
    val retail=runCatching{RetailProductSource.normalize(page.url)}.getOrNull()
    val official=runCatching{OfficialProductSource.normalize(page.url,kind)}.getOrNull()
    var partial:CatalogMaterial?=null
    if(page.html.isNotBlank()){
        if(retail!=null){
            try{
                val v=RetailProductSource.parse(retail,kind,page.html,UUID.randomUUID().toString(),code,page.visible,page.quantityOne)
                if(v.readyForCalculation)return v
                partial=v
            }catch(e:ProductBarcodeMismatch){throw e}
            catch(e:InterruptedException){throw e}
            catch(_:Exception){/* try the public structured product */}
        }
        if(official!=null){
            try{
                val p=OfficialProductSource.parse(official,page.html)
                ProductBarcode.verify(code,p.barcode)
                val v=p.card()
                if(v.readyForCalculation)return v
                partial=partial?:v
            }catch(e:ProductBarcodeMismatch){throw e}
            catch(e:InterruptedException){throw e}
            catch(_:Exception){}
        }
        try{
            val v=RenderedProductSource.parse(page.url,kind,page.html,UUID.randomUUID().toString(),code,currency)
            val prior=partial
            if(prior==null)return v
            if(prior.barcode.isNotBlank()&&v.barcode.isNotBlank()&&!StoreDraft.sameVerifiedCode(prior.barcode,v.barcode))throw ProductBarcodeMismatch()
            if(v.readyForCalculation&&StoreDraft.sameVerifiedCode(prior.barcode,v.barcode))return v.copy(currency=prior.currency)
        }catch(e:ProductBarcodeMismatch){throw e}
        catch(e:InterruptedException){throw e}
        catch(_:Exception){}
        try{
            val v=RetailProductSource.parseRendered(page.url,kind,page.html,UUID.randomUUID().toString(),code,page.visible,currency)
            val prior=partial
            if(prior==null)return v
            if(v.barcode.isNotBlank()&&prior.barcode.isNotBlank()&&!StoreDraft.sameVerifiedCode(v.barcode,prior.barcode))throw ProductBarcodeMismatch()
            if(v.readyForCalculation&&StoreDraft.sameVerifiedCode(v.barcode,prior.barcode))return v.copy(currency=prior.currency)
        }catch(e:ProductBarcodeMismatch){if(partial==null)throw e}
        catch(e:InterruptedException){throw e}
        catch(_:Exception){}
        partial?.let{return it}
    }
    if(retail!=null){
        val (url,html)=fetchHtml(retail){RetailProductSource.redirect(retail,it)}
        return RetailProductSource.parse(url,kind,html,UUID.randomUUID().toString(),code,page.visible,page.quantityOne)
    }
    // Only the existing allowlisted manufacturer fetch may access the network.
    val product=fetchProduct(requireNotNull(official))
    ProductBarcode.verify(code,product.barcode)
    return product.card()
}

/** Ephemeral browsing, no account integration, file access, downloads,
 * JavaScript interface, camera or location permission. HTTPS navigation only. */
@SuppressLint("SetJavaScriptEnabled")
@Composable internal fun StoreBrowser(start:String,close:()->Unit,select:(SelectedStorePage)->Unit){
    val context=LocalContext.current
    val activity=LocalActivity.current
    var web by remember{mutableStateOf<WebView?>(null)}
    var address by rememberSaveable{mutableStateOf(start)}
    var progress by remember{mutableIntStateOf(0)}
    var canBack by remember{mutableStateOf(false)}
    var canForward by remember{mutableStateOf(false)}
    fun syncHistory(view:WebView){canBack=view.canGoBack();canForward=view.canGoForward()}
    fun goBack(){val view=web;if(view?.canGoBack()==true){view.goBack();syncHistory(view)}}
    var failed by remember{mutableStateOf(false)}
    var taking by remember{mutableStateOf(false)}
    var active by remember{mutableStateOf(true)}
    val current by rememberUpdatedState(select)
    fun external(){
        runCatching{
            val intent=Intent(Intent.ACTION_VIEW,Uri.parse(SharedProductLink.normalize(address)))
            if(activity!=null)activity.startActivity(intent)else context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure{failed=true}
    }
    DisposableEffect(Unit){onDispose{active=false;web?.stopLoading();web?.destroy();web=null}}
    Dialog(onDismissRequest={if(!taking)goBack()},properties=DialogProperties(usePlatformDefaultWidth=false,dismissOnBackPress=true,dismissOnClickOutside=false)){
        Surface(Modifier.fillMaxSize()){
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(8.dp)){
                Text(address,style=MaterialTheme.typography.bodySmall,maxLines=2)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    BrowserNavButton("←",stringResource(R.string.back),!taking&&canBack,Modifier.weight(1f),::goBack)
                    BrowserNavButton("→",stringResource(R.string.store_forward),!taking&&canForward,Modifier.weight(1f)){web?.goForward()}
                    BrowserNavButton("↻",stringResource(R.string.store_reload),!taking&&web!=null,Modifier.weight(1f)){web?.reload()}
                    BrowserNavButton("×",stringResource(R.string.store_close_browser),!taking,Modifier.weight(1f),close)
                }
                TextButton(onClick=::external,enabled=!taking,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.store_external_browser))}
                if(progress<100&&!failed)LinearProgressIndicator(Modifier.fillMaxWidth())
                if(failed)Text(stringResource(R.string.store_browser_failed),color=MaterialTheme.colorScheme.error)
                AndroidView(factory={ctx->
                    WebView(ctx).apply{
                        settings.javaScriptEnabled=true
                        settings.domStorageEnabled=true
                        settings.allowFileAccess=false
                        settings.allowContentAccess=false
                        settings.mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        settings.setGeolocationEnabled(false)
                        settings.setSupportMultipleWindows(false)
                        settings.javaScriptCanOpenWindowsAutomatically=false
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this,false)
                        webViewClient=object:WebViewClient(){
                            override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest):Boolean{
                                if(!request.isForMainFrame)return false
                                return runCatching{SharedProductLink.normalize(request.url.toString())}.isFailure
                            }
                            override fun onPageStarted(view:WebView,url:String,favicon:android.graphics.Bitmap?){address=url;failed=false;progress=0;syncHistory(view)}
                            override fun onPageFinished(view:WebView,url:String){address=url;syncHistory(view)}
                            override fun doUpdateVisitedHistory(view:WebView,url:String,isReload:Boolean){address=url;syncHistory(view)}
                            override fun onReceivedError(view:WebView,request:WebResourceRequest,error:WebResourceError){if(request.isForMainFrame)failed=true}
                        }
                        webChromeClient=object:WebChromeClient(){
                            override fun onProgressChanged(view:WebView,newProgress:Int){progress=newProgress;syncHistory(view)}
                            override fun onPermissionRequest(request:PermissionRequest){request.deny()}
                        }
                        web=this
                        loadUrl(address)
                    }
                },modifier=Modifier.weight(1f).fillMaxWidth())
                Text(stringResource(R.string.store_choose_product_note),style=MaterialTheme.typography.bodySmall)
                Button(enabled=!taking&&!failed&&web!=null&&progress==100,onClick={
                    val view=web?:return@Button
                    val rawUrl=view.url.orEmpty()
                    val url=runCatching{SharedProductLink.normalize(rawUrl)}.getOrNull()?:return@Button
                    val title=view.title.orEmpty().take(120)
                    taking=true
                    view.evaluateJavascript("(function(){var d=document;var hs=Array.from(d.querySelectorAll('h1'));var h=hs.slice(0,8).map(function(e){return e.outerHTML;}).join('');var j=Array.from(d.querySelectorAll('script[type=\"application/ld+json\"]')).slice(0,30).map(function(e){return e.outerHTML;}).join('');var photo='';var crop=null;try{var names=hs.map(function(e){return e.textContent.trim().toLowerCase();}).filter(Boolean);var title=names.length&&names.every(function(n){return n===names[0];})?names[0]:'';var urls=[];function add(v){if(typeof v==='string'){try{urls.push(new URL(v,d.baseURI).href);}catch(e){}}else if(Array.isArray(v)){v.slice(0,12).forEach(add);}else if(v&&typeof v==='object'){add(v.contentUrl||v.url);}}function walk(v,depth){if(!v||depth>8)return;if(Array.isArray(v)){v.slice(0,100).forEach(function(x){walk(x,depth+1);});return;}if(typeof v!=='object')return;var t=Array.isArray(v['@type'])?v['@type']:[v['@type']];if(title&&t.some(function(x){return x==='Product'||x==='https://schema.org/Product'||x==='http://schema.org/Product';})&&String(v.name||'').trim().toLowerCase()===title&&(!v.url||new URL(v.url,d.baseURI).href.split('#')[0]===location.href.split('#')[0]))add(v.image);walk(v['@graph'],depth+1);walk(v.mainEntity,depth+1);}Array.from(d.querySelectorAll('script[type=\"application/ld+json\"]')).slice(0,30).forEach(function(e){try{if(e.textContent.length<500000)walk(JSON.parse(e.textContent),0);}catch(x){}});var og=d.querySelector('meta[property=\"og:image\"]');var ot=d.querySelector('meta[property=\"og:type\"]');if(!urls.length&&title&&og&&ot&&ot.content==='product')add(og.content);var imgs=Array.from(d.images);for(var n=0;n<urls.length&&!photo;n++){var im=imgs.find(function(x){return x.complete&&x.naturalWidth>=64&&x.naturalHeight>=64&&(x.currentSrc===urls[n]||x.src===urls[n]);});if(!im)continue;if(!crop){var r=im.getBoundingClientRect();var vw=window.innerWidth,vh=window.innerHeight;if(r.width>=64&&r.height>=64&&r.left>=0&&r.top>=0&&r.right<=vw&&r.bottom<=vh&&(!window.visualViewport||window.visualViewport.scale===1)&&[[r.left+3,r.top+3],[r.right-3,r.top+3],[r.left+3,r.bottom-3],[r.right-3,r.bottom-3],[(r.left+r.right)/2,(r.top+r.bottom)/2]].every(function(p){return d.elementFromPoint(p[0],p[1])===im;}))crop={left:r.left,top:r.top,width:r.width,height:r.height,viewportWidth:vw,viewportHeight:vh};}try{var cv=d.createElement('canvas');var scale=Math.min(1,360/Math.max(im.naturalWidth,im.naturalHeight));cv.width=Math.max(1,Math.round(im.naturalWidth*scale));cv.height=Math.max(1,Math.round(im.naturalHeight*scale));cv.getContext('2d').drawImage(im,0,0,cv.width,cv.height);photo=cv.toDataURL('image/jpeg',0.72);}catch(e){}}}catch(e){}var visible=(d.body?d.body.innerText:'').slice(0,100000);var inputs=Array.from(d.querySelectorAll('input,[role=spinbutton]')).filter(function(e){if(!e.getClientRects().length)return false;var labels=e.labels?Array.from(e.labels).map(function(x){return x.innerText;}).join(' '):'';var marker=[e.name,e.id,e.className,e.getAttribute('aria-label'),e.getAttribute('data-testid'),labels].join(' ').toLowerCase();if(/qty|quantity|maara|määrä/.test(marker))return true;if(e.type!=='number'&&e.getAttribute('role')!=='spinbutton')return false;var q=e.parentElement;for(var i=0;q&&i<3;i++,q=q.parentElement){var t=(q.innerText||'').trim();if(t.length<=250&&/määrä|\\bquantity\\b/i.test(t)&&/m[²2]/i.test(t))return true;}return false;});var one=inputs.length>0&&inputs.every(function(e){var v=e.value||e.getAttribute('aria-valuenow');return v!=null&&String(v).trim()!==''&&Number(v)===1;});var rows=Array.from(d.querySelectorAll('tr,dl,table')).slice(0,250).map(function(e){return e.outerHTML;}).join('');return JSON.stringify({html:h.slice(0,40000)+j.slice(0,500000)+rows.slice(0,500000)+d.documentElement.outerHTML.slice(0,900000),photo:photo,crop:crop,visible:visible,quantityOne:one});})()"){raw->
                        if(active){
                            taking=false
                            if(view.url==rawUrl){
                                val snapshot=runCatching{org.json.JSONObject(JSONTokener(raw).nextValue() as String)}.getOrNull()
                                val html=snapshot?.optString("html").orEmpty().take(2_000_000)
                                val photo=browserProductPhoto(snapshot?.optString("photo").orEmpty()).ifBlank{visibleProductPhoto(view,snapshot?.optJSONObject("crop"))}
                                current(SelectedStorePage(url,title,html,photo,snapshot?.optString("visible").orEmpty().take(100000),snapshot?.optBoolean("quantityOne")==true))
                            }else failed=true
                        }
                    }
                },modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.store_add_selected))}
            }
        }
    }
}

@Composable private fun BrowserNavButton(symbol:String,label:String,enabled:Boolean,modifier:Modifier,onClick:()->Unit){
    OutlinedButton(onClick=onClick,enabled=enabled,modifier=modifier.semantics{contentDescription=label},contentPadding=PaddingValues(0.dp)){
        Text(symbol,style=MaterialTheme.typography.headlineSmall)
    }
}

/** A store selection is not a saved product. Require an explicit review, then
 * the ordinary editable catalog form. Failed extraction cannot invent specs. */
@Composable internal fun StorePageReview(page:SelectedStorePage,kinds:Set<CatalogKind>,expectedBarcode:String="",close:()->Unit,accept:(CatalogMaterial)->Unit){
    var kind by rememberSaveable(page.url){mutableStateOf(kinds.singleOrNull()?.name.orEmpty())}
    var product by remember{mutableStateOf<CatalogMaterial?>(null)}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableIntStateOf(0)}
    val defaultCurrency=LocalProjectMarket.current.currency
    val fallbackName=stringResource(kindLabel(kind.takeIf{it.isNotBlank()}?.let(CatalogKind::valueOf)?:kinds.first()))
    LaunchedEffect(kind,page.url,expectedBarcode){
        product=null;error=0
        if(kind.isNotBlank()){
            busy=true
            try{product=runInterruptible(Dispatchers.IO){
                val k=CatalogKind.valueOf(kind)
                val v=selectedProduct(page,k,expectedBarcode,defaultCurrency)
                val photo=page.photo.ifBlank{storeImage(page.url,page.html,k,v.barcode)}
                v.copy(photo=photo)
            }}
            catch(e:CancellationException){throw e}
            catch(_:ProductBarcodeMismatch){error=R.string.catalog_gtin_unconfirmed}
            catch(_:Exception){error=R.string.store_product_not_found}
            finally{busy=false}
        }
    }
    AlertDialog(onDismissRequest=close,title={Text(stringResource(R.string.store_add_selected))},text={
        Column(Modifier.heightIn(max=if(compactWindow())220.dp else 460.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(page.url,style=MaterialTheme.typography.bodySmall)
            if(kind.isBlank())for(k in kinds)OutlinedButton(onClick={kind=k.name},modifier=Modifier.fillMaxWidth()){Text(stringResource(kindLabel(k)))}
            if(kinds.size>1&&kind.isNotBlank())TextButton(enabled=!busy,onClick={product=null;error=0;kind=""}){Text(stringResource(kindLabel(CatalogKind.valueOf(kind)))+" · "+stringResource(R.string.edit_plan))}
            if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(error!=0)Text(stringResource(error),color=MaterialTheme.colorScheme.error)
            product?.let{v->
                CatalogPhoto(v.photo)
                Text(v.displayName,style=MaterialTheme.typography.titleLarge)
                if(v.barcode.isNotBlank())Text(v.barcode)
                if(v.width.isNotBlank()&&v.length.isNotBlank())Text(v.width+" × "+v.length+" mm")
                if(v.pack.isNotBlank())Text(stringResource(if(v.kind==CatalogKind.WATERPROOFING)R.string.shop_package_size else R.string.tile_per_pack)+": "+v.pack+" "+v.wetUnit)
                if(v.volume.isNotBlank())Text(v.volume+" L")
                if(v.rate.isNotBlank())Text(v.rate+" "+if(v.wetUnit.isBlank())"m²/L" else v.wetUnit+"/m²")
                if(!v.readyForCalculation)Text(stringResource(R.string.catalog_incomplete),color=MaterialTheme.colorScheme.error)
                Text(stringResource(R.string.catalog_confirm_import),style=MaterialTheme.typography.bodySmall)
            }
            if(!busy&&kind.isNotBlank()&&product==null)OutlinedButton(onClick={
                // Keep only user-selected provenance. No unverified GTIN or measurements.
                accept(CatalogMaterial(UUID.randomUUID().toString(),CatalogKind.valueOf(kind),page.title.trim().take(120).ifBlank{fallbackName},sourceUrl=page.url,photo=if(error==R.string.catalog_gtin_unconfirmed)"" else page.photo,currency=defaultCurrency,repeat=if(kind==CatalogKind.WALLPAPER.name)"" else "0",offset=if(kind==CatalogKind.WALLPAPER.name)"" else "0"))
            },modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.store_manual_entry))}
        }
    },confirmButton={TextButton(enabled=product?.kind?.name==kind&&!busy,onClick={product?.takeIf{it.kind.name==kind}?.let(accept)}){Text(stringResource(R.string.catalog_use_data))}},
        dismissButton={TextButton(onClick=close){Text(stringResource(R.string.cancel))}})
}

/** Android share opens a review without navigating away from an existing editor. */
@Composable internal fun SharedMaterialImport(url:String,repo:fi.vladi.renovateit.settings.SettingsRepository,close:()->Unit){
    val scope=rememberCoroutineScope()
    var raw by rememberSaveable(url){mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf(false)}
    if(raw.isBlank()){
        StorePageReview(SelectedStorePage(url),CatalogKind.entries.toSet(),close=close){v->raw=CatalogCodec.encode(listOf(v))}
    }else{
        val draft=remember(raw){CatalogCodec.decode(raw).single()}
        CatalogEdit(draft,"",setOf(draft.kind),busy,error,close,null){v->
            busy=true;error=false
            scope.launch{try{repo.saveMaterial(v);close()}catch(e:CancellationException){throw e}catch(_:Exception){error=true}finally{busy=false}}
        }
    }
}
