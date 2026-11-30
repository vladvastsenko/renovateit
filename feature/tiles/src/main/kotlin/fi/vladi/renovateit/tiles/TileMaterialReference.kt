package fi.vladi.renovateit.tiles

/** Individual product references only; not a certified combination or consumption preset. */
data class TileMaterialReference(val brand:String,val primer:String,val waterproofing:String,val adhesive:String,val source:String)
object TileMaterials {
    val references=listOf(
        TileMaterialReference("Kiilto","Kiilto Pro Keraprimer","Kiilto KeraPro","Kiilto Pro Lightfix","https://www.kiilto.fi/rakentaminen/ratkaisut/vedeneristys/kiilto-kerapro-vedeneristysjarjestelma/"),
        TileMaterialReference("Mapei","Primer G","Mapegum WPS","Keraflex Extra S1","https://cdnmedia.mapei.com/docs/librariesprovider41/products-documents/1_00048_keraflex-extra-s1_fi-fi_7bd92f2c49e54443941ae8ff5f7d1a38.pdf?sfvrsn=ac18907a_0"),
        TileMaterialReference("ARDEX","ARDEX P 51","ARDEX 8+9","ARDEX X 77","https://ardex.fi/product/ardex-89/"),
        TileMaterialReference("SCHÖNOX","SCHÖNOX KH","SCHÖNOX HA","SCHÖNOX Q9 W","https://www.schonox.com/fi/tuotteet/?detail=1&print=1&series=113"),
        TileMaterialReference("Weber","weber MD 16","weber WP+","weber rex fix","https://www.fi.weber/weber-linjasaneeraus")
    )
    fun forBrand(brand:String)=references.single{it.brand==brand}
}
