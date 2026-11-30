package fi.vladi.renovateit.painting

import java.util.Locale

/** Digital preview only. Manufacturer identity is stored separately from editable product name. */
data class ShadeRef(val manufacturer:String,val code:String,val name:String,val rgb:Int){
    init {
        require(manufacturer.isNotBlank() && manufacturer.length<=40 && code.isNotBlank() && code.length<=40 &&
            name.isNotBlank() && name.length<=80 && rgb in 0..0xffffff)
        require(listOf(manufacturer,code,name).none{it.any(Char::isISOControl)})
    }
    val label get()=listOf(manufacturer,code,name.takeIf{it!=code}.orEmpty()).filter{it.isNotEmpty()}.joinToString(" ")
    val identity get()=manufacturer.lowercase(Locale.ROOT)+"/"+code.uppercase(Locale.ROOT)
}
data class PaletteShade(val shade:ShadeRef,val collection:String,val source:String)
object PaintPalette {
    // Curated subset, not the complete manufacturer fan decks. Official digital values.
    val entries:List<PaletteShade> = listOf(
        PaletteShade(ShadeRef("Tikkurila","F497","Paperi",0xF1F1EC),"Tunne Väri 2020","https://tikkurila.fi/varit/paperi-f497"),
        PaletteShade(ShadeRef("Tikkurila","G497","Höyry",0xE8E7E1),"Tunne Väri 2020","https://tikkurila.fi/varit/hoyry-g497"),
        PaletteShade(ShadeRef("Tikkurila","H497","Kaoliini",0xE4E1D9),"Tunne Väri 2020","https://tikkurila.fi/varit/kaoliini-h497"),
        PaletteShade(ShadeRef("Tikkurila","H484","Mulperi",0xDDD4C9),"Tunne Väri 2020","https://tikkurila.fi/varit/mulperi-h484"),
        PaletteShade(ShadeRef("Tikkurila","V484","Ajopuu",0xC3B6A7),"Tunne Väri 2020","https://tikkurila.fi/varit/ajopuu-v484"),
        PaletteShade(ShadeRef("Tikkurila","N494","Nefriitti",0x828C84),"Tunne Väri 2020","https://tikkurila.fi/varit/nefriitti-n494"),
        PaletteShade(ShadeRef("Tikkurila","V386","Niili",0xC2C3A4),"Tunne Väri 2020","https://tikkurila.fi/varit/niili-v386"),
        PaletteShade(ShadeRef("Tikkurila","L392","Dukaatti",0xC0944A),"Tunne Väri 2020","https://tikkurila.fi/varit/dukaatti-l392"),
        PaletteShade(ShadeRef("Tikkurila","X499","Lakritsi",0x484A4A),"Tunne Väri 2020","https://tikkurila.fi/varit/lakritsi-x499"),
        PaletteShade(ShadeRef("Teknos","T1758","PUDDERSNØ",0xF6F4EC),"Colour Your Story","https://www.teknos.com/fi-FI/kuluttajat-ja-ammattilaiset/varit/kaikki-sisavarit/t1758/"),
        PaletteShade(ShadeRef("Teknos","T1744","WHITE NIGHTS",0xF2EFE6),"Colour Your Story","https://www.teknos.com/fi-FI/kuluttajat-ja-ammattilaiset/varit/kaikki-sisavarit/t1744/"),
        PaletteShade(ShadeRef("Teknos","T1724","HALLA",0xE9E6DB),"Colour Your Story","https://www.teknos.com/fi-FI/kuluttajat-ja-ammattilaiset/varit/kaikki-sisavarit/t1724/"),
        PaletteShade(ShadeRef("Teknos","T1759","KUUTTI",0xF2F0E4),"Colour Your Story","https://www.teknos.com/fi-FI/kuluttajat-ja-ammattilaiset/varit/kaikki-sisavarit/t1759/"),
        PaletteShade(ShadeRef("Teknos","T1777","MINIMALISM",0xD3D4CE),"Colour Your Story","https://www.teknos.com/fi-FI/kuluttajat-ja-ammattilaiset/varit/kaikki-sisavarit/t1777/"),
        PaletteShade(ShadeRef("Teknos","T1745","TELEMARK",0xE1DED5),"Colour Your Story","https://www.teknos.com/fi-FI/kuluttajat-ja-ammattilaiset/varit/kaikki-sisavarit/t1745/"),
        PaletteShade(ShadeRef("Teknos","T1478","BLUE MOMENT",0x8BA5B5),"Colour Your Story","https://www.teknos.com/fi-FI/kuluttajat-ja-ammattilaiset/varit/kaikki-sisavarit/t1478/"),
        PaletteShade(ShadeRef("Teknos","T1658","MOSSY",0x5D5749),"Colour Your Story","https://www.teknos.com/fi-FI/kuluttajat-ja-ammattilaiset/varit/kaikki-sisavarit/t1658/"),
        PaletteShade(ShadeRef("Teknos","T1522","IHANA",0xDEADA2),"Colour Your Story","https://www.teknos.com/fi-FI/kuluttajat-ja-ammattilaiset/varit/kaikki-sisavarit/t1522/"),
        PaletteShade(ShadeRef("Teknos","T1675","LEKKER",0xD3AF96),"Colour Your Story","https://www.teknos.com/fi-FI/kuluttajat-ja-ammattilaiset/varit/kaikki-sisavarit/t1675/"),
        PaletteShade(ShadeRef("Flügger","FL0603","Sand 03",0xDCD4C3),"Flügger colours","https://www.flugger.dk/farver/sand-03-fl0603/cp-067253/"),
        PaletteShade(ShadeRef("Flügger","FL0204","Sky 04",0xCECDCC),"Flügger colours","https://www.flugger.dk/cp-067255/"),
        PaletteShade(ShadeRef("Flügger","3358","3358",0xA47247),"Flügger colours","https://www.flugger.dk/farver/3358/cp-009896/")
    )
    fun catalogue(manufacturer:String):String=when(manufacturer){
        "Tikkurila"->"https://tikkurila.fi/varit/sisavarikartat"
        "Teknos"->"https://www.teknos.com/fi-FI/kuluttajat-ja-ammattilaiset/varit/sisavarit/"
        "Flügger"->"https://www.flugger.dk/farver/"
        else->error("Unknown manufacturer")
    }
    val manufacturers get()=entries.map{it.shade.manufacturer}.distinct()
    fun search(manufacturer:String?,query:String):List<PaletteShade> {
        val q=query.trim().lowercase(Locale.ROOT)
        return entries.filter{(manufacturer==null || it.shade.manufacturer==manufacturer) &&
            (q.isEmpty() || (it.shade.label+" "+it.collection).lowercase(Locale.ROOT).contains(q))}
    }
}
