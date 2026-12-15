package fi.vladi.renovateit.math

import org.jsoup.Jsoup
import java.util.UUID

object SelectedProductSpecs{
    private fun norm(s:String)=MaterialLabelParser.normalized(s)
    private val widthKeys="width|board width|plank width|roll width|leveys|laudan leveys|rullan leveys|tapetin leveys|breite|rollenbreite|bredd|rullbredd|bredde|laius|rulli laius|paani laius|toote laius|largeur|largeur du rouleau|anchura|ancho|ancho del rollo|larghezza|szerokosc|szerokosc produktu|product width|szerokosc rolki|plotis|platums|ширина|ширина рулона|tuotteen leveys|laatan leveys|paneelin leveys|leveys tuotteelle|ширина изделия|breedte|largura".split('|').toSet()
    private val lengthKeys="length|board length|plank length|roll length|pituus|laudan pituus|rullan pituus|tapettirullan pituus|lange|rollenlange|langd|rullangd|laengd|lengde|pikkus|rulli pikkus|toote pikkus|toote sugavus|longueur|longueur du rouleau|longitud|largo|lunghezza|dlugosc|dlugosc produktu|product length|dlugosc rolki|ilgis|garums|длина|длина рулона|tuotteen pituus|laatan pituus|paneelin pituus|длина изделия|lengte|comprimento".split('|').toSet()
    private val thicknessKeys=setOf("paksuus","paksus","thickness","starke","dicke","tjocklek","grubosc")
    private val areaKeys="pakis|pakkauksessa|paketissa|deckflache pro paket|package area|area per pack|coverage per pack|coverage per package|m2 per pack|pack coverage|pakkauksen pinta ala|pinta ala pakkauksessa|m2 paketissa|m2 pakkaus|pakkauskoko|pakkauskoko m2|myyntipakkaus|flache pro paket|paketinhalt|m2 pro paket|m2 per forpackning|yta per paket|m2 per pakke|pindala pakis|pakendi suurus|kogus pakendis m2|surface par paquet|surface par colis|contenance de la boite|pokrycie|powierzchnia w opakowaniu|square feet per case|sq ft per case|coverage|m2 por caja|superficie per confezione|m2 w paczce|powierzchnia opakowania|plotas pakuoteje|platiba iepakojuma|площадь упаковки|м2 в упаковке|pakkauksen peittoala|paketin pinta ala|neliota pakkauksessa|m2 per pakkaus|m2 per pakket|area por embalagem".split('|').toSet()
    private val countKeys="pieces per pack|boards per pack|planks per pack|quantity per pack|kappaletta pakkauksessa|kpl pakkaus|lautoja pakkauksessa|kpl pkt|stuck pro paket|dielen pro paket|antal per forpackning|brador per paket|tk pakendis|kogus pakendis tk|pieces par paquet|piezas por caja|nombre de lames ou dalles dans le pack|nombre de lames par paquet|liczba sztuk w opakowaniu|case quantity|pezzi per confezione|sztuk w opakowaniu|vnt pakuoteje|gab iepakojuma|штук в упаковке|досок в упаковке|kappalemaara pakkauksessa|kpl pakkauksessa|laattoja pakkauksessa|aantal per verpakking|pecas por embalagem".split('|').toSet()
    private val repeatKeys="pattern repeat|repeat|rapport|rapporthohe|raportti|kuviokohdistus|kuvion toisto|kohdistus|musterrepeat|musterrapport|monsterrapport|musteri kordus|mustri kordus|mustrisamm|raccord|rapport du motif|repeticion del patron|rapporto|raport|ра́ппорт|раппорт|повтор рисунка".split('|').map(::norm).toSet()
    private val offsetKeys="pattern offset|offset|drop|kuvion siirtyma|siirtyma|versatz|forskjutning|forskyvning|nihke|decalage|desplazamiento|sfalsamento|przesuniecie|смещение|смещение рисунка".split('|').toSet()
    private val sizeKeys="size|format|dimensions|board dimensions|roll dimensions|mitat|koko|rollenmass|rollenmasse|rullakoko|rullan mitat|rullan koko|abmessungen|masse|matt|moodud|dimensions du rouleau|medidas|dimensioni|wymiary|размер|размер рулона".split('|').toSet()
    private val matchKeys="pattern match|match type|kohdistus|kuviokohdistus|tasakohdistus|vuorokohdistus|ansatz|musteransatz|musteranschluss|musterpassung|passning|monsterpassning|mustri sobitamine|mustripaigutus|raccord|type de raccord|tipo de raccord|dopasowanie|подгонка|тип подгонки".split('|').toSet()
    private val all=widthKeys+lengthKeys+thicknessKeys+areaKeys+countKeys+repeatKeys+offsetKeys+sizeKeys+matchKeys
    private fun key(raw:String):String{
        val full=norm(raw.replace('²','2'))
        return if(full in all)full else full.replace(Regex("""\s+(?:(?:en|w)\s+)?(?:mm|cm|m|m2|in|inch(?:es)?|ft|ft2|sq ft)$"""),"").trim()
    }
    private fun unique(values:List<String>)=values.filter{it.isNotBlank()}.distinct().singleOrNull().orEmpty()
    fun read(url:String,kind:CatalogKind,html:String,visible:String,id:String=UUID.randomUUID().toString(),expectedBarcode:String="",currency:String="EUR",quantityOne:Boolean=false,conflicts:MutableSet<String> = mutableSetOf()):CatalogMaterial{
        val page=SharedProductLink.normalize(url)
        require(html.length<=4_000_000&&visible.length<=100000)
        val d=Jsoup.parse(html,page)
        val title=d.select("h1").map{it.text().trim()}.filter{it.isNotBlank()}.distinctBy(::norm).singleOrNull()?:error("No unique heading")
        val fields=mutableMapOf<String,MutableList<String>>()
        fun add(k:String,v:String){
            val n=key(k)
            if(n !in all||v.isBlank()||v.length>150)return
            val unit=Regex("""(?i)(?:\((?:(?:en|w)\s+)?(mm|cm|m|m²|m2|in\.?|inch(?:es)?|ft\.?|ft²|ft2|sq\.?\s*ft\.?)\)|\s+(mm|cm|m|m²|m2|in\.?|inches|ft\.?|ft²|ft2))\s*$""").find(k)?.let{it.groupValues[1].ifBlank{it.groupValues[2]}}
                ?: if(n in setOf("square feet per case","sq ft per case"))"ft²" else null
            val clean=v.trim().replace('\u00a0',' ')
            val value=if(unit!=null&&clean.matches(Regex("""\d+(?:[.,]\d+)?""")))clean+" "+unit else clean
            fields.getOrPut(n){mutableListOf()}.add(value.trim())
        }
        for(row in d.select("tr")){
            val cells=row.children().filter{it.tagName() in setOf("th","td")}
            if(cells.size==2)add(cells[0].text(),cells[1].text())
        }
        for(dt in d.select("dt"))dt.nextElementSibling()?.takeIf{it.tagName()=="dd"}?.let{add(dt.text(),it.text())}
        // Short adjacent label/value elements, including div-based specification tables.
        for(el in d.select("div,span,li,p")){
            val line=el.ownText().trim()
            val sep=line.indexOf(':')
            if(sep in 1..80)add(line.substring(0,sep),line.substring(sep+1))
            if(key(line) in all&&el.childrenSize()==0)el.nextElementSibling()?.let{add(line,it.text())}
        }
        val lines=visible.lineSequence().map{it.trim()}.filter{it.isNotBlank()}.take(2500).toList()
        val end=lines.indexOfFirst{norm(it) in setOf("similar products","related products","recommended products","samankaltaiset tuotteet","suosittelemme","muut ostivat myos","ahnliche produkte","sarnased tooted","produits similaires","productos relacionados","похожие товары")}
        val main=if(end>=0)lines.take(end)else lines
        // A few explicit description formats used by European stores. Never scan shipping or unrelated generic dimensions.
        for(line in main){
            val text=line.take(1000)
            if(kind==CatalogKind.WALLPAPER){
                Regex("""(?i)\b(?:versetzten\s+(?:ansatzes|rapports)|versetzter\s+rapport)\s+von\s+(\d+(?:[.,]\d+)?\s*/\s*\d+(?:[.,]\d+)?\s*(?:mm|cm|m))\b""").findAll(text).forEach{add("pattern repeat",it.groupValues[1])}
                Regex("""(?i)\brapport\s+von\s+(\d+(?:[.,]\d+)?\s*(?:mm|cm|m))\s+mit\s+geradem\s+ansatz\b""").findAll(text).forEach{add("pattern repeat",it.groupValues[1]);add("pattern match","gerader ansatz")}
                Regex("""(?i)\bversetzter\s+ansatz\s+(\d+(?:[.,]\d+)?\s*/\s*\d+(?:[.,]\d+)?\s*(?:mm|cm|m))\b""").findAll(text).forEach{add("pattern repeat",it.groupValues[1])}
                Regex("""(?i)\brapport\s+(?:von\s+)?(\d+(?:[.,]\d+)?\s*/\s*\d+(?:[.,]\d+)?\s*(?:mm|cm|m))\b""").findAll(text).forEach{add("pattern repeat",it.groupValues[1])}
                // Finnish retailers may put the repeat and match type only in the description.
                Regex("""(?i)\b(?:tapetin\s+)?kuviokorkeus\s+(?:on\s+)?(\d+(?:[.,]\d+)?\s*(?:mm|cm|m))\b""").findAll(text).forEach{add("pattern repeat",it.groupValues[1])}
                // A standalone affirmative sentence is safe; an optional free/offset installation is not.
                if(Regex("""(?i)(?:^|[.!?]\s+)vapaa kohdistus\s*(?:[.!?]|$)""").containsMatchIn(text))add("pattern match","vapaa kohdistus")
                Regex("""(?i)(?:mustri kordus|mustrisamm)\s*[:=]?\s*(\d+(?:[.,]\d+)?\s*/\s*\d+(?:[.,]\d+)?\s*(?:mm|cm|m))\b""").findAll(text).forEach{add("mustri kordus",it.groupValues[1])}
                Regex("""(?i)(?:paani|rulli)\s+laius\s+(?:on\s+)?(\d+(?:[.,]\d+)?\s*(?:mm|cm|m))\b""").findAll(text).forEach{add("paani laius",it.groupValues[1])}
                Regex("""(?i)(?:rulli pikkus|rullis)\s+(?:on\s+)?(\d+(?:[.,]\d+)?\s*(?:mm|cm|m))\b""").findAll(text).forEach{add("rulli pikkus",it.groupValues[1])}
                Regex("""(?i)mustri jätkamine\s+(?:kohakuti|otse)\s*\(mustrisamm\s+(\d+(?:[.,]\d+)?\s*(?:mm|cm|m))\)""").findAll(text).forEach{add("tasakohdistus",it.groupValues[1])}
            }else if(kind in setOf(CatalogKind.PARQUET,CatalogKind.LAMINATE,CatalogKind.VINYL,CatalogKind.TILE)){
                Regex("""(?i)(?:(?:parketi|laudparketi)\s+mõõtmed\s+on|(?:laminaatparkett|vinüülparkett|laudparkett|parkett)\s+on\s+mõõtmetega)\s+(\d+(?:[.,]\d+)?\s*(?:mm|cm|m)?\s*[x×]\s*\d+(?:[.,]\d+)?\s*(?:mm|cm|m))\b""").findAll(text).forEach{add("moodud",it.groupValues[1])}
                Regex("""(?i)(?:pakendis|pakis)\s+(?:on\s+)?(\d{1,5})\s+paneeli\s+ehk\s+(\d+(?:[.,]\d+)?\s*m[²2])""").findAll(text).forEach{add("tk pakendis",it.groupValues[1]);add("pindala pakis",it.groupValues[2])}
                Regex("""(?i)paketinhalt\s+von\s+(\d{1,5})\s+stück\s+entspricht\s+(\d+(?:[.,]\d+)?\s*m[²2])""").findAll(text).forEach{add("stuck pro paket",it.groupValues[1]);add("flache pro paket",it.groupValues[2])}
            }
        }
        for(i in main.indices){
            val line=main[i];val sep=line.indexOf(':')
            if(sep in 1..80)add(line.substring(0,sep),line.substring(sep+1))
            if(i+1<main.size&&key(line) in all)add(line,main[i+1])
        }
        fun values(keys:Set<String>)=keys.flatMap{fields[it].orEmpty()}
        fun dim(keys:Set<String>,field:String):String{
            val candidates=values(keys).map(RetailPackage::dimension).filter{it.isNotBlank()}.distinct()
            if(candidates.size>1)conflicts.add(field)
            return candidates.singleOrNull().orEmpty()
        }
        val paper=kind==CatalogKind.WALLPAPER
        val board=kind in setOf(CatalogKind.TILE,CatalogKind.PARQUET,CatalogKind.LAMINATE,CatalogKind.VINYL)
        require(board||paper)
        val facts=MaterialLabelParser.parse((listOf(title)+values(sizeKeys)).joinToString("\n"),kind)
        // Wallpaper dimensions may be printed length first. Normalize the only
        // plausible roll orientation; for boards retain explicit named dimensions.
        val plank=kind in setOf(CatalogKind.PARQUET,CatalogKind.LAMINATE,CatalogKind.VINYL)
        val first=facts.width.toBigDecimalOrNull();val second=facts.length.toBigDecimalOrNull()
        // Flooring dimensions in unlabelled pairs are conventionally length × width or the reverse.
        // Named dimensions always take precedence; do not reorder tiles.
        val pairs=if(first!=null&&second!=null&&((paper&&first>java.math.BigDecimal("3000")&&second<java.math.BigDecimal("2000"))||(plank&&first>second)))facts.length to facts.width else facts.width to facts.length
        val width=if(values(widthKeys).isNotEmpty())dim(widthKeys,"width")else pairs.first
        val length=if(values(lengthKeys).isNotEmpty())dim(lengthKeys,"length")else pairs.second
        val areas=values(areaKeys).map(RetailPackage::area).filter{it.isNotBlank()}.map{it.replace(',','.')}.distinct()
        val area=if(areas.isNotEmpty())unique(areas)else if(java.net.URI(page).host.removePrefix("www.")=="bauhaus.fi")RetailPackage.bauhausArea(visible,quantityOne)else ""
        val directValues=values(countKeys).map{v->Regex("""(?i)^\s*(\d{1,5})\s*(?:pcs|pieces|kpl|tk|st|stk|szt|шт|stück|vnt|gab)?\.?\s*$""").matchEntire(v)?.groupValues?.get(1)?.takeIf{(it.toIntOrNull()?:0) in 1..100000}.orEmpty()}.filter{it.isNotBlank()}.distinct()
        val direct=directValues.singleOrNull().orEmpty()
        val conflictingPack=directValues.size>1 || areas.size>1 || direct.isNotBlank() && RetailPackage.agrees(width,length,area,direct)==false
        if(board && conflictingPack)conflicts.addAll(listOf("pack","packAreaM2"))
        val pack=if(board && "pack" !in conflicts)direct.ifBlank{facts.pack} else ""
        val packArea=if(board && "packAreaM2" !in conflicts)RetailPackage.validArea(area) else ""
        val thickness=if(board)dim(thicknessKeys,"thicknessMm") else ""
        fun paperDimensions(keys:Set<String>):List<String> = values(keys).map{v->
            if(v.trim().matches(Regex("""0(?:[.,]0+)?(?:\s*(?:mm|cm|m))?""",RegexOption.IGNORE_CASE)))"0" else RetailPackage.dimension(v)
        }.filter{it.isNotBlank()}.distinct()
        val match=values(matchKeys).map(::norm).distinct()
        val free=match.isNotEmpty()&&match.all{it in setOf("vapaa","vapaa kohdistus","free match","free","no match","random match","ansatzfrei","ohne ansatz","ansatzlos","utan passning","vaba","sans raccord","sin raccord","без подгонки","без раппорта")}
        val straightValues=paperDimensions(setOf("tasakohdistus"))
        val straight=straightValues.singleOrNull().orEmpty()
        val straightMatch=match.any{it in setOf("gerader ansatz","straight match","tasakohdistus","otse paigutus")} &&
            match.none{it in setOf("versetzter ansatz","offset match","vuorokohdistus","nihkega paigutus")}
        val pairsFound=values(repeatKeys+matchKeys).mapNotNull{v->
            val m=Regex("""(?i)^\s*(\d+(?:[.,]\d+)?)\s*/\s*(\d+(?:[.,]\d+)?)\s*(mm|cm|m)\s*$""").matchEntire(v)?:return@mapNotNull null
            val a=RetailPackage.dimension(m.groupValues[1]+" "+m.groupValues[3]);val b=if(m.groupValues[2].replace(',','.').toBigDecimal().signum()==0)"0" else RetailPackage.dimension(m.groupValues[2]+" "+m.groupValues[3])
            if(a.isNotBlank()&&b.isNotBlank()&&b.toBigDecimal()<a.toBigDecimal())a to b else null
        }.distinct()
        val repeats=(paperDimensions(repeatKeys)+straightValues+pairsFound.map{it.first}).distinct()
        val offsets=(paperDimensions(offsetKeys)+pairsFound.map{it.second}).distinct()
        val separateRepeat=repeats.singleOrNull().orEmpty()
        val separateOffset=offsets.singleOrNull().orEmpty()
        val repeatConflict=repeats.size>1||free&&repeats.any{it!="0"}
        val offsetConflict=offsets.size>1||(free||straightMatch||straight.isNotBlank())&&offsets.any{it!="0"}||
            separateOffset.isNotBlank()&&separateRepeat.isNotBlank()&&separateOffset!="0"&&separateOffset.toBigDecimal()>=separateRepeat.toBigDecimal()
        if(paper&&repeatConflict)conflicts.add("repeat")
        if(paper&&(offsetConflict||repeatConflict))conflicts.add("offset")
        val explicitRepeat=if(repeatConflict)"" else separateRepeat
        val explicitOffset=if(offsetConflict)"" else separateOffset
        val repeat=if(!paper)"0" else if(repeatConflict)"" else if(free&&explicitRepeat.isBlank()&&explicitOffset.isBlank())"0" else explicitRepeat.ifBlank{straight}
        val offset=if(!paper)"0" else if(offsetConflict||repeatConflict)"" else explicitOffset.ifBlank{if(repeat=="0"||straight.isNotBlank()&&repeat==straight||straightMatch&&repeat.isNotBlank())"0"else ""}
        require(width.isNotBlank()||length.isNotBlank()||pack.isNotBlank()||packArea.isNotBlank()||thickness.isNotBlank()||repeat.isNotBlank()&&paper)
        // No guessed identity. A scanned GTIN must be confirmed by another parser.
        require(expectedBarcode.isBlank())
        return CatalogMaterial(id,kind,title.take(120),width=width,length=length,pack=pack,packAreaM2=packArea,thicknessMm=thickness,repeat=repeat,offset=offset,sourceUrl=page,currency=currency)
    }
}
