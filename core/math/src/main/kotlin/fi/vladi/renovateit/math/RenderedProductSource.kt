package fi.vladi.renovateit.math

import org.jsoup.Jsoup
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.net.URI
import java.util.Locale

/** Read public, structured Product data from the currently displayed page only.
 * Never fetch arbitrary hosts, follow JSON-LD URLs or interpret search results. */
object RenderedProductSource{
    private fun selected(url:String,html:String):Pair<String,JSONObject>{
        val page=SharedProductLink.normalize(url)
        require(html.length in 1..4_000_000)
        val d=Jsoup.parse(html,page)
        val headings=d.select("h1").map{MaterialLabelParser.normalized(it.text())}.filter{it.isNotBlank()}.distinct()
        val h=headings.singleOrNull()
        fun pageMatches(raw:String):Boolean=runCatching{
            val target=URI(page).resolve(raw)
            val actual=URI(page)
            target.scheme=="https"&&target.userInfo==null&&target.host.equals(actual.host,true)&&
                target.port==actual.port&&target.path.trimEnd('/')==actual.path.trimEnd('/')&&target.rawQuery==actual.rawQuery
        }.getOrDefault(false)
        fun text(o:JSONObject,key:String)=o.opt(key)?.let{if(it is String||it is Number)it.toString().trim() else ""}.orEmpty().take(500)
        fun nameMatches(value:String):Boolean{
            val n=MaterialLabelParser.normalized(value)
            return h!=null&&n.length>=3&&n==h
        }
        val candidates=mutableListOf<JSONObject>()
        fun walk(value:Any?,depth:Int){
            if(depth>8||candidates.size>=60)return
            when(value){
                is JSONArray->for(i in 0 until minOf(value.length(),100))walk(value.opt(i),depth+1)
                is JSONObject->{
                    val type=value.opt("@type")
                    val types=if(type is JSONArray)(0 until type.length()).map{type.optString(it)}else listOf(type?.toString().orEmpty())
                    if(types.any{it=="Product"||it=="https://schema.org/Product"||it=="http://schema.org/Product"}){
                        val name=text(value,"name");val productUrl=text(value,"url")
                        // A single visible, matching heading identifies the selected item.
                        // A mismatched explicit URL excludes a recommendation or another variant.
                        if(nameMatches(name)&&(productUrl.isBlank()||pageMatches(productUrl)))candidates.add(value)
                    }
                    walk(value.opt("@graph"),depth+1)
                    walk(value.opt("mainEntity"),depth+1)
                }
            }
        }
        for(script in d.select("script[type=application/ld+json]").take(30)){
            val raw=script.data()
            if(raw.length in 1..500_000)runCatching{walk(JSONTokener(raw).nextValue(),0)}
        }
        val item=candidates.distinctBy{it.toString()}.singleOrNull()?:error("No unique visible structured product")
        return page to item
    }
    private fun text(o:JSONObject,key:String)=o.opt(key)?.let{if(it is String||it is Number)it.toString().trim() else ""}.orEmpty().take(500)

