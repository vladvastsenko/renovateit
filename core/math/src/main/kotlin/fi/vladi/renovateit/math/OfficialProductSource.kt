package fi.vladi.renovateit.math

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URI
import java.math.BigDecimal
import java.util.Locale

/** Explicit public product-page addresses only. No arbitrary URL fetching. */
enum class OfficialBrand(val display:String,val kind:CatalogKind,val hosts:Set<String>){
    BORASTAPETER("Boråstapeter",CatalogKind.WALLPAPER,setOf("borastapeter.com","www.borastapeter.com")),
    SANDBERG("Sandberg",CatalogKind.WALLPAPER,setOf("sandbergwallpaper.com","www.sandbergwallpaper.com")),
    KAHRS("Kährs",CatalogKind.PARQUET,setOf("kahrs.com","www.kahrs.com")),
    KARELIA("Karelia",CatalogKind.PARQUET,setOf("kareliafloors.com","www.kareliafloors.com")),
    TIMBERWISE("Timberwise",CatalogKind.PARQUET,setOf("timberwise.fi","www.timberwise.fi")),
    COLE_SON("Cole & Son",CatalogKind.WALLPAPER,setOf("cole-and-son.com","www.cole-and-son.com")),
    ATLAS_CONCORDE("Atlas Concorde",CatalogKind.TILE,setOf("atlasconcorde.com","www.atlasconcorde.com")),
    RAKO("RAKO",CatalogKind.TILE,setOf("rako.cz","www.rako.cz")),
    PARADYZ("Ceramika Paradyż",CatalogKind.TILE,setOf("paradyz.com","www.paradyz.com")),
    QUICK_STEP_WOOD("Quick-Step",CatalogKind.PARQUET,setOf("int.quick-step.com")),
    QUICK_STEP_LAMINATE("Quick-Step",CatalogKind.LAMINATE,setOf("int.quick-step.com")),
    QUICK_STEP_VINYL("Quick-Step",CatalogKind.VINYL,setOf("int.quick-step.com")),
    PERGO_WOOD("Pergo",CatalogKind.PARQUET,setOf("int.pergo.com")),
    PERGO_LAMINATE("Pergo",CatalogKind.LAMINATE,setOf("int.pergo.com")),
    PERGO_VINYL("Pergo",CatalogKind.VINYL,setOf("int.pergo.com")),
    BOEN("BOEN",CatalogKind.PARQUET,setOf("boen.com","www.boen.com")),
    RASCH("Rasch",CatalogKind.WALLPAPER,setOf("rasch.de","www.rasch.de"))
}
data class OfficialPage(val brand:OfficialBrand,val url:String)
data class ImportedProduct(val page:OfficialPage,val name:String,val width:String,val length:String,
    val repeat:String="",val offset:String="",val pack:String="",val packageArea:String="",val article:String="",val barcode:String="")

