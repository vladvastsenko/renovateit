package fi.vladi.renovateit.tiles

/** A room may use one manufacturer's system; independent rooms and the personal
 * product library are deliberately not restricted. Legacy conflicting records
 * remain readable and must be removed/reviewed rather than silently replaced. */
data class RoomWetSelection(val brands:Set<String>,val standalone:Boolean,val embedded:Boolean,val invalid:Boolean=false){
    val allowedBrands:Set<String> get()=when{
        invalid||brands.size>1->emptySet()
        brands.size==1->brands
        else->WetCatalogue.families.map{it.brand}.toSet()
    }
    fun allows(brand:String)=brand in allowedBrands
    val canOpenStandalone get()=!embedded&&allowedBrands.isNotEmpty()
    val canUseEmbedded get()=!standalone&&allowedBrands.isNotEmpty()
    companion object{
        val EMPTY=RoomWetSelection(emptySet(),false,false)
        fun from(tilePayloads:List<String>,waterproofPayloads:List<String>):RoomWetSelection{
            val brands=mutableSetOf<String>();var embedded=false;var invalid=false
            for(raw in tilePayloads){
                val tile=runCatching{TileSavedCodec.decode(raw)}.getOrNull()
                if(tile==null){invalid=true;continue}
                tile.grout?.let{brands.add(GroutCatalogue.family(it).brand)}
                tile.wet?.let{brands.add(it.brand);embedded=true}
            }
            for(raw in waterproofPayloads){
                val v=runCatching{WaterproofCodec.decode(raw)}.getOrNull()
                if(v==null){invalid=true;continue}
                brands.add(v.brand)
            }
            return RoomWetSelection(brands,waterproofPayloads.isNotEmpty(),embedded,invalid)
        }
    }
}
