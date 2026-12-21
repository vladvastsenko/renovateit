package fi.vladi.renovateit.math

import org.jsoup.Jsoup
import java.net.URI
import java.util.Locale

/** Import only one explicitly selected public product page. No scraping search
 * engines, cookies, account, API key, background crawl, or arbitrary hosts. */
object RetailProductSource{
    fun normalize(input:String):String{
        require(input.length in 1..2048)
        val u=URI(input.trim())
        val host=requireNotNull(u.host).lowercase(Locale.ROOT)
        require(u.scheme=="https"&&u.userInfo==null&&u.port==-1)
        val shop=requireNotNull(EuropeanRetailers.importShop(host))
        val path=u.rawPath.orEmpty()
        require(path.matches(Regex("""/[A-Za-z0-9_./-]+"""))&&!path.contains("//")&&path.split('/').none{it=="."||it==".."})
        require(EuropeanRetailers.productPath(shop,path))
        return "https://"+host+path
    }
    fun redirect(start:String,next:String):String{
        val a=URI(normalize(start));val b=URI(normalize(next))
        require(a.host.removePrefix("www.")==b.host.removePrefix("www."))
        require(a.path.trimEnd('/')==b.path.trimEnd('/'))
        return b.toASCIIString()
    }
    fun parse(url:String,kind:CatalogKind,html:String,id:String,expectedBarcode:String="",visible:String="",quantityOne:Boolean=false):CatalogMaterial=
        parsePage(normalize(url),kind,html,id,expectedBarcode,visible,quantityOne,"EUR")

    /** Generic on-device fallback: the user already opened this page.
     * Never use this entry point to authorize an HTTP request. */
    fun parseRendered(url:String,kind:CatalogKind,html:String,id:String,expectedBarcode:String="",visible:String="",currency:String="EUR"):CatalogMaterial=
        parsePage(SharedProductLink.normalize(url),kind,html,id,expectedBarcode,visible,false,currency)

