package fi.vladi.renovateit.math

import org.jsoup.Jsoup
import java.net.URI
import java.util.Locale

/** Import only one explicitly selected public product page. No scraping search
 * engines, cookies, account, API key, background crawl, or arbitrary hosts. */
object RetailProductSource{
    private val hosts=setOf("www.bauhaus.fi","bauhaus.fi","www.k-rauta.fi","k-rauta.fi","www.stark-suomi.fi","stark-suomi.fi")
    fun normalize(input:String):String{
        require(input.length in 1..2048)
        val u=URI(input.trim())
        val host=requireNotNull(u.host).lowercase(Locale.ROOT)
        require(u.scheme=="https"&&host in hosts&&u.userInfo==null&&u.port==-1)
        val path=u.rawPath.orEmpty()
        require(path.matches(Regex("""/[A-Za-z0-9_/-]+"""))&&!path.contains("//"))
        require(if(host.endsWith("bauhaus.fi"))path.trim('/').matches(Regex("[A-Za-z0-9]+(?:-[A-Za-z0-9]+){2,}"))
            else path.startsWith("/tuote/")&&path.trim('/').substringAfter('/').isNotBlank())
        return "https://"+host+path
    }
    fun redirect(start:String,next:String):String{
        val a=URI(normalize(start));val b=URI(normalize(next))
        require(a.host.removePrefix("www.")==b.host.removePrefix("www."))
        require(a.path.trimEnd('/')==b.path.trimEnd('/'))
        return b.toASCIIString()
    }
    fun parse(url:String,kind:CatalogKind,html:String,id:String):CatalogMaterial{
        val page=normalize(url)
        require(html.length in 1..4_000_000)
        val d=Jsoup.parse(html,page)
        val name=d.select("h1").map{it.text().trim()}.filter{it.isNotBlank()}.distinct().singleOrNull()?:error("Missing unique product title")
        val fields=mutableMapOf<String,MutableSet<String>>()
        fun add(k:String,v:String){
            val key=MaterialLabelParser.normalized(k)
            val value=v.trim().replace('\u00a0',' ')
            if(key.isNotBlank()&&value.length in 1..160)fields.getOrPut(key){linkedSetOf()}.add(value)
        }
        for(row in d.select("tr")){
            val cells=row.children().filter{it.tagName() in setOf("th","td")}
            if(cells.size==2)add(cells[0].text(),cells[1].text())
        }
        for(dt in d.select("dt"))dt.nextElementSibling()?.takeIf{it.tagName()=="dd"}?.let{add(dt.text(),it.text())}
        fun field(vararg keys:String)=keys.flatMap{fields[MaterialLabelParser.normalized(it)].orEmpty()}.distinct().singleOrNull().orEmpty()
        val brand=field("Tuotemerkki","Valmistaja","Brand","Manufacturer").take(100)
        val article=field("Tuotenumero","Tuotekoodi","SKU","Article number").take(40)
        val codes=listOf("EAN","GTIN","EAN-koodi","Viivakoodi","GTIN-13").flatMap{fields[MaterialLabelParser.normalized(it)].orEmpty()}.distinct()
        val barcode=codes.singleOrNull()?.takeIf{MaterialLabelParser.gtin(it)!=null}.orEmpty()
        // Require independent product evidence, not merely a title or a plausible URL.
        require(barcode.isNotBlank()||article.isNotBlank()&&brand.isNotBlank())
        val expectedKind=when(kind){
            CatalogKind.PAINT->Regex("maali|paint|färg|farbe",RegexOption.IGNORE_CASE)
            CatalogKind.PRIMER->Regex("pohjamaali|primer|grundfärg|grundierung",RegexOption.IGNORE_CASE)
            CatalogKind.TILE->Regex("laatta|tile|klinker|fliese",RegexOption.IGNORE_CASE)
            CatalogKind.PARQUET->Regex("parketti|parquet|parkett",RegexOption.IGNORE_CASE)
            CatalogKind.LAMINATE->Regex("laminaatti|laminate|laminat",RegexOption.IGNORE_CASE)
            CatalogKind.VINYL->Regex("vinyyli|vinyl",RegexOption.IGNORE_CASE)
            CatalogKind.WALLPAPER->Regex("tapetti|wallpaper|tapet",RegexOption.IGNORE_CASE)
            CatalogKind.WATERPROOFING->Regex("vedenerist|waterproof|laasti|grout|siliko|silicone|primer|pohjust|kiinnitys|sauma|manset|nauha",RegexOption.IGNORE_CASE)
        }
        require(expectedKind.containsMatchIn(name))
        val explicitRates=d.select("li").map{it.text().trim()}.filter{it.length<=160&&Regex("^(Riittoisuus|Coverage|Menekki|Consumption)\\s*:",RegexOption.IGNORE_CASE).containsMatchIn(it)}.distinct().singleOrNull().orEmpty()
        val label=listOf(name,field("Koko","Mitat","Size","Dimensions"),field("Pakkauksen koko","Package size"),
            field("Riittoisuus","Coverage"),field("Menekki","Consumption"),explicitRates,
            field("Kappaletta pakkauksessa","Pieces per pack").let{if(it.matches(Regex("""\d+""")))"$it pcs/pack" else it},
            field("Raportti","Pattern repeat").let{if(it.isBlank())"" else "rapport: "+it},
            field("Kuvion siirtymä","Pattern offset").let{if(it.isBlank())"" else "offset: "+it}).filter{it.isNotBlank()}.joinToString("\n")
        val facts=MaterialLabelParser.parse(label,kind)
        return CatalogMaterial(id,kind,(name+if(article.isBlank())"" else " · "+article).take(120),brand,barcode,
            width=facts.width,length=facts.length,pack=facts.pack,volume=facts.volume,rate=facts.rate,
            repeat=if(kind==CatalogKind.WALLPAPER)facts.repeat else "0",
            offset=if(kind==CatalogKind.WALLPAPER)facts.offset else "0",
            sourceUrl=page,wetUnit=facts.wetUnit)
    }
}
