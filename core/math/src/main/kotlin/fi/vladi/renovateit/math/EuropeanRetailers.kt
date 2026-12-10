package fi.vladi.renovateit.math

/** Search shortcuts are independent of interface language and require no location permission.
 * Import is a separate allowlist of public product-page formats. */
data class EuropeanShop(val name:String,val domain:String,val country:String,val importRoute:String="")
object EuropeanRetailers{
    val shops=listOf(
        EuropeanShop("K-Rauta","k-rauta.fi","FI","fin"),EuropeanShop("BAUHAUS","bauhaus.fi","FI","bau"),EuropeanShop("STARK","stark-suomi.fi","FI","fin"),
        EuropeanShop("BAUHAUS","bauhaus.se","SE","bau"),EuropeanShop("HORNBACH","hornbach.se","SE","horn"),EuropeanShop("Byggmax","byggmax.se","SE"),
        EuropeanShop("BAUHAUS","bauhaus.dk","DK","bau"),EuropeanShop("Silvan","silvan.dk","DK"),EuropeanShop("STARK","stark.dk","DK"),
        EuropeanShop("BAUHAUS","bauhaus.no","NO","bau"),EuropeanShop("Obs BYGG","obsbygg.no","NO"),EuropeanShop("Montér","monter.no","NO"),
        EuropeanShop("Espak","espak.ee","EE","espak"),EuropeanShop("Bauhof","bauhof.ee","EE","bauhof"),EuropeanShop("K-Rauta","k-rauta.ee","EE"),
        EuropeanShop("DEPO","depo.lv","LV"),EuropeanShop("Kurši","kursi.lv","LV"),EuropeanShop("K-Senukai","ksenukai.lv","LV"),
        EuropeanShop("Senukai","senukai.lt","LT"),EuropeanShop("Moki Veži","mokivezi.lt","LT"),EuropeanShop("Ermitažas","ermitazas.lt","LT"),
        EuropeanShop("HORNBACH","hornbach.de","DE","horn"),EuropeanShop("BAUHAUS","bauhaus.info","DE","bauDe"),EuropeanShop("OBI","obi.de","DE","obi"),EuropeanShop("toom","toom.de","DE"),EuropeanShop("hagebau","hagebau.de","DE"),
        EuropeanShop("HORNBACH","hornbach.at","AT","horn"),EuropeanShop("BAUHAUS","bauhaus.at","AT","bauDe"),EuropeanShop("OBI","obi.at","AT"),
        EuropeanShop("HORNBACH","hornbach.ch","CH","horn"),EuropeanShop("JUMBO","jumbo.ch","CH"),
        EuropeanShop("Leroy Merlin","leroymerlin.fr","FR","leroyFr"),EuropeanShop("Castorama","castorama.fr","FR"),EuropeanShop("Brico Dépôt","bricodepot.fr","FR"),EuropeanShop("Bricomarché","bricomarche.com","FR"),EuropeanShop("Mr.Bricolage","mr-bricolage.fr","FR"),
        EuropeanShop("Leroy Merlin","leroymerlin.es","ES","leroyEs"),EuropeanShop("BAUHAUS","bauhaus.es","ES"),EuropeanShop("OBRAMAT","obramat.es","ES"),
        EuropeanShop("Leroy Merlin","leroymerlin.pt","PT"),EuropeanShop("Bricomarché","bricomarche.pt","PT"),
        EuropeanShop("Leroy Merlin","leroymerlin.it","IT"),EuropeanShop("OBI","obi-italia.it","IT"),EuropeanShop("Tecnomat","tecnomat.it","IT"),
        EuropeanShop("Leroy Merlin","leroymerlin.pl","PL","leroyPl"),EuropeanShop("Castorama","castorama.pl","PL"),EuropeanShop("OBI","obi.pl","PL"),
        EuropeanShop("HORNBACH","hornbach.cz","CZ","horn"),EuropeanShop("OBI","obi.cz","CZ"),EuropeanShop("BAUHAUS","bauhaus.cz","CZ"),
        EuropeanShop("HORNBACH","hornbach.sk","SK","horn"),EuropeanShop("OBI","obi.sk","SK"),
        EuropeanShop("HORNBACH","hornbach.nl","NL","horn"),EuropeanShop("GAMMA","gamma.nl","NL"),EuropeanShop("Praxis","praxis.nl","NL"),
        EuropeanShop("Brico","brico.be","BE"),EuropeanShop("GAMMA","gamma.be","BE"),
        EuropeanShop("HORNBACH","hornbach.lu","LU","horn"),
        EuropeanShop("OBI","obi.hu","HU"),EuropeanShop("Praktiker","praktiker.hu","HU"),
        EuropeanShop("Dedeman","dedeman.ro","RO"),EuropeanShop("Leroy Merlin","leroymerlin.ro","RO"),
        EuropeanShop("Praktiker","praktiker.bg","BG"),EuropeanShop("Mr. Bricolage","mr-bricolage.bg","BG"),
        EuropeanShop("Leroy Merlin","leroymerlin.gr","GR"),EuropeanShop("Praktiker","praktiker.gr","GR"),
        EuropeanShop("BAUHAUS","bauhaus.hr","HR"),EuropeanShop("Pevex","pevex.hr","HR"),
        EuropeanShop("BAUHAUS","bauhaus.si","SI"),EuropeanShop("Merkur","merkur.si","SI"),
        EuropeanShop("B&Q","diy.com","GB","bq"),EuropeanShop("Wickes","wickes.co.uk","GB","wickes"),
        EuropeanShop("Woodie's","woodies.ie","IE"),EuropeanShop("Chadwicks","chadwicks.ie","IE"),
        EuropeanShop("Superhome Center","superhome.com.cy","CY"),EuropeanShop("Homemate","homemate.com.mt","MT"),
        EuropeanShop("BYKO","byko.is","IS"),EuropeanShop("Húsasmiðjan","husa.is","IS"),
        EuropeanShop("Uradi Sam","uradi-sam.rs","RS"),EuropeanShop("BauCentar","baucentar.rs","RS"),
        EuropeanShop("Zeka","zeka.ba","BA"),EuropeanShop("Okov","okov.me","ME"),
        EuropeanShop("Megatek","megateksa.com","AL"),EuropeanShop("Baucentar","baucentar.com.mk","MK"),EuropeanShop("Titan","titan-jtd.com.mk","MK"),
        EuropeanShop("Epicentr","epicentrk.ua","UA"),EuropeanShop("Supraten","supraten.md","MD"),EuropeanShop("Koçtaş","koctas.com.tr","TR"),EuropeanShop("Berisha","berisha-ks.com","XK"),
        // International shortcuts only: they do not enable direct network extraction.
        EuropeanShop("The Home Depot","homedepot.com","US"),
        EuropeanShop("The Home Depot","homedepot.ca","CA"),EuropeanShop("RONA","rona.ca","CA"),
        EuropeanShop("The Home Depot","homedepot.com.mx","MX"),
        EuropeanShop("Sodimac","sodimac.cl","CL"),
        EuropeanShop("Bunnings","bunnings.com.au","AU"),EuropeanShop("Bunnings","bunnings.co.nz","NZ"),EuropeanShop("Mitre 10","mitre10.co.nz","NZ")
    )
    val countries=shops.map{it.country}.distinct().sorted()
    fun forCountry(code:String)=shops.filter{it.country==code}
    fun importShop(host:String)=shops.singleOrNull{it.domain==host.removePrefix("www.")&&it.importRoute.isNotBlank()}
    fun productPath(shop:EuropeanShop,path:String):Boolean=when(shop.importRoute){
        "fin"->path.matches(Regex("/tuote/[A-Za-z0-9_/-]+"))
        "bau"->path.trim('/').matches(Regex("[A-Za-z0-9]+(?:-[A-Za-z0-9]+){2,}"))
        "bauDe"->path.matches(Regex("/[A-Za-z0-9-]+/[A-Za-z0-9-]+/p/[0-9]+/?"))
        "horn"->path.matches(Regex("/p/[A-Za-z0-9-]+/[0-9]+/?"))
        "leroyFr"->path.matches(Regex("/produits/[A-Za-z0-9-]+-[0-9]{6,12}\\.html"))
        "leroyEs"->path.matches(Regex("/productos/[A-Za-z0-9-]+-[0-9]{6,12}\\.html"))
        "leroyPl"->path.matches(Regex("/produkty/[A-Za-z0-9-]+-[0-9]{6,12}\\.html"))
        "obi"->path.matches(Regex("/p/[0-9]{5,12}/[A-Za-z0-9-]+/?"))
        "bauhof"->path.matches(Regex("/et/p/[0-9]{5,12}/[A-Za-z0-9-]+/?"))
        "wickes"->path.matches(Regex("/[A-Za-z0-9-]+/p/[0-9]{5,12}/?"))
        "bq"->path.matches(Regex("/departments/[A-Za-z0-9-]+/[0-9]{5,14}_BQ\\.prd"))
        "espak"->path.matches(Regex("/epood/toode/[A-Za-z0-9-]+/?"))
        else->false
    }
}
