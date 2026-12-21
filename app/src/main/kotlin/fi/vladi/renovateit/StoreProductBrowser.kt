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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import android.view.MotionEvent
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
internal fun selectedProduct(page:SelectedStorePage,kind:CatalogKind,expected:String,currency:String,allowRefetch:Boolean=true):CatalogMaterial{
    val code=expected.takeIf{MaterialLabelParser.gtin(it)!=null}.orEmpty()
    val retail=runCatching{RetailProductSource.normalize(page.url)}.getOrNull()
    val official=runCatching{OfficialProductSource.normalize(page.url,kind)}.getOrNull()
    var partial:CatalogMaterial?=null
    val sources=mutableListOf<CatalogMaterial>()
    val conflicts=mutableSetOf<String>()
    fun rememberSource(v:CatalogMaterial){
        val first=sources.firstOrNull()
        if(first==null)sources.add(v)
        else sources.add(v.copy(sourceUrl=first.sourceUrl))
    }
    val dimensioned=kind in setOf(CatalogKind.PARQUET,CatalogKind.LAMINATE,CatalogKind.VINYL,CatalogKind.TILE,CatalogKind.WALLPAPER)
    if(page.html.isNotBlank()){
        if(retail!=null){
            try{
                val v=RetailProductSource.parse(retail,kind,page.html,UUID.randomUUID().toString(),code,page.visible,page.quantityOne)
                if(v.readyForCalculation&&!dimensioned)return v
                partial=v
                if(dimensioned)rememberSource(v)
            }catch(e:ProductBarcodeMismatch){throw e}
            catch(e:InterruptedException){throw e}
            catch(_:Exception){/* try the public structured product */}
        }
        if(official!=null){
            try{
                val p=OfficialProductSource.parse(official,page.html)
                ProductBarcode.verify(code,p.barcode)
                val v=p.card()
                if(v.readyForCalculation&&!dimensioned)return v
                if(partial==null&&dimensioned)rememberSource(v)
                partial=partial?:v
            }catch(e:ProductBarcodeMismatch){throw e}
            catch(e:InterruptedException){throw e}
            catch(_:Exception){}
        }
        try{
            val v=RenderedProductSource.parse(page.url,kind,page.html,UUID.randomUUID().toString(),code,currency)
            val prior=partial
            if(prior==null){if(v.readyForCalculation&&!dimensioned)return v;partial=v}
            if(prior!=null&&prior.barcode.isNotBlank()&&v.barcode.isNotBlank()&&!StoreDraft.sameVerifiedCode(prior.barcode,v.barcode))throw ProductBarcodeMismatch()
            if(dimensioned&&(prior==null||StoreDraft.sameVerifiedCode(prior.barcode,v.barcode)||MaterialLabelParser.normalized(prior.name)==MaterialLabelParser.normalized(v.name)))rememberSource(v)
            if(prior!=null&&StoreDraft.sameVerifiedCode(prior.barcode,v.barcode)&&!dimensioned&&v.readyForCalculation)partial=v.copy(currency=prior.currency)
        }catch(e:ProductBarcodeMismatch){throw e}
        catch(e:InterruptedException){throw e}
        catch(_:Exception){}
        try{
            val v=RetailProductSource.parseRendered(page.url,kind,page.html,UUID.randomUUID().toString(),code,page.visible,currency)
            val prior=partial
            if(prior==null){if(v.readyForCalculation&&!dimensioned)return v;partial=v}
            if(prior!=null&&v.barcode.isNotBlank()&&prior.barcode.isNotBlank()&&!StoreDraft.sameVerifiedCode(v.barcode,prior.barcode))throw ProductBarcodeMismatch()
            if(dimensioned&&(prior==null||StoreDraft.sameVerifiedCode(prior.barcode,v.barcode)||MaterialLabelParser.normalized(prior.name)==MaterialLabelParser.normalized(v.name)))rememberSource(v)
            if(prior!=null&&StoreDraft.sameVerifiedCode(v.barcode,prior.barcode)&&!dimensioned&&v.readyForCalculation)return v.copy(currency=prior.currency)
        }catch(e:ProductBarcodeMismatch){throw e}
        catch(e:InterruptedException){throw e}
        catch(_:Exception){}
        if(code.isBlank()||partial?.let{StoreDraft.sameVerifiedCode(it.barcode,code)}==true){
            try{
                val v=SelectedProductSpecs.read(page.url,kind,page.html,page.visible,currency=currency,quantityOne=page.quantityOne,conflicts=conflicts)
                val old=partial
                if(old==null)return v
                if(MaterialLabelParser.normalized(old.name).startsWith(MaterialLabelParser.normalized(v.name))){
                    rememberSource(v)
                }
            }catch(e:InterruptedException){throw e}
            catch(_:Exception){}
        }
        if(dimensioned&&sources.isNotEmpty())return StoreSpecMerge.combineAll(sources,conflicts)
        partial?.let{return it}
    }
    check(allowRefetch) { "No confirmed product information on the selected page" }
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
@SuppressLint("SetJavaScriptEnabled","ClickableViewAccessibility")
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
    var chosenPhoto by rememberSaveable{mutableStateOf("")}
    var chosenPhotoUrl by rememberSaveable{mutableStateOf("")}
    var photoFailed by remember{mutableStateOf(false)}
    val current by rememberUpdatedState(select)
    fun external(){
        runCatching{
            val intent=Intent(Intent.ACTION_VIEW,Uri.parse(SharedProductLink.normalize(address)))
            if(activity!=null)activity.startActivity(intent)else context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure{failed=true}
    }
    DisposableEffect(Unit){onDispose{active=false;web?.stopLoading();web?.destroy();web=null}}
    Dialog(onDismissRequest={if(!taking)goBack()},properties=DialogProperties(usePlatformDefaultWidth=false,dismissOnBackPress=true,dismissOnClickOutside=false)){
        val dialogWindow=(LocalView.current.parent as? DialogWindowProvider)?.window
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
                        var touchX=0f;var touchY=0f
                        setOnTouchListener{_,event->
                            if(event.actionMasked==MotionEvent.ACTION_DOWN){touchX=event.x;touchY=event.y}
                            false
                        }
                        setOnLongClickListener{
                            val hit=hitTestResult
                            if(taking||width<=0||hit.type !in setOf(WebView.HitTestResult.IMAGE_TYPE,WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE))false
                            else{
                                val source=url.orEmpty()
                                taking=true;photoFailed=false
                                val x=touchX/width
                                val y=touchY/width
                                evaluateJavascript("(function(){try{var e=document.elementFromPoint("+x+"*innerWidth,"+y+"*innerWidth);var im=e&&e.closest('img');if(!im||!im.complete||im.naturalWidth<64||im.naturalHeight<64)return '';var r=im.getBoundingClientRect();var crop=null;var l=Math.max(0,r.left),t=Math.max(0,r.top),rr=Math.min(innerWidth,r.right),bb=Math.min(innerHeight,r.bottom);if(rr-l>=64&&bb-t>=64)crop={left:l,top:t,width:rr-l,height:bb-t,viewportWidth:innerWidth,viewportHeight:innerHeight};var photo='';try{var c=document.createElement('canvas'),s=Math.min(1,320/Math.max(im.naturalWidth,im.naturalHeight));c.width=Math.round(im.naturalWidth*s);c.height=Math.round(im.naturalHeight*s);c.getContext('2d').drawImage(im,0,0,c.width,c.height);photo=c.toDataURL('image/jpeg',0.6);}catch(e){}return JSON.stringify({photo:photo,crop:crop});}catch(e){return '';}})()"){raw->
                                    if(active&&url==source){
                                        val obj=runCatching{org.json.JSONObject(JSONTokener(raw).nextValue() as String)}.getOrNull()
                                        fun finish(value:String){if(active&&url==source){taking=false;photoFailed=value.isBlank();if(value.isNotBlank()){chosenPhoto=value;chosenPhotoUrl=source}}}
                                        val direct=browserProductPhoto(obj?.optString("photo").orEmpty())
                                        if(direct.isNotBlank())finish(direct)else copyVisibleProductPhoto(this,dialogWindow,obj?.optJSONObject("crop"),::finish)
                                    }else if(active)taking=false
                                }
                                true
                            }
                        }
                        web=this
                        loadUrl(address)
                    }
                },modifier=Modifier.weight(1f).fillMaxWidth())
                if(chosenPhoto.isNotBlank()&&chosenPhotoUrl==address)Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){CatalogPhoto(chosenPhoto);TextButton(onClick={chosenPhoto="";chosenPhotoUrl=""}){Text(stringResource(R.string.delete)+" · "+stringResource(R.string.catalog_photo))}}
                if(photoFailed)Text(stringResource(R.string.photo_read_failed),color=MaterialTheme.colorScheme.error)
                Text(stringResource(R.string.store_image_hold),style=MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.store_choose_product_note),style=MaterialTheme.typography.bodySmall)
                Button(enabled=!taking&&!failed&&web!=null&&progress==100,onClick={
                    val view=web?:return@Button
                    val rawUrl=view.url.orEmpty()
                    val url=runCatching{SharedProductLink.normalize(rawUrl)}.getOrNull()?:return@Button
                    val title=view.title.orEmpty().take(120)
                    taking=true
                    view.evaluateJavascript("(function(){try{var d=document;var esc=function(s){return String(s||'').replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;');};var hs=Array.from(d.querySelectorAll('h1')).slice(0,8);var h=hs.map(function(e){return '<h1>'+esc(e.innerText||e.textContent)+'</h1>';}).join('');var j='';Array.from(d.querySelectorAll('script[type=\"application/ld+json\"]')).slice(0,30).forEach(function(e){var t=e.textContent||'';if(t.length<55000&&j.length+t.length<75000)j+='<script type=\"application/ld+json\">'+t+'</script>';});var rows='';Array.from(d.querySelectorAll('tr,dt')).concat(Array.from(d.querySelectorAll('li,p,div,span,[itemprop]'))).slice(0,20000).forEach(function(e){if(rows.length>52000||e.closest('header,footer,nav,[class*=recommendation],[class*=related-products],[class*=upsell],[class*=crosssell]'))return;var t=(e.innerText||e.textContent||'').trim();if(t.length>200||!t)return;if(e.tagName==='TR'){var c=Array.from(e.children);if(c.length===2)rows+='<tr><th>'+esc(c[0].textContent)+'</th><td>'+esc(c[1].textContent)+'</td></tr>';}else if(e.tagName==='DT'&&e.nextElementSibling&&e.nextElementSibling.tagName==='DD'){rows+='<tr><th>'+esc(t)+'</th><td>'+esc(e.nextElementSibling.textContent)+'</td></tr>';}else if(e.children.length===0&&t.length<90&&e.nextElementSibling){var v=(e.nextElementSibling.innerText||'').trim();if(v&&v.length<150)rows+='<tr><th>'+esc(t)+'</th><td>'+esc(v)+'</td></tr>';}if(t.indexOf(':')>0&&e.children.length===0)rows+='<p>'+esc(t)+'</p>';});var visible=(d.body?d.body.innerText:'').slice(0,36000);var urls=[];var title=hs.length?hs[0].textContent.trim().toLowerCase():'';function add(v){if(typeof v==='string'){try{urls.push(new URL(v,d.baseURI).href);}catch(e){}}else if(Array.isArray(v)){v.slice(0,12).forEach(add);}else if(v&&typeof v==='object'){add(v.contentUrl||v.url);}}function walk(v,depth){if(!v||depth>8)return;if(Array.isArray(v)){v.slice(0,100).forEach(function(x){walk(x,depth+1);});return;}if(typeof v!=='object')return;var t=Array.isArray(v['@type'])?v['@type']:[v['@type']];if(t.some(function(x){return x==='Product'||String(x).endsWith('/Product');})&&title&&String(v.name||'').trim().toLowerCase()===title)add(v.image);walk(v['@graph'],depth+1);walk(v.mainEntity,depth+1);}Array.from(d.querySelectorAll('script[type=\"application/ld+json\"]')).slice(0,30).forEach(function(e){try{if(e.textContent.length<200000)walk(JSON.parse(e.textContent),0);}catch(x){}});var meta='';var graph={};Array.from(d.querySelectorAll('meta[property]')).slice(0,200).forEach(function(e){var k=e.getAttribute('property');if(['og:type','og:url','og:title','og:image','og:image:secure_url'].indexOf(k)<0)return;var v=(e.content||'').trim();if(!v||v.length>2048)return;graph[k]=graph[k]||[];if(graph[k].indexOf(v)<0&&graph[k].length<6)graph[k].push(v);});Object.keys(graph).forEach(function(k){graph[k].forEach(function(v){meta+='<meta property=\"'+k+'\" content=\"'+esc(v).replace(/\"/g,'&quot;')+'\">';});});try{if((graph['og:type']||[]).length===1&&graph['og:type'][0]==='product'&&(graph['og:url']||[]).length===1&&(graph['og:title']||[]).length===1&&graph['og:title'][0].toLowerCase()===title&&new URL(graph['og:url'][0],d.baseURI).href.split('#')[0]===location.href.split('#')[0]){(graph['og:image']||[]).concat(graph['og:image:secure_url']||[]).forEach(add);}}catch(e){}var allImgs=Array.from(d.images).filter(function(x){return !x.closest('header,footer,nav,[class*=recommendation],[class*=related-products]');});var imgs=allImgs.filter(function(x){return x.complete&&x.naturalWidth>=100&&x.naturalHeight>=100;});function imageLink(x){var lazy=x.getAttribute('data-src')||x.getAttribute('data-original')||x.getAttribute('data-lazy-src');var raw=x.complete&&x.naturalWidth>=100&&x.naturalHeight>=100?x.currentSrc||x.src:lazy||x.currentSrc||x.src;try{return new URL(raw,d.baseURI).href;}catch(e){return '';}}var matches=allImgs.filter(function(x){return urls.includes(imageLink(x))||urls.includes(x.src);});if(!matches.length&&title)matches=allImgs.filter(function(x){var alt=(x.alt||'').trim().toLowerCase();return alt.length>5&&(alt===title||alt.includes(title)||title.includes(alt));});if(!matches.length){var gallery=imgs.filter(function(x){return !!x.closest('[class*=\"product-gallery\"],[class*=\"product-image\"],[class*=\"product.media\"],[class*=\"product-media\"],[data-gallery-role]');});if(gallery.length===1)matches=gallery;}var hints=matches.slice(0,6).map(function(im){return '<img data-renovate-product-image=\"1\" src=\"'+esc(imageLink(im)).replace(/\"/g,'&quot;')+'\">';}).join('');var photo='',crop=null;for(var n=0;n<matches.length&&!photo;n++){var im=matches[n];if(!im.complete||im.naturalWidth<64||im.naturalHeight<64)continue;var r=im.getBoundingClientRect();var vw=window.innerWidth,vh=window.innerHeight;if(!crop&&r.width>=64&&r.height>=64&&r.left>=0&&r.top>=0&&r.right<=vw&&r.bottom<=vh&&d.elementFromPoint((r.left+r.right)/2,(r.top+r.bottom)/2)===im)crop={left:r.left,top:r.top,width:r.width,height:r.height,viewportWidth:vw,viewportHeight:vh};try{var cv=d.createElement('canvas');var scale=Math.min(1,320/Math.max(im.naturalWidth,im.naturalHeight));cv.width=Math.max(1,Math.round(im.naturalWidth*scale));cv.height=Math.max(1,Math.round(im.naturalHeight*scale));cv.getContext('2d').drawImage(im,0,0,cv.width,cv.height);photo=cv.toDataURL('image/jpeg',0.6);if(photo.length>65000)photo='';}catch(e){}}var inputs=Array.from(d.querySelectorAll('input,[role=spinbutton]')).filter(function(e){return e.getClientRects().length&&/qty|quantity|maara|määrä/i.test([e.name,e.id,e.className,e.getAttribute('aria-label')].join(' '));});var one=inputs.length>0&&inputs.every(function(e){return Number(e.value||e.getAttribute('aria-valuenow'))===1;});return JSON.stringify({html:h+j+meta+hints+'<table>'+rows+'</table>',visible:visible,photo:photo,crop:crop,quantityOne:one});}catch(e){return JSON.stringify({html:'',visible:'',photo:'',error:String(e).slice(0,100)});}})()"){raw->
                        if(active){
                            if(view.url==rawUrl){
                                val snapshot=runCatching{org.json.JSONObject(JSONTokener(raw).nextValue() as String)}.getOrNull()
                                val html=snapshot?.optString("html").orEmpty().take(2_000_000)
                                if(snapshot==null||html.isBlank()){taking=false;failed=true}
                                else{
                                    fun finish(photo:String){
                                        if(active){
                                            taking=false
                                            if(view.url==rawUrl)current(SelectedStorePage(url,title,html,photo,snapshot.optString("visible").take(100000),snapshot.optBoolean("quantityOne")))else failed=true
                                        }
                                    }
                                    val direct=chosenPhoto.takeIf{chosenPhotoUrl==rawUrl}.orEmpty().ifBlank{browserProductPhoto(snapshot.optString("photo"))}
                                    if(direct.isNotBlank())finish(direct)else copyVisibleProductPhoto(view,dialogWindow,snapshot.optJSONObject("crop"),::finish)
                                }
                            }else{taking=false;failed=true}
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
                val payload=StorePageResolver.resolve(page.url,page.html,k,::fetchHtml)
                val resolved=page.copy(url=payload.url,html=payload.html)
                val v=selectedProduct(resolved,k,expectedBarcode,defaultCurrency,allowRefetch=page.html.isNotBlank())
                val photo=page.photo.ifBlank{v.photo}.ifBlank{
                    try{storeImage(payload.url,payload.html,k,v.barcode)}
                    catch(e:InterruptedException){throw e}
                    catch(e:CancellationException){throw e}
                    catch(_:Exception){""}
                }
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
                if(v.photo.isBlank())Text(stringResource(R.string.store_image_missing),style=MaterialTheme.typography.bodySmall)
                Text(v.displayName,style=MaterialTheme.typography.titleLarge)
                if(v.barcode.isNotBlank())Text(v.barcode)
                if(v.width.isNotBlank())Text(stringResource(R.string.eq_width)+": "+v.width+" mm")
                if(v.length.isNotBlank())Text("L: "+v.length+" mm")
                if(v.packAreaM2.isNotBlank())Text(v.packAreaM2+" m² / "+stringResource(R.string.tile_per_pack))
                if(v.thicknessMm.isNotBlank())Text(v.thicknessMm+" mm")
                if(v.pack.isNotBlank())Text(stringResource(if(v.kind==CatalogKind.WATERPROOFING)R.string.shop_package_size else R.string.tile_per_pack)+": "+v.pack+" "+v.wetUnit)
                if(v.kind==CatalogKind.WALLPAPER){
                    if(v.repeat.isNotBlank())Text(stringResource(R.string.paper_repeat)+": "+v.repeat+" mm")
                    if(v.offset.isNotBlank())Text(stringResource(R.string.paper_drop)+": "+v.offset+" mm")
                }
                if(v.volume.isNotBlank())Text(v.volume+" L")
                if(v.rate.isNotBlank())Text(v.rate+" "+if(v.wetUnit.isBlank())"m²/L" else v.wetUnit+"/m²")
                if(!v.readyForCalculation)Text(stringResource(R.string.catalog_incomplete),color=MaterialTheme.colorScheme.error)
                Text(stringResource(R.string.catalog_confirm_import),style=MaterialTheme.typography.bodySmall)
            }
            if(!busy&&kind.isNotBlank()&&product==null&&error!=R.string.catalog_gtin_unconfirmed)CatalogPhoto(page.photo)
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
    var page by remember(url){mutableStateOf<SelectedStorePage?>(null)}
    if(raw.isBlank()){
        StoreBrowser(url,close=close){page=it}
        page?.let{v->StorePageReview(v,CatalogKind.entries.filterNot{it==CatalogKind.PANELING}.toSet(),close={page=null}){card->page=null;raw=CatalogCodec.encode(listOf(card))}}
    }else{
        val draft=remember(raw){CatalogCodec.decode(raw).single()}
        CatalogEdit(draft,"",setOf(draft.kind),busy,error,close,null){v->
            busy=true;error=false
            scope.launch{try{repo.saveMaterial(v);check(repo.catalogSnapshot().any{it==v});close()}catch(e:CancellationException){throw e}catch(_:Exception){error=true}finally{busy=false}}
        }
    }
}

/** Manufacturer sites use the same rendered-page import as retailer sites. */
@Composable internal fun ManufacturerBrowserButton(kinds:Set<CatalogKind>,enabled:Boolean,expectedBarcode:String="",onProduct:(CatalogMaterial)->Unit){
    val manufacturers=remember(kinds){ManufacturerDirectory.forKinds(kinds)}
    if(manufacturers.isEmpty())return
    var choose by rememberSaveable{mutableStateOf(false)}
    var browser by rememberSaveable{mutableStateOf("")}
    var selected by remember{mutableStateOf<SelectedStorePage?>(null)}
    OutlinedButton(enabled=enabled,onClick={choose=true},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.catalog_official))}
    if(choose)AlertDialog(onDismissRequest={choose=false},title={Text(stringResource(R.string.catalog_official))},text={
        Column(Modifier.heightIn(max=if(compactWindow())220.dp else 460.dp).verticalScroll(rememberScrollState())){
            for(m in manufacturers)TextButton(onClick={choose=false;browser=m.url;selected=null},modifier=Modifier.fillMaxWidth()){Text(m.name)}
        }
    },confirmButton={TextButton(onClick={choose=false}){Text(stringResource(R.string.cancel))}})
    if(browser.isNotBlank())key(browser){StoreBrowser(browser,close={browser="";selected=null}){selected=it}}
    selected?.let{page->StorePageReview(page,kinds,expectedBarcode,close={selected=null}){v->selected=null;browser="";onProduct(v)}}
}
