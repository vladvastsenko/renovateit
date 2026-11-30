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
    TIMBERWISE("Timberwise",CatalogKind.PARQUET,setOf("timberwise.fi","www.timberwise.fi"))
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
            OfficialBrand.SANDBERG->"https://sandbergwallpaper.com/fi/tapetit"+if(page==1)""else "?page="+page
            OfficialBrand.KAHRS->if(page==1)"https://www.kahrs.com/fi/b2b/lattiat/puulattiat"else null
            OfficialBrand.KARELIA->null
            OfficialBrand.TIMBERWISE->"https://timberwise.fi/tuote-osasto/tuoteryhma/"+if(page==1)""else "page/"+page+"/"
        }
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
            OfficialBrand.KAHRS->path.matches(Regex("/fi/(?:b2b/)?tuote/[a-zA-Z0-9-]+/?"))
            OfficialBrand.KARELIA->path.matches(Regex("/fi-fi/puulattiat/[a-zA-Z0-9-]+/?",RegexOption.IGNORE_CASE))
            OfficialBrand.TIMBERWISE->path.matches(Regex("/tuote/[a-zA-Z0-9-]+/?"))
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
    private val measure=Regex("([0-9]+(?:[.,][0-9]+)?)\\s*(mm|cm|m)(?![a-zA-Z²0-9])",RegexOption.IGNORE_CASE)
    private fun decimal(s:String)=s.replace(',','.').toBigDecimalOrNull()
    private fun fmt(n:BigDecimal)=n.stripTrailingZeros().toPlainString()
    private fun mm(s:String?,implicit:String?=null,zero:Boolean=false):String{
        if(s.isNullOrBlank())return ""
        val values=measure.findAll(s).mapNotNull{m->
            val n=decimal(m.groupValues[1])?:return@mapNotNull null
            n*when(m.groupValues[2].lowercase(Locale.ROOT)){"m"->BigDecimal("1000");"cm"->BigDecimal("10");else->BigDecimal.ONE}
        }.map(::fmt).distinct().toList()
        val v=when{
            values.size==1->values.single().toBigDecimal()
            values.isEmpty()&&implicit!=null->decimal(s)?.multiply(when(implicit){"m"->BigDecimal("1000");"cm"->BigDecimal.TEN;else->BigDecimal.ONE})
            else->null
        }?:return ""
        return if(v<=BigDecimal("1000000")&&(v.signum()>0||zero&&v.signum()==0))fmt(v)else ""
    }
    private fun integer(s:String?):String=s?.trim()?.toIntOrNull()?.takeIf{it in 1..100000}?.toString().orEmpty()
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
            OfficialBrand.KAHRS,OfficialBrand.KARELIA,OfficialBrand.TIMBERWISE->{
                w=mm(field(d,"Leveys","Width"));l=mm(field(d,"Pituus","Length"))
                // Never infer boards per package from rounded area or variants.
                count=integer(field(d,"Lautaa pakkauksessa","Kpl/pkt","Boards per pack","Pieces per pack"))
                ean=barcode(field(d,"EAN","EAN-koodi","GTIN"))
                id=article(field(d,"Tuotenro.","Tuotenumero","Article number"))
                if(id.isBlank())id=Regex("Tuotenro\\.\\s*([A-Za-z0-9-]{4,80})").find(clean(d.body().text()))?.groupValues?.get(1)?.let(::article).orEmpty()
                val raw=field(d,"Pakkauskoko","Pakkauksen koko","Package area")
                val areaRegex=Regex("([0-9]+(?:[.,][0-9]+)?)\\s*m[²2]")
                area=(raw?.let{areaRegex.find(it)}?:Regex("1\\s+pakkaus\\s*=\\s*([0-9]+(?:[.,][0-9]+)?)\\s*m[²2]",RegexOption.IGNORE_CASE).find(clean(d.body().text())))?.groupValues?.get(1)?.let(::decimal)?.takeIf{it.signum()>0}?.let(::fmt).orEmpty()
                // Explicit evidence for Timberwise selectable widths/lengths may contain multiple values.
                // Those cases must be entered manually; do not silently take the first variant.
            }
        }
        if(page.brand.kind==CatalogKind.WALLPAPER){
            val match=field(d,"Pattern match","Kohdistus","Kuvion kohdistus","Kuvion sovitus")?.lowercase(Locale.ROOT)
            when(match){
                "straight match","straight","tasakohdistus"->if(r.isNotEmpty()&&r.toBigDecimal().signum()>0)o="0" else r=""
                "half drop","half-drop","half drop match","half-drop match","vuorokohdistus"->if(r.isNotEmpty()&&r.toBigDecimal().signum()>0)o=fmt(r.toBigDecimal().divide(BigDecimal("2")))else r=""
                "free match","free","random match","no match","vapaa kohdistus","vapaakohdistus"->{r="0";o="0"}
                else->{r="";o=""}
            }
        }
        // A category, sample, accessory or blocked page must not be imported as a product.
        require(w.isNotBlank()&&l.isNotBlank())
        if(page.brand.kind==CatalogKind.PARQUET){
            val text=clean(d.body().text()).lowercase(Locale.ROOT)
            require(!title.lowercase(Locale.ROOT).contains("lista")&&!title.lowercase(Locale.ROOT).contains("sample"))
            require(text.contains("parketti")||text.contains("parquet")||text.contains("wood flooring"))
            require(w.toBigDecimal()>=BigDecimal("30")&&l.toBigDecimal()>=BigDecimal("100"))
        }
        return ImportedProduct(page,title,w,l,r,o,count,area,id,ean)
    }
}