    private fun parsePage(page:String,kind:CatalogKind,html:String,id:String,expectedBarcode:String,visible:String,quantityOne:Boolean,currency:String):CatalogMaterial{
        val host=URI(page).host.removePrefix("www.")
        val shop=EuropeanRetailers.shops.singleOrNull{it.domain==host}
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
        // Accept complete short label/value fields, never a number from a search snippet.
        for(el in d.select("li, p, span, div")){
            val line=el.ownText().trim().replace('\u00a0',' ')
            val colon=line.indexOf(':')
            if(colon in 1..60&&line.length<=220)add(line.substring(0,colon),line.substring(colon+1))
        }
        val scope=d.select("[itemscope][itemtype]").filter{it.attr("itemtype").split(' ').any{v->v in setOf("https://schema.org/Product","http://schema.org/Product")}}.singleOrNull()
        if(scope!=null){
            fun property(key:String,field:String){
                for(el in scope.select("[itemprop=$key]")){
                    // Avoid properties from nested/recommended products.
                    val owner=el.parents().firstOrNull{it.hasAttr("itemscope")&&it.attr("itemtype").endsWith("/Product")}
                    if(owner!=scope)continue
                    val value=el.attr("content").ifBlank{el.text()}
                    add(field,value)
                }
            }
            property("gtin","GTIN");property("gtin8","GTIN");property("gtin12","GTIN");property("gtin13","GTIN");property("gtin14","GTIN")
            property("sku","SKU")
        }
        // Some storefronts render technical labels in divs instead of table cells.
        val lines=visible.lineSequence().map{it.trim()}.filter{it.isNotBlank()}.take(2500).toList()
        val start=lines.indexOfFirst{MaterialLabelParser.normalized(it) in setOf("tekniset tiedot","technical specifications","technical data","tehnilised andmed","technische daten","teknisk information","tekniska data")}
        if(start>=0){
            val block=lines.drop(start+1).take(160).takeWhile{MaterialLabelParser.normalized(it) !in setOf("arvostelut","tuotetiedot","ohjeet ja liitteet","samankaltaiset tuotteet","muut ostivat myos","reviews","product description","similar products")}
            val keys=setOf("ean","gtin","tuotenumero","tuotekoodi","tuotenimi","tuotemerkki","valmistaja","mitat","leveys","pituus","pakkauksen koko","kappaletta pakkauksessa","pinta ala pakkauksessa","pakkauksen pinta ala","m2 paketissa","pakkauskoko","riittoisuus","menekki","tilavuus","width","length","size","pieces per pack","package area","coverage","volume","brand","sku","tootekood","laius","pikkus","moodud","tk pakendis","katvus","maht")
            for(i in block.indices){
                val row=block[i].split(Regex("[\\t|]"),limit=2)
                if(row.size==2&&MaterialLabelParser.normalized(row[0]) in keys)add(row[0],row[1])
                else if(i+1<block.size&&MaterialLabelParser.normalized(block[i]) in keys&&MaterialLabelParser.normalized(block[i+1]) !in keys)add(block[i],block[i+1])
            }
        }
        fun field(vararg keys:String)=keys.flatMap{fields[MaterialLabelParser.normalized(it)].orEmpty()}.distinct().singleOrNull().orEmpty()
        val brand=field("Tuotemerkki","Valmistaja","Brand","Brand Name","Manufacturer","Marke","Hersteller","Marque du produit","Marque","Marca del producto","Marca","Marka produktu","Marka","Varumärke","Märke","Mærke","Merke","Kaubamärk","Tootja","Prekės ženklas","Zīmols").take(100)
        val article=field("Tuotenumero","Tuotekoodi","SKU","Article number","Product code","Artikelnummer","Artikelnr","Référence","Referencia","Numer artykułu","Kod produktu","Tootekood","Varenummer","Varenr").ifBlank{
            when(EuropeanRetailers.importShop(URI(page).host)?.takeIf{EuropeanRetailers.productPath(it,URI(page).path)}?.importRoute){
                "obi"->URI(page).path.split("/")[2]
                "bauhof"->URI(page).path.split("/")[3]
                "wickes"->URI(page).path.trimEnd('/').substringAfterLast("/")
                else->if(shop?.importRoute?.startsWith("leroy")==true&&EuropeanRetailers.productPath(shop,URI(page).path))URI(page).path.substringBeforeLast(".html").substringAfterLast("-") else ""
            }
        }.take(40)
        val codes=listOf("EAN","EAN(s)","GTIN","EAN-koodi","Viivakoodi","GTIN-13","EAN-Code","EAN-nr","EAN-nummer","Streckkod","Vöötkood","Code EAN","Código EAN","Kod EAN").flatMap{fields[MaterialLabelParser.normalized(it)].orEmpty()}.distinct()
        val barcode=ProductBarcode.resolve(codes,expectedBarcode)
        // Require independent product evidence, not merely a title or a plausible URL.
        require(barcode.isNotBlank()||article.isNotBlank()&&brand.isNotBlank())
        val expectedKind=when(kind){
            CatalogKind.PAINT->Regex("maali|paint|färg|farbe|peinture|emulsion|pintura|farba|vernice|pittura|värv|krāsa|dažai|maling|maling|tinta",RegexOption.IGNORE_CASE)
            CatalogKind.PRIMER->Regex("pohjamaali|primer|grundfärg|grundierung|sous-couche|imprimación|grunt|podkładow|imprimatura|krunt|grundmaling|primário",RegexOption.IGNORE_CASE)
            CatalogKind.TILE->Regex("laatta|tile|klinker|fliese|carrelage|azulejo|baldosa|płytk|piastrell|plaat|flis|flise|plytel|flīz",RegexOption.IGNORE_CASE)
            CatalogKind.PARQUET->Regex("parketti|parquet|parkett|parket|parkiet|parchet",RegexOption.IGNORE_CASE)
            CatalogKind.LAMINATE->Regex("laminaatti|laminate|laminat|stratifié|laminado|laminowan|lamineeritud",RegexOption.IGNORE_CASE)
            CatalogKind.VINYL->Regex("vinyyli|vinyl|vinyle|vinilo|vinil|winyl",RegexOption.IGNORE_CASE)
            CatalogKind.WALLPAPER->Regex("tapetti|wallpaper|tapet|papier peint|papel pintado|tapeta|carta da parati|tapeet",RegexOption.IGNORE_CASE)
            CatalogKind.PANELING->error("Enter the working board width manually")
            CatalogKind.WATERPROOFING->Regex("vedenerist|waterproof|laasti|grout|siliko|silicone|primer|pohjust|kiinnitys|sauma|manset|nauha|abdichtung|fliesenkleber|fugenmörtel|étanchéité|mortier|imperméabil|impermeabil|adhesivo|hydroizol|zapraw|silikon|hüdroisol|segu",RegexOption.IGNORE_CASE)
        }
        require(expectedKind.containsMatchIn(name))
        // Units explicitly printed in a table heading can be applied to a scalar cell.
        // Never use the site's generic paint calculator or shipping dimensions.
        fun scalarWithUnit(unit:String,vararg keys:String):String{
            val value=field(*keys)
            return if(value.matches(Regex("""\d+(?:[.,]\d+)?""")))value+" "+unit else value
        }
        val tableVolume=scalarWithUnit("L","Capacité (en L)","Capacidad (en l)","Pojemność (w l)","Volym (l)","Inhalt (l)","Gebindegröße (l)","Tilavuus (l)","Maht (l)")
        val tableRate=scalarWithUnit("m²/L","Rendement (en m²/l)","Rendement (m²/l)","Rendimiento medio (m²/L)","Wydajność (w m²/l)","Wydajność (m²/L)","Ergiebigkeit (m²/l)","Täckförmåga (m²/l)")
        val separateVolume=if(shop?.importRoute=="bauhof"&&field("Pakendi suuruse ühik").equals("L",true))scalarWithUnit("L","Pakendi suurus")else ""
        val wickesCoverage=if(shop?.importRoute=="wickes"){
            val v=field("Coverage per Litre")
            if(v.matches(Regex("""(?i)\d+(?:[.,]\d+)?\s*m[²2]""")))v+"/L" else ""
        }else ""
        val explicitRates=d.select("li").map{it.text().trim()}.filter{it.length<=160&&Regex("^(Riittoisuus|Coverage|Menekki|Consumption)\\s*:",RegexOption.IGNORE_CASE).containsMatchIn(it)}.distinct().singleOrNull().orEmpty()
        val label=listOf(name,field("Koko","Mitat","Size","Dimensions","Maße","Abmessungen","Dimensiones","Wymiary","Mått","Mål","Mõõdud"),field("Pakkauksen koko","Pakkauskoko","Tilavuus","Package size","Volume","Gebindegröße","Contenance","Capacidad","Pojemność","Förpackningsstorlek","Pakendi suurus"),
            field("Riittoisuus","Coverage","Ergiebigkeit","Rendimiento","Wydajność","Täckförmåga","Katvus"),field("Menekki","Consumption","Verbrauch","Consommation","Consumo","Zużycie","Åtgång","Kulu"),explicitRates,tableVolume,tableRate,separateVolume,wickesCoverage,field("Coverage per litre","Coverage per liter"),
            field("Kappaletta pakkauksessa","Pieces per pack","Stück pro Paket","Stück pro Karton","Nombre de pièces par paquet","Nombre de lames ou dalles dans le pack","Nombre de lames par paquet","Piezas por caja","Sztuk w opakowaniu","Liczba sztuk w opakowaniu","Aantal per verpakking","Peças por embalagem","Pezzi per confezione","Штук в упаковке","Antal per förpackning","Tk pakendis").let{if(it.matches(Regex("""\d+""")))"$it pcs/pack" else it},
            field("Raportti","Pattern repeat","Rapport","Raccord","Rapport du motif","Raport","Mustri kordus").let{if(it.isBlank())"" else "rapport: "+it},
            field("Kuvion siirtymä","Pattern offset","Versatz","Décalage","Desplazamiento","Przesunięcie","Nihke").let{if(it.isBlank())"" else "offset: "+it}).filter{it.isNotBlank()}.joinToString("\n")
        val facts=MaterialLabelParser.parse(label,kind)
        val board=kind in setOf(CatalogKind.TILE,CatalogKind.PARQUET,CatalogKind.LAMINATE,CatalogKind.VINYL)
        // Product dimensions, not packed/shipping dimensions. Unit-bearing labels
        // are separate because some European shops print only a number in the cell.
        fun dimension(bare:List<String>, unitLabel:Map<String,List<String>>):String? {
            val options=linkedSetOf<String>()
            fun read(key:String,unit:String?){
                for(raw in fields[MaterialLabelParser.normalized(key)].orEmpty()){
                    val scalar=raw.matches(Regex("""\d+(?:[.,]\d+)?"""))
                    val value=if(scalar&&unit!=null) "$raw $unit" else raw
                    RetailPackage.dimension(value).takeIf{it.isNotBlank()}?.let(options::add)
                }
            }
            bare.forEach{read(it,"mm")}
            unitLabel.forEach{(unit,keys)->keys.forEach{read(it,unit)}}
            return if(options.isEmpty())null else options.singleOrNull().orEmpty()
        }
        val explicitWidth=if(board||kind==CatalogKind.WALLPAPER)dimension(
            listOf("Leveys","Rullan leveys","Roll width","Width","Product width","Breite","Bredd","Laius","Largeur","Anchura","Ancho","Szerokość","Szerokość produktu","Larghezza","Breedte","Largura","Ширина","Ширина изделия"),
            mapOf("cm" to listOf("Largeur (en cm)","Largeur (cm)","Ancho (cm)","Breedte (cm)","Breite (cm)","Szerokość (cm)","Ширина (см)"),
                "mm" to listOf("Largeur (en mm)","Largeur (mm)","Width (mm)","Breite (mm)","Szerokość (mm)","Ширина (мм)"),
                "m" to listOf("Largeur (en m)","Roll width (m)"))
         )else null
        val explicitLength=if(board||kind==CatalogKind.WALLPAPER)dimension(
            listOf("Pituus","Rullan pituus","Roll length","Length","Product length","Länge","Längd","Pikkus","Longueur","Longitud","Largo","Długość","Długość produktu","Lunghezza","Lengte","Comprimento","Длина","Длина изделия"),
            mapOf("cm" to listOf("Longueur (en cm)","Longueur (cm)","Largo (cm)","Longitud (cm)","Lengte (cm)","Länge (cm)","Długość (cm)","Длина (см)"),
                "mm" to listOf("Longueur (en mm)","Longueur (mm)","Length (mm)","Länge (mm)","Długość (mm)","Длина (мм)"),
                "m" to listOf("Longueur (en m)","Roll length (m)"))
         )else null
        // Separately named width/length beat ambiguous thickness × width × length titles.
        val width=explicitWidth ?: facts.width
        val length=explicitLength ?: facts.length
        val packageArea=if(board)RetailPackage.area(scalarWithUnit("m²","Pinta-ala pakkauksessa","Pakkauksen pinta-ala","Pakkauskoko (m²)","m² paketissa","Package area","Area per pack","Coverage per pack","Fläche pro Paket","Contenance de la boîte (en m²)","Surface par paquet (m²)","Powierzchnia w opakowaniu","Pokrycie","m² per förpackning","Pindala pakis")).ifBlank{
            if(shop?.domain=="bauhaus.fi")RetailPackage.bauhausArea(visible,quantityOne)else ""
        }else ""
        val publishedArea=if(board)RetailPackage.validArea(packageArea)else ""
        val consistent=RetailPackage.agrees(width,length,publishedArea,facts.pack)!=false
        val pack=if(consistent)facts.pack else ""
        val packArea=if(consistent)publishedArea else ""
        return CatalogMaterial(id,kind,(name+if(article.isBlank())"" else " · "+article).take(120),brand,barcode,
            width=width,length=length,pack=pack,packAreaM2=packArea,volume=facts.volume,rate=facts.rate,
            repeat=if(kind==CatalogKind.WALLPAPER)facts.repeat else "0",
            offset=if(kind==CatalogKind.WALLPAPER)facts.offset else "0",
            sourceUrl=page,wetUnit=facts.wetUnit,currency=when(shop?.country){"GB"->"GBP";"SE"->"SEK";"NO"->"NOK";"DK"->"DKK";"PL"->"PLN";"CZ"->"CZK";"CH"->"CHF";null->currency;else->"EUR"})
    }
}