data class OnlineProductLink(val page:OfficialPage,val title:String)
object OfficialProductSource {
    // One listing page at a time; no background crawling.
    fun listing(brand:OfficialBrand,page:Int=1):String?{
        require(page in 1..100)
        return when(brand){
            OfficialBrand.BORASTAPETER->"https://www.borastapeter.com/en/collections/wallpapers-1"+if(page==1)""else "?page="+page
            OfficialBrand.SANDBERG->if(page==1)"https://sandbergwallpaper.com/wallpaper-for-walls"else null
            OfficialBrand.KAHRS->if(page==1)"https://www.kahrs.com/global/b2b/floors/wood-flooring"else null
            OfficialBrand.KARELIA->null
            OfficialBrand.TIMBERWISE->"https://timberwise.fi/tuote-osasto/tuoteryhma/"+if(page==1)""else "page/"+page+"/"
            OfficialBrand.COLE_SON->"https://cole-and-son.com/en-eu/collections/wallpapers"+if(page==1)""else "?page="+page
            OfficialBrand.ATLAS_CONCORDE->if(page==1)"https://www.atlasconcorde.com/en/floors-walls/floor-tiles"else null
            OfficialBrand.RAKO->"https://www.rako.cz/en/floor-tiles?productListing.page="+page
            OfficialBrand.PARADYZ->if(page==1)"https://www.paradyz.com/en/products"else null
            OfficialBrand.QUICK_STEP_WOOD,OfficialBrand.QUICK_STEP_LAMINATE,OfficialBrand.QUICK_STEP_VINYL->if(page==1)"https://int.quick-step.com/en/find-your-floor"else null
            OfficialBrand.PERGO_WOOD->if(page==1)"https://int.pergo.com/en/wood"else null
            OfficialBrand.PERGO_LAMINATE->"https://int.pergo.com/en/laminate?page="+page
            OfficialBrand.PERGO_VINYL->if(page==1)"https://int.pergo.com/en/vinyl"else null
            OfficialBrand.BOEN->null
            OfficialBrand.RASCH->"https://rasch.de/Inspirationen/Classic-Chic/"+if(page==1)""else "?p="+page
        }
    }
    /** Allow only canonical same-listing HTTPS redirects; never follow another host or arbitrary route. */
    fun listingRedirect(brand:OfficialBrand,start:String,next:String):String{
        require((1..100).any{listing(brand,it)==start})
        val a=URI(start);val b=URI(next)
        require(b.scheme=="https"&&b.host?.lowercase(Locale.ROOT) in brand.hosts&&b.port==-1&&b.userInfo==null)
        require(a.path.trimEnd('/')==b.path.trimEnd('/')&&a.rawQuery==b.rawQuery&&b.fragment==null)
        return b.toASCIIString()
    }
    fun links(brand:OfficialBrand,base:String,html:String):List<OnlineProductLink>{
        require(html.length in 1..4_000_000)
        require((1..100).any{listing(brand,it)==base})
        val doc=Jsoup.parse(html,base)
        val results=linkedMapOf<String,OnlineProductLink>()
        for(a in doc.select("a[href]")){
            val page=runCatching{normalize(a.absUrl("href"),brand.kind)}.getOrNull()?:continue
            if(page.brand!=brand)continue
            val slug=URI(page.url).path.trimEnd('/').substringAfterLast('/')
            // Sandberg uses top-level slugs for both products and navigation;
            // require product-card evidence, not just a plausible URL.
            if(brand==OfficialBrand.SANDBERG&&(!slug.contains('-')||
                (a.closest("nav,header,footer")!=null || (a.select("img").isEmpty()&&a.parents().take(4).none{it.tagName() !in setOf("body","html","nav","header","footer")&&it.select("img").isNotEmpty()&&it.text().length<700}))))continue
            if(slug in setOf("design-your-own-wallpaper","alusmateriaali","hoitosetti")||slug.startsWith("sample-"))continue
            val title=clean(a.select("h2,h3,h4").firstOrNull()?.text()?:a.text()).take(120)
            if(title.isBlank()||title.equals("Read More",true)||title.all{!it.isLetter()})continue
            results.putIfAbsent(page.url,OnlineProductLink(page,title))
            if(results.size>=150)break
        }
        return results.values.toList()
    }