    /** Only images explicitly associated with the selected, matching Product object. */
    fun imageUrls(url:String,html:String,expectedBarcode:String=""):List<String>{
        val (page,item)=selected(url,html)
        val codes=listOf("gtin","gtin8","gtin12","gtin13","gtin14").map{text(item,it)}
        if(codes.mapNotNull(MaterialLabelParser::gtin).distinct().size>1)throw ProductBarcodeMismatch()
        ProductBarcode.resolve(codes,expectedBarcode)
        fun collect(value:Any?):List<String> = when(value){
            is String->listOf(value)
            is JSONObject->listOf(value.optString("contentUrl"),value.optString("url")).filter{it.isNotBlank()}
            is JSONArray->(0 until minOf(value.length(),12)).flatMap{index->
                val v=value.opt(index)
                when(v){is String->listOf(v);is JSONObject->listOf(v.optString("contentUrl"),v.optString("url"));else->emptyList()}
            }
            else->emptyList()
        }
        fun resolveImages(raw:List<String>):List<String> = raw.filter{it.isNotBlank()}.mapNotNull{value->
            runCatching{SharedProductLink.normalize(URI(page).resolve(value).toString())}.getOrNull()
        }.distinct().take(6)
        val structured=resolveImages(collect(item.opt("image")))
        if(structured.isNotEmpty())return structured
        // Some verified Product pages publish images only as Open Graph metadata.
        // Match the exact page and the already-selected product before accepting that fallback.
        val doc=Jsoup.parse(html,page)
        fun meta(property:String)=doc.select("meta[property='$property']").map{it.attr("content").trim()}.distinct()
        val ogUrl=meta("og:url").singleOrNull() ?: return emptyList()
        val ogTitle=meta("og:title").singleOrNull() ?: return emptyList()
        if(meta("og:type").singleOrNull()!="product" ||
            resolveImages(listOf(ogUrl)).singleOrNull()!=page ||
            MaterialLabelParser.normalized(ogTitle)!=MaterialLabelParser.normalized(text(item,"name")))return emptyList()
        return resolveImages(meta("og:image")+meta("og:image:secure_url"))
    }
    fun parse(url:String,kind:CatalogKind,html:String,id:String,expectedBarcode:String="",currency:String="EUR"):CatalogMaterial{
        val (page,item)=selected(url,html)
        val name=text(item,"name").take(120)
        require(name.isNotBlank())
        val brandValue=item.opt("brand")
        val brand=(when(brandValue){is JSONObject->text(brandValue,"name");is String->brandValue;else->""}).take(100)
        val codeValues=listOf("gtin","gtin8","gtin12","gtin13","gtin14").map{text(item,it)}.filter{it.isNotBlank()}
        val valid=codeValues.mapNotNull(MaterialLabelParser::gtin).distinct()
        if(valid.size>1)throw ProductBarcodeMismatch()
        val barcode=ProductBarcode.resolve(codeValues,expectedBarcode)
        val sku=text(item,"sku").take(40)
        require(barcode.isNotBlank()||brand.isNotBlank()&&sku.isNotBlank())
        val acceptedKeys=setOf("size","dimensions","dimension","mitat","koko","moodud","masse","abmessungen","wymiary","maat",
            "volume","capacity","package size","pakkauksen koko","tilavuus","maht","inhalt","contenance","capacidad","pojemnosc",
            "coverage","coverage per litre","coverage per liter","riittoisuus","katvus","ergiebigkeit","rendement","wydajnosc",
            "consumption","menekki","kulu","verbrauch","consommation","zuzycie",
            "pieces per pack","kappaletta pakkauksessa","tk pakendis","stuck pro paket","sztuk w opakowaniu",
            "pattern repeat","rapport","raportti","raport","mustri kordus","pattern offset","offset","siirtyma","versatz","nihke",
            "width","leveys","breite","laius","largeur","anchura","szerokosc","length","pituus","lange","pikkus","longueur","longitud","dlugosc","package area","area per pack","coverage per pack","pakkauksen pinta ala","pinta ala pakkauksessa","flache pro paket","pindala pakis","m2 paketissa")
        val fields=mutableListOf(name)
        val widths=linkedSetOf<String>();val lengths=linkedSetOf<String>();val areas=linkedSetOf<String>()
        fun property(p:JSONObject){
            val key=MaterialLabelParser.normalized(text(p,"name"))
            if(key !in acceptedKeys)return
            var value=text(p,"value")
            val unit=text(p,"unitText")
            if(value.matches(Regex("""\d+(?:[.,]\d+)?"""))&&unit.isNotBlank())value+=" "+unit
            if(value.isBlank()||value.length>160)return
            when(key){
                in setOf("width","leveys","breite","laius","largeur","anchura","szerokosc")-> {RetailPackage.dimension(value).takeIf{it.isNotBlank()}?.let{widths.add(it)};return}
                in setOf("length","pituus","lange","pikkus","longueur","longitud","dlugosc")-> {RetailPackage.dimension(value).takeIf{it.isNotBlank()}?.let{lengths.add(it)};return}
                in setOf("package area","area per pack","coverage per pack","pakkauksen pinta ala","pinta ala pakkauksessa","flache pro paket","pindala pakis","m2 paketissa")-> {RetailPackage.area(value).takeIf{it.isNotBlank()}?.let{areas.add(it)};return}
            }
            if(key in setOf("pieces per pack","kappaletta pakkauksessa","tk pakendis","stuck pro paket","sztuk w opakowaniu")&&value.matches(Regex("""\d+""")))value+=" pcs/pack"
            if(key in setOf("pattern repeat","rapport","raportti","raport","mustri kordus"))value="rapport: "+value
            if(key in setOf("pattern offset","offset","siirtyma","versatz","nihke"))value="offset: "+value
            fields.add(value)
        }
        when(val additional=item.opt("additionalProperty")){
            is JSONArray->for(i in 0 until minOf(additional.length(),100))additional.optJSONObject(i)?.let(::property)
            is JSONObject->property(additional)
        }
        val facts=MaterialLabelParser.parse(fields.joinToString("\n"),kind)
        val board=kind in setOf(CatalogKind.TILE,CatalogKind.PARQUET,CatalogKind.LAMINATE,CatalogKind.VINYL)
        val dimensioned=board||kind==CatalogKind.WALLPAPER
        val width=if(dimensioned&&widths.isNotEmpty())widths.singleOrNull().orEmpty()else facts.width
        val length=if(dimensioned&&lengths.isNotEmpty())lengths.singleOrNull().orEmpty()else facts.length
        val publishedArea=if(board)RetailPackage.validArea(areas.singleOrNull().orEmpty())else ""
        val consistent=RetailPackage.agrees(width,length,publishedArea,facts.pack)!=false && areas.size<=1
        val pack=if(consistent)facts.pack else ""
        val packArea=if(consistent)publishedArea else ""
        // The user selected the material category. Keep price unknown (unit of sale
        // is not guaranteed by schema.org offers), and never invent missing specs.
        return CatalogMaterial(id,kind,name,brand,barcode,width=width,length=length,
            pack=pack,packAreaM2=packArea,volume=facts.volume,rate=facts.rate,repeat=if(kind==CatalogKind.WALLPAPER)facts.repeat else "0",
            offset=if(kind==CatalogKind.WALLPAPER)facts.offset else "0",wetUnit=facts.wetUnit,sourceUrl=page,currency=currency)
    }
}
