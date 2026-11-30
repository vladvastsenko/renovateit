package fi.vladi.renovateit.tiles

/** A confirmed colour-name/code pairing, not a technical system approval or exact RGB match. */
data class GroutFamily(val brand:String,val grout:String,val silicone:String,val groutSource:String,val siliconeSource:String,val chart:String,val colours:List<String>,val key:String=brand)
data class GroutChoice(val brand:String,val colour:String)
object GroutCatalogue {
    val families=listOf(
        GroutFamily("Kiilto","Kiilto Pro Tile grout","Kiilto Pro Sanitary Silicone","https://www.kiilto.fi/tuote/kiilto-pro-tile-grout/","https://www.kiilto.fi/tuote/kiilto-pro-sanitary-silicone/","https://www.kiilto.fi/rakentaminen/dokumenttipankki/varikartat/",listOf("10 Traffic white","11 Linen","28 Sand","29 Light beige","34 Dark sand","37 Burgundy brown","38 Ground brown","39 Marble white","40 Concrete","41 Stone","42 Steel","43 Pearl","44 Iron","46 Silver","47 Charcoal grey","48 Antracite","50 Graphite black","52 Warm taupe","63 Smoke green","81 Khaki brown")),
        GroutFamily("Mapei","Ultracolor Plus","Mapesil AC","https://www.mapei.com/de/de-de/produkte-und-loesungen/alle-produkte/produktdetails/ultracolor-plus-flexfuge-schnell","https://www.mapei.com/it/en/products-and-solutions/products/detail/mapesil-ac","https://www.mapei.com/de/de-de/tools-und-downloads/tools/farbige-fugenmoertel-und-dichtstoffe",listOf("100 White","110 Manhattan 2000","111 Silver Grey","113 Cement Grey","114 Anthracite","130 Jasmine","132 Beige 2000")),
        GroutFamily("ARDEX","ARDEX G10","ARDEX SE","https://ardex.fi/product/ardex-g-10/","https://ardex.fi/product/ardex-se/","https://ardex.fi/product/ardex-g-10/",listOf("antrasiitti","bahamabeige","balinruskea","basaltti","harmaa","harmaanruskea","hiekanharmaa","hiekkabeige","hopeanharmaa","jasmin","jurabeige","kivenharmaa","pergamon","sementinharmaa","siena","tummanruskea","vaaleanharmaa")),
        GroutFamily("SCHÖNOX","SCHÖNOX SF DESIGN","SCHÖNOX ES","https://www.schonox.com/fi/tuotteet/?p=5633&pc=524","https://www.schonox.com/fi/tuotteet/?p=3011&pc=529","https://www.schonox.com/fi/serviceplus/saumalaastin-varivalitsin/",listOf("white","silvergrey","manhattan","grey","sandgrey","platinum grey","darkgrey","graphite","jasmine","sandstone","jurabeige","caramel","havanna")),
        GroutFamily("Weber","weber classic grout","weber neutral silicone","https://www.fi.weber/Color-cards/laatoitus/weber-classic-grout-saumalaasti-seinat","https://www.fi.weber/Color-cards/laatoitus/weber-neutralspecial-silicone-silikoni-mallit","https://www.fi.weber/varimaailma/varikartat-laatoitus",listOf("11 White","12 Marble","13 Silver grey","14 Smoke","15 Concrete grey","16 Grey","17 Medium grey","18 Dark grey","19 Anthracite","20 Graphite","24 Nude","26 Sand")),
        GroutFamily("Weber","weber rapid grout","weber neutral silicone","https://www.fi.weber/Color-cards/laatoitus/weber-rapid-grout-saumalaasti-lattiat","https://www.fi.weber/Color-cards/laatoitus/weber-neutralspecial-silicone-silikoni-mallit","https://www.fi.weber/Color-cards/laatoitus/weber-rapid-grout-saumalaasti-lattiat",listOf("12 Marble","13 Silver grey","14 Smoke","15 Concrete grey","16 Grey","17 Medium grey","18 Dark grey","19 Anthracite","20 Graphite","24 Nude","26 Sand","35 Khaki","36 Mocca","37 Chocolate","40 Mahogany"),"Weber rapid grout")
    )
    fun family(choice:GroutChoice):GroutFamily = requireNotNull(families.singleOrNull{it.key==choice.brand && choice.colour in it.colours})
    fun choice(brand:String,colour:String)=GroutChoice(brand,colour).also{family(it)}
    fun encode(choice:GroutChoice):String {
        family(choice)
        return choice.brand+"|"+choice.colour
    }
    fun decode(raw:String):GroutChoice {
        require(raw.length<=200)
        val a=raw.split('|');require(a.size==2)
        return choice(a[0],a[1])
    }
    fun siliconeFor(choice:GroutChoice):String = family(choice).let{if(choice.brand=="Weber" && choice.colour=="11 White")"weber special silicone" else it.silicone}
    fun labels(choice:GroutChoice):List<String> {
        val f=family(choice)
        return listOf(f.grout+" · "+choice.colour,siliconeFor(choice)+" · "+choice.colour)
    }
}