    fun normalize(input:String,kind:CatalogKind):OfficialPage {
        require(input.length in 1..2048)
        val u=URI(input.trim())
        val host=requireNotNull(u.host).lowercase(Locale.ROOT)
        require(u.scheme.equals("https",true)&&u.userInfo==null&&u.port==-1)
        val brand=OfficialBrand.entries.singleOrNull{host in it.hosts&&it.kind==kind}?:error("Unsupported manufacturer")
        val path=u.rawPath.orEmpty()
        require(path.matches(Regex("/[A-Za-z0-9_./~%-]+"))&&!path.contains('%')&&!path.contains("//")&&path.split('/').none{it=="."||it==".."})
        val product=when(brand){
            OfficialBrand.BORASTAPETER->path.matches(Regex("/(?:en/)?products/[a-zA-Z0-9-]+/?"))
            OfficialBrand.SANDBERG->path.matches(Regex("/(?:[a-zA-Z]{2}(?:-[a-zA-Z]{2})?/)?[a-zA-Z0-9-]+/?"))
            OfficialBrand.KAHRS->path.matches(Regex("/(?:fi/(?:b2b/)?tuote|global/(?:b2b/)?product|en/wood-floors)/[a-zA-Z0-9-]+/?"))
            OfficialBrand.KARELIA->path.matches(Regex("/fi-fi/puulattiat/[a-zA-Z0-9-]+/?",RegexOption.IGNORE_CASE))
            OfficialBrand.TIMBERWISE->path.matches(Regex("/tuote/[a-zA-Z0-9-]+/?"))
            OfficialBrand.COLE_SON->path.matches(Regex("/(?:en-eu/|en-gb/|en-de/|en-fr/)?(?:collections/[a-zA-Z0-9-]+/)?products/[a-zA-Z0-9-]+-roll/?"))
            OfficialBrand.ATLAS_CONCORDE->path.matches(Regex("/en/ac-collection/[a-zA-Z0-9-]+/[a-zA-Z0-9-]+/[a-zA-Z0-9-]+-[a-zA-Z0-9]{4,8}/?"))
            OfficialBrand.RAKO->path.matches(Regex("/en/[a-zA-Z]{2}[a-zA-Z0-9]{6}/?"))
            OfficialBrand.PARADYZ->path.matches(Regex("/en/products/p[0-9]+-[a-zA-Z0-9-]+-g[0-9]+/?"))
            OfficialBrand.BOEN->path.matches(Regex("/en/(?:parquet/)?[0-9]{8}/?"))
            OfficialBrand.RASCH->path.matches(Regex("/(?:eu/|de/|fr/|nl/)?[a-zA-Z0-9-]+/[0-9]{2}-[0-9]{6}/?"))
            OfficialBrand.PERGO_WOOD,OfficialBrand.PERGO_LAMINATE,OfficialBrand.PERGO_VINYL->{
                val section=when(brand){OfficialBrand.PERGO_WOOD->"(?:hardwood|wood)";OfficialBrand.PERGO_LAMINATE->"laminate";else->"vinyl"}
                val prefix=when(brand){OfficialBrand.PERGO_WOOD->"w";OfficialBrand.PERGO_LAMINATE->"l";else->"v"}
                path.matches(Regex("/en/"+section+"/[a-zA-Z0-9-]+/"+prefix+"[0-9]{4}-[0-9]{5}(?:-[0-9]+)?_[a-zA-Z0-9-]+/?",RegexOption.IGNORE_CASE))
            }
            OfficialBrand.QUICK_STEP_WOOD,OfficialBrand.QUICK_STEP_LAMINATE,OfficialBrand.QUICK_STEP_VINYL->{
                val section=when(brand){OfficialBrand.QUICK_STEP_WOOD->"hardwood";OfficialBrand.QUICK_STEP_LAMINATE->"laminate";else->"vinyl"}
                path.matches(Regex("/en/"+section+"/[a-zA-Z0-9-]+/[a-zA-Z0-9]+_[a-zA-Z0-9-]+/?"))
            }
        }
        require(product)
        return OfficialPage(brand,"https://"+host+path)
    }

    private fun clean(s:String)=s.replace('\u00a0',' ').replace('\u202f',' ').trim().replace(Regex("\\s+")," ")
    /** Exact label matching, with adjacent DOM values only. Conflicting repeats fail closed. */
    private fun field(doc:Document,vararg names:String):String?{
        val labels=names.map{clean(it).lowercase(Locale.ROOT)}.toSet()
        val found=linkedSetOf<String>()
        for(el in doc.getAllElements()){
            if(clean(el.ownText()).lowercase(Locale.ROOT).trimEnd(':') !in labels)continue
            val candidates=listOfNotNull(el.nextElementSibling()?.text(),el.parent()?.takeIf{clean(it.text())==clean(el.text())}?.nextElementSibling()?.text())
            val raw=candidates.firstOrNull{it.isNotBlank()}?:continue
            val v=clean(raw)
            if(v.length in 1..120)found.add(v)
        }
        return found.singleOrNull()
    }
    /** Inline specifications such as Cole & Son's "Roll Length: 10 m".
     * Only complete, short own-text fields; reject conflicting values. */
    private fun inlineField(doc:Document,vararg names:String):String?{
        val labels=names.map{it.lowercase(Locale.ROOT)}.toSet()
        val values=doc.getAllElements().mapNotNull{el->
            val v=clean(el.ownText());val i=v.indexOf(':')
            if(i<0||v.substring(0,i).trim().lowercase(Locale.ROOT) !in labels)null
            else v.substring(i+1).trim().takeIf{it.length in 1..120}
        }.distinct()
        return values.singleOrNull()
    }
    private fun exactField(doc:Document,vararg names:String):String?{
        val values=listOfNotNull(field(doc,*names),inlineField(doc,*names)).distinct()
        return values.singleOrNull()
    }
    private val measure=Regex("^([0-9]+(?:[.,][0-9]+)?)\\s*(mm|cm|m)$",RegexOption.IGNORE_CASE)
    private val imperial=Regex("^(?:[0-9]+(?:[.,][0-9]+)?\\s*(?:ft|feet|foot|in|inch|inches|tuumaa|jalkaa|[\"']))(?:\\s+[0-9]+(?:[.,][0-9]+)?\\s*(?:in|inch|inches|tuumaa|[\"']))?$",RegexOption.IGNORE_CASE)
    private fun decimal(s:String)=s.replace(',','.').toBigDecimalOrNull()
    private fun fmt(n:BigDecimal)=n.stripTrailingZeros().toPlainString()
    private fun multiplier(unit:String)=when(unit.lowercase(Locale.ROOT)){"m"->BigDecimal("1000");"cm"->BigDecimal.TEN;else->BigDecimal.ONE}
    private fun mm(s:String?,implicit:String?=null,zero:Boolean=false):String{
        if(s.isNullOrBlank())return ""
        // A whole scalar or metric/imperial equivalents only. Never read the
        // last number of a range ("185–230 mm") or a mixed-size assortment.
        val parts=clean(s).split('/').map{it.trim()}
        val values=mutableListOf<String>()
        for(part in parts){
            val m=measure.matchEntire(part)
            if(m!=null){
                val n=decimal(m.groupValues[1])?:return ""
                values.add(fmt(n*multiplier(m.groupValues[2])))
            }else if(parts.size==1&&implicit!=null&&part.matches(Regex("[0-9]+(?:[.,][0-9]+)?"))){
                values.add(fmt((decimal(part)?:return "")*multiplier(implicit)))
            }else if(parts.size==1||!imperial.matches(part))return ""
        }
        val v=values.distinct().singleOrNull()?.toBigDecimalOrNull()?:return ""
        return if(v<=BigDecimal("1000000")&&(v.signum()>0||zero&&v.signum()==0))fmt(v)else ""
    }
    private fun integer(s:String?):String=Regex("^([0-9]+)(?:\\s+(?:planks?|boards?|pieces?|pcs?\\.?|tiles?|Stück))?$",RegexOption.IGNORE_CASE).matchEntire(s?.trim().orEmpty())?.groupValues?.get(1)?.toIntOrNull()?.takeIf{it in 1..100000}?.toString().orEmpty()
    private fun packArea(s:String?):String=Regex("^([0-9]+(?:[.,][0-9]+)?)(?:\\s*m[²2])?$").matchEntire(s?.trim().orEmpty())?.groupValues?.get(1)?.let(::decimal)?.takeIf{it.signum()>0}?.let(::fmt).orEmpty()
    private fun article(s:String?)=s?.trim()?.takeIf{it.length in 1..80&&it.matches(Regex("[A-Za-z0-9._ -]+"))}.orEmpty()
    private fun barcode(s:String?)=s?.trim()?.takeIf{it.matches(Regex("[0-9]{8}|[0-9]{12,14}"))}.orEmpty()
    fun parse(page:OfficialPage,html:String):ImportedProduct{
        require(page==normalize(page.url,page.brand.kind))
        require(html.length in 1..4_000_000)
        val d=Jsoup.parse(html,page.url)
        val title=d.select("h1").map{clean(it.text())}.filter{it.isNotBlank()}.distinct().singleOrNull()?.take(120)?:error("Product title unavailable")
        var w="";var l="";var r="";var o="";var count="";var area="";var id="";var ean=""
        when(page.brand){
            OfficialBrand.BORASTAPETER->{
                w=mm(field(d,"Width (m)"),"m");l=mm(field(d,"Length (m)"),"m")
                r=mm(field(d,"Pattern repeat (cm)"),"cm",true)
                id=article(field(d,"Article number","SKU"))
                if(id.isBlank())id=Regex("Article number:\\s*([A-Za-z0-9-]+)",RegexOption.IGNORE_CASE).find(clean(d.body().text()))?.groupValues?.get(1)?.let(::article).orEmpty()
            }
            OfficialBrand.SANDBERG->{
                w=mm(field(d,"Roll Width","Rullan leveys","Rullaleveys"));l=mm(field(d,"Roll Length","Rullan pituus","Rullapituus"))
                r=mm(field(d,"Pattern Repeat","Kuviokohdistus","Kuvion toisto","Kuvion toistuminen","Kuviotoisto","Raportti"),zero=true);id=article(field(d,"SKU","Tuotenumero","Varastonimike"))
            }
            OfficialBrand.RASCH->{
                // Rasch's German product detail table uses the colon-suffixed labels below.
                w=mm(exactField(d,"Breite","Width","Largeur","Breedte"))
                l=mm(exactField(d,"Länge","Length","Longueur","Lengte"))
                r=mm(exactField(d,"Rapport","Pattern repeat"),zero=true)
                id=article(exactField(d,"Produktnummer","Product number","Référence"))
                require(exactField(d,"Material")?.lowercase(Locale.ROOT) in setOf("vlies","papier","vinyl","non-woven","paper"))
                require(w.toBigDecimalOrNull()?.let{it in BigDecimal("100")..BigDecimal("1500")}==true)
                require(l.toBigDecimalOrNull()?.let{it>=BigDecimal("5000")}==true)
            }
            OfficialBrand.BOEN->{
                require(exactField(d,"Product category")?.lowercase(Locale.ROOT)?.contains("parquet")==true)
                val n="([0-9]+(?:[.,][0-9]+)?)"
                val v=Regex("^"+n+"\\s*[x×X]\\s*"+n+"\\s*[x×X]\\s*"+n+"\\s*mm$").matchEntire(exactField(d,"Dimensions").orEmpty())?:error("Missing single board dimensions")
                w=mm(v.groupValues[2],"mm");l=mm(v.groupValues[3],"mm")
                id=article(exactField(d,"Article number"))
                require(id==URI(page.url).path.trimEnd('/').substringAfterLast('/'))
                count=integer(exactField(d,"Boards per pack","Pieces per pack"))
                area=packArea(exactField(d,"m²/pack"))
            }
            OfficialBrand.COLE_SON->{
                w=mm(exactField(d,"Roll Width"));l=mm(exactField(d,"Roll Length"))
                r=mm(exactField(d,"Pattern Repeat"),zero=true)
                // Product pages can contain multiple colour variants; don't assign a guessed SKU.
                id=article(exactField(d,"SKU","Article number"))
            }
            OfficialBrand.PARADYZ->{
                val purpose=exactField(d,"Purpose").orEmpty().lowercase(Locale.ROOT).split(',').map{it.trim()}
                require(purpose.any{it=="floor"||it=="wall"})
                require(purpose.none{it=="decorations"}&&!Regex("mozaika|cok[oó]ł|kszta[łl]tka|stopnica|mosaic|skirting|trim",RegexOption.IGNORE_CASE).containsMatchIn(title))
                val n="([0-9]+(?:[.,][0-9]+)?)"
                val v=Regex("^"+n+"\\s*[x×X]\\s*"+n+"\\s*cm$",RegexOption.IGNORE_CASE).matchEntire(exactField(d,"Size").orEmpty())?:error("Missing rectangular tile size")
                w=mm(v.groupValues[1],"cm");l=mm(v.groupValues[2],"cm")
                count=integer(exactField(d,"Number of products in the packaging"))
                area=packArea(exactField(d,"m2 in a packaging","m² in a packaging"))
                id=article(URI(page.url).path.substringAfterLast('/').substringBefore('-').uppercase(Locale.ROOT))
            }
            OfficialBrand.RAKO->{
                require(exactField(d,"Product type")?.lowercase(Locale.ROOT) in setOf("fully sintered tile","wall tile","compact tile"))
                // English-language RAKO work dimensions use comma thousands and dot decimals.
                // Reject missing/ambiguous sizes rather than substituting nominal dimensions.
                val n="([0-9]+(?:,[0-9]{3})*(?:\\.[0-9]+)?)"
                val v=Regex("^"+n+"\\s*[x×X]\\s*"+n+"\\s*[x×X]\\s*"+n+"$").matchEntire(exactField(d,"Size (mm)").orEmpty())?:error("Missing actual tile size")
                w=mm(v.groupValues[1].replace(",",""),"mm")
                l=mm(v.groupValues[2].replace(",",""),"mm")
                count=integer(exactField(d,"pc/carton","pcs/carton"))
                area=packArea(exactField(d,"m²/carton"))
                id=article(URI(page.url).path.trimEnd('/').substringAfterLast('/').uppercase(Locale.ROOT))
            }
            OfficialBrand.ATLAS_CONCORDE->{
                // Individual product pages carry a nominal format in the title.
                // The exact work size and pack count must be confirmed on the package.
                val dims=Regex("([0-9]+(?:[.,][0-9]+)?)\\s*[x×X]\\s*([0-9]+(?:[.,][0-9]+)?)").findAll(title).toList().singleOrNull()?:error("Ambiguous tile format")
                w=mm(dims.groupValues[1],"cm");l=mm(dims.groupValues[2],"cm")
                id=article(exactField(d,"Product code"))
                count=integer(exactField(d,"Pieces per box","Pieces/box","Tiles per box"))
            }
            OfficialBrand.QUICK_STEP_WOOD,OfficialBrand.QUICK_STEP_LAMINATE,OfficialBrand.QUICK_STEP_VINYL,
            OfficialBrand.PERGO_WOOD,OfficialBrand.PERGO_LAMINATE,OfficialBrand.PERGO_VINYL->{
                w=mm(exactField(d,"Width"));l=mm(exactField(d,"Length"))
                count=integer(exactField(d,"Planks/pack"))
                area=packArea(exactField(d,"m²/pack"))
                val expected=URI(page.url).path.trimEnd('/').substringAfterLast('/').substringBefore('_').uppercase(Locale.ROOT)
                val explicit=article(exactField(d,"Commercial code"))
                require(explicit.isBlank()||explicit.equals(expected,true))
                id=expected
                val type=exactField(d,"Floor type")?.lowercase(Locale.ROOT)
                if(page.brand in setOf(OfficialBrand.PERGO_WOOD,OfficialBrand.PERGO_LAMINATE,OfficialBrand.PERGO_VINYL)){
                    require(type==when(page.brand.kind){CatalogKind.PARQUET->"hardwood";CatalogKind.LAMINATE->"laminate";else->"vinyl"})
                }
            }
            OfficialBrand.KAHRS,OfficialBrand.KARELIA,OfficialBrand.TIMBERWISE->{
                w=mm(exactField(d,"Leveys","Width"));l=mm(exactField(d,"Pituus","Length"))
                // Never infer boards per package from rounded area or variants.
                count=integer(field(d,"Lautaa pakkauksessa","Kpl/pkt","Boards per pack","Pieces per pack"))
                ean=barcode(field(d,"EAN","EAN-koodi","GTIN"))
                id=article(exactField(d,"Tuotenro.","Tuotenumero","Article number","Art.nr"))
                if(id.isBlank())id=Regex("(?:Tuotenro\\.|Art\\.nr)\\s*([A-Za-z0-9-]{4,80})").find(clean(d.body().text()))?.groupValues?.get(1)?.let(::article).orEmpty()
                val raw=field(d,"Pakkauskoko","Pakkauksen koko","Package area")
                val areaRegex=Regex("([0-9]+(?:[.,][0-9]+)?)\\s*m[²2]")
                area=(raw?.let{areaRegex.find(it)}?:Regex("1\\s+(?:pakkaus|pack)\\s*=\\s*([0-9]+(?:[.,][0-9]+)?)\\s*m[²2]",RegexOption.IGNORE_CASE).find(clean(d.body().text())))?.groupValues?.get(1)?.let(::decimal)?.takeIf{it.signum()>0}?.let(::fmt).orEmpty()
                // Explicit evidence for Timberwise selectable widths/lengths may contain multiple values.
                // Those cases must be entered manually; do not silently take the first variant.
            }
        }
        if(page.brand.kind==CatalogKind.WALLPAPER){
            val match=exactField(d,"Pattern match","Match","Kohdistus","Kuvion kohdistus","Kuvion sovitus","Versatzart")?.lowercase(Locale.ROOT)
            when(match){
                "straight match","straight","tasakohdistus","gerader ansatz"->if(r.isNotEmpty()&&r.toBigDecimal().signum()>0)o="0" else r=""
                "half drop","half-drop","half drop match","half-drop match"->if(r.isNotEmpty()&&r.toBigDecimal().signum()>0)o=fmt(r.toBigDecimal().divide(BigDecimal("2")))else r=""
                "quarter drop","quarter-drop","quarter drop match"->if(r.isNotEmpty()&&r.toBigDecimal().signum()>0)o=fmt(r.toBigDecimal().divide(BigDecimal("4")))else r=""
                "vuorokohdistus"->if(page.brand==OfficialBrand.SANDBERG&&r.isNotEmpty()&&r.toBigDecimal().signum()>0)o=fmt(r.toBigDecimal().divide(BigDecimal("2")))else {r="";o=""}
                "versetzter ansatz"->{
                    val shift=mm(exactField(d,"Versatz","Pattern offset","Kuvion siirtymä"),zero=false)
                    // Generic offset matching does not imply a half repeat.
                    if(shift.isNotBlank()&&r.isNotBlank()&&shift.toBigDecimal()<r.toBigDecimal())o=shift else {r="";o=""}
                }
                "free match","free","random","random match","no match","vapaa kohdistus","vapaakohdistus","ansatzfrei"->{r="0";o="0"}
                else->{r="";o=""}
            }
        }
        // A category, sample, accessory or blocked page must not be imported as a product.
        require(w.isNotBlank()&&l.isNotBlank())
        if(page.brand.kind==CatalogKind.PARQUET&&page.brand !in setOf(OfficialBrand.QUICK_STEP_WOOD,OfficialBrand.PERGO_WOOD,OfficialBrand.BOEN)){
            val text=clean(d.body().text()).lowercase(Locale.ROOT)
            require(!title.lowercase(Locale.ROOT).contains("lista")&&!title.lowercase(Locale.ROOT).contains("sample"))
            require(text.contains("parketti")||text.contains("parquet")||text.contains("wood flooring"))
            require(w.toBigDecimal()>=BigDecimal("30")&&l.toBigDecimal()>=BigDecimal("100"))
        }
        return ImportedProduct(page,title,w,l,r,o,count,area,id,ean)
    }
}
