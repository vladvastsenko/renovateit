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
        PaletteShade(ShadeRef("Flügger","3358","3358",0xA47247),"Flügger colours","https://www.flugger.dk/farver/3358/cp-009896/"),
        PaletteShade(ShadeRef("Tikkurila","TIKH","Tikkurilan Harmaa",0xD7D4CF),"Tunne Väri 2020","https://tikkurila.fi/varit/tikkurilan-harmaa-tikh"),
        PaletteShade(ShadeRef("Tikkurila","TIKV","Tikkurilan Valkoinen",0xEAE7E1),"Tunne Väri 2020","https://tikkurila.fi/varit/tikkurilan-valkoinen-tikv"),
        PaletteShade(ShadeRef("Tikkurila","Y500","Takorauta",0x4E5255),"Tunne Väri 2020","https://tikkurila.fi/varit/takorauta-y500"),
        PaletteShade(ShadeRef("Tikkurila","F313","Galleria",0xF4ECDF),"Tunne Väri 2020","https://tikkurila.fi/varit/galleria-f313"),
        PaletteShade(ShadeRef("Tikkurila","S491","Petrooli",0x56676D),"Tunne Väri 2020","https://tikkurila.fi/pro/varit/petrooli-s491"),
        PaletteShade(ShadeRef("Tikkurila","L491","Maininki",0x869EA4),"Tunne Väri 2020","https://tikkurila.fi/varit/maininki-l491"),
        PaletteShade(ShadeRef("Tikkurila","S440","Silkkitie",0x718F8C),"Tunne Väri 2020","https://tikkurila.fi/varit/silkkitie-s440"),
        PaletteShade(ShadeRef("Tikkurila","M442","Vuono",0x465D55),"Tunne Väri 2020","https://tikkurila.fi/pro/varit/vuono-m442"),
        PaletteShade(ShadeRef("Tikkurila","M425","Punajuuri",0x60444B),"Tunne Väri 2020","https://tikkurila.fi/varit/punajuuri-m425"),
        PaletteShade(ShadeRef("Teknos","T1760","T1760",0xE0DDD5),"Interior colours","https://www.teknos.com/nb-NO/til-hus-og-hjem/farger/interiorfarger/t1760/"),
        PaletteShade(ShadeRef("Teknos","T1761","T1761",0xD2D0C8),"Interior colours","https://www.teknos.com/decorative-paints/colours/interior-colours/t1761/"),
        PaletteShade(ShadeRef("Teknos","T1762","T1762",0xCAC4BD),"Interior colours","https://www.teknos.com/professional/colour-cards/new-indoor-painting-colours/t1762/"),
        PaletteShade(ShadeRef("Teknos","T1763","T1763",0xB3AFAA),"Interior colours","https://www.teknos.com/decorative-paints/colours/interior-colours/t1763/"),
        PaletteShade(ShadeRef("Teknos","T1764","T1764",0x948E89),"Interior colours","https://www.teknos.com/professional/colour-cards/new-indoor-painting-colours/t1764/"),
        PaletteShade(ShadeRef("Teknos","T1765","T1765",0x706B6A),"Interior colours","https://www.teknos.com/decorative-paints/colours/interior-colours/t1765/"),
        PaletteShade(ShadeRef("Flügger","1355","1355",0xFED19B),"Flügger colours","https://www.flugger.dk/farver/1355/cp-009988/"),
        PaletteShade(ShadeRef("Flügger","2312","2312",0xF1EDC1),"Flügger colours","https://www.flugger.dk/farver/2312-2312/cp-010476/"),
        PaletteShade(ShadeRef("Flügger","1375","1375",0xFFB48F),"Flügger colours","https://www.flugger.dk/farver/1375-1375/cp-010514/"),
        PaletteShade(ShadeRef("Flügger","5488","5488",0x4A4341),"Flügger colours","https://www.flugger.dk/farver/5488-5488/cp-010565/"),
        PaletteShade(ShadeRef("Flügger","5554","5554",0xBDC1BE),"Flügger colours","https://www.flugger.dk/farver/5554/cp-010113/"),
        PaletteShade(ShadeRef("Flügger","5466","5466",0x9997A2),"Flügger colours","https://www.flugger.dk/farver/5466/cp-010281/"),
        PaletteShade(ShadeRef("Flügger","3341","3341",0xF0E3CD),"Flügger colours","https://www.flugger.dk/farver/3341/cp-010547/"),
        PaletteShade(ShadeRef("Flügger","3451","3451",0xDDDFE6),"Flügger colours","https://www.flugger.dk/farver/3451/cp-010352/"),
        PaletteShade(ShadeRef("Flügger","1507","1507",0x46B95F),"Flügger colours","https://www.flugger.dk/farver/1507-1507/cp-010676/"),
        PaletteShade(ShadeRef("Flügger","1477","1477",0x345E99),"Flügger colours","https://www.flugger.dk/farver/1477/cp-010222/"),
        PaletteShade(ShadeRef("Jotun","20217","Muted Coral",0xBB7D69),"Our Most Beautiful Colours","https://www.jotun.com/contentassetsjot03/2501fb635252487f98bc60cc4c93e300/majestic-our-most-beautiful-colours-2025-malaysia-singapore.pdf#page=2"),
        PaletteShade(ShadeRef("Caparol","3D Bordeaux 65","3D Bordeaux 65",0xA63630),"3D-System plus","https://www.caparol.com/caparol_pim_import/caparol_ru/broschueren/pdfs/242465_BRO_Palitra_tsevotv_Caparol_RU.pdf#page=6"),
        PaletteShade(ShadeRef("Caparol","3D Bordeaux 80","3D Bordeaux 80",0xD37262),"3D-System plus","https://www.caparol.com/caparol_pim_import/caparol_ru/broschueren/pdfs/242465_BRO_Palitra_tsevotv_Caparol_RU.pdf#page=6"),
        PaletteShade(ShadeRef("Caparol","3D Bordeaux 90","3D Bordeaux 90",0xFFDAD2),"3D-System plus","https://www.caparol.com/caparol_pim_import/caparol_ru/broschueren/pdfs/242465_BRO_Palitra_tsevotv_Caparol_RU.pdf#page=6"),
        PaletteShade(ShadeRef("Caparol","3D Magma 5","3D Magma 5",0x583E38),"3D-System plus","https://www.caparol.com/caparol_pim_import/caparol_ru/broschueren/pdfs/242465_BRO_Palitra_tsevotv_Caparol_RU.pdf#page=6"),
        PaletteShade(ShadeRef("Caparol","3D Magma 20","3D Magma 20",0xA18E8A),"3D-System plus","https://www.caparol.com/caparol_pim_import/caparol_ru/broschueren/pdfs/242465_BRO_Palitra_tsevotv_Caparol_RU.pdf#page=6"),
        PaletteShade(ShadeRef("Caparol","3D Magma 30","3D Magma 30",0xD9CDC9),"3D-System plus","https://www.caparol.com/caparol_pim_import/caparol_ru/broschueren/pdfs/242465_BRO_Palitra_tsevotv_Caparol_RU.pdf#page=6"),
        PaletteShade(ShadeRef("Caparol","3D Magma 45","3D Magma 45",0xA07A71),"3D-System plus","https://www.caparol.com/caparol_pim_import/caparol_ru/broschueren/pdfs/242465_BRO_Palitra_tsevotv_Caparol_RU.pdf#page=6"),
        PaletteShade(ShadeRef("Caparol","3D Magma 60","3D Magma 60",0xE4D2CE),"3D-System plus","https://www.caparol.com/caparol_pim_import/caparol_ru/broschueren/pdfs/242465_BRO_Palitra_tsevotv_Caparol_RU.pdf#page=6"),
        PaletteShade(ShadeRef("Caparol","3D Magma 80","3D Magma 80",0xC0958A),"3D-System plus","https://www.caparol.com/caparol_pim_import/caparol_ru/broschueren/pdfs/242465_BRO_Palitra_tsevotv_Caparol_RU.pdf#page=6"),
        PaletteShade(ShadeRef("Caparol","3D Magma 90","3D Magma 90",0xECD5CF),"3D-System plus","https://www.caparol.com/caparol_pim_import/caparol_ru/broschueren/pdfs/242465_BRO_Palitra_tsevotv_Caparol_RU.pdf#page=6"),
        PaletteShade(ShadeRef("Caparol","3D Magma 105","3D Magma 105",0xC17F70),"3D-System plus","https://www.caparol.com/caparol_pim_import/caparol_ru/broschueren/pdfs/242465_BRO_Palitra_tsevotv_Caparol_RU.pdf#page=6"),
        PaletteShade(ShadeRef("Caparol","3D Magma 120","3D Magma 120",0xF6DAD3),"3D-System plus","https://www.caparol.com/caparol_pim_import/caparol_ru/broschueren/pdfs/242465_BRO_Palitra_tsevotv_Caparol_RU.pdf#page=6"),
        PaletteShade(ShadeRef("Caparol","3D Cameo 5","3D Cameo 5",0x978682),"3D-System plus","https://www.caparol.com/caparol_pim_import/caparol_ru/broschueren/pdfs/242465_BRO_Palitra_tsevotv_Caparol_RU.pdf#page=6"),
        PaletteShade(ShadeRef("Caparol","3D Cameo 15","3D Cameo 15",0xCCC3C0),"3D-System plus","https://www.caparol.com/caparol_pim_import/caparol_ru/broschueren/pdfs/242465_BRO_Palitra_tsevotv_Caparol_RU.pdf#page=6"),
        PaletteShade(ShadeRef("Caparol","3D Cameo 25","3D Cameo 25",0xEAE2E0),"3D-System plus","https://www.caparol.com/caparol_pim_import/caparol_ru/broschueren/pdfs/242465_BRO_Palitra_tsevotv_Caparol_RU.pdf#page=6"),
        PaletteShade(ShadeRef("Caparol","3D Cameo 30","3D Cameo 30",0xF1EAE7),"3D-System plus","https://www.caparol.com/caparol_pim_import/caparol_ru/broschueren/pdfs/242465_BRO_Palitra_tsevotv_Caparol_RU.pdf#page=6"),
        PaletteShade(ShadeRef("Dulux","DLX1057-5","Chili Pepper",0xCA7C74),"Canada · 2026 Colour Trends","https://www.dulux.ca/colour/2026-colour-decor-trends"),
        PaletteShade(ShadeRef("Dulux","DLX1080-7","Slippery Stone",0x8D6A4A),"Canada · 2026 Colour Trends","https://www.dulux.ca/colour/2026-colour-decor-trends"),
        PaletteShade(ShadeRef("Dulux","DLX1041-7","Cavalry",0x3F4C5A),"Canada · 2026 Colour Trends","https://www.dulux.ca/colour/2026-colour-decor-trends"),
        PaletteShade(ShadeRef("Dulux","DLX1092-5","Welcome Home",0xC09C6A),"Canada · 2026 Colour Trends","https://www.dulux.ca/colour/2026-colour-decor-trends"),
        PaletteShade(ShadeRef("Dulux","DLX1159-4","Walden Pond",0x789BB6),"Canada · 2026 Colour Trends","https://www.dulux.ca/colour/2026-colour-decor-trends"),
        PaletteShade(ShadeRef("Dulux","DLX1059-7","Sweet Spiceberry",0x7B453E),"Canada · 2026 Colour Trends","https://www.dulux.ca/colour/2026-colour-decor-trends"),
        PaletteShade(ShadeRef("Beckers","S 6030-R70B","S 6030-R70B",0x41486A),"NCS","https://beckers.se/kulorer/s-6030-r70b"),
        PaletteShade(ShadeRef("Beckers","S 2020-Y30R","S 2020-Y30R",0xD4B18E),"NCS","https://beckers.se/kulorer/s-2020-y30r"),
        PaletteShade(ShadeRef("Beckers","S 1002-R50B","S 1002-R50B",0xDDDDDF),"NCS","https://beckers.se/kulorer/s-1002-r50b"),
        PaletteShade(ShadeRef("Beckers","S 1510-R80B","S 1510-R80B",0xC0CBD5),"NCS","https://beckers.se/kulorer/s-1510-r80b"),
        PaletteShade(ShadeRef("Beckers","S 0530-Y90R","S 0530-Y90R",0xF3B5B2),"NCS","https://beckers.se/kulorer/s-0530-y90r"),
        PaletteShade(ShadeRef("Beckers","S 2030-R50B","S 2030-R50B",0xB19EC1),"NCS","https://beckers.se/kulorer/s-2030-r50b"),
        PaletteShade(ShadeRef("Jotun","12182","Gentle Whisper",0xD3CBBF),"Our Most Beautiful Colours","https://www.jotun.com/contentassetsjot03/4879f9b44faf4984950fbe05a613348e/majestic-our-most-beautiful-colours-2026-indonesia.pdf#page=7"),
        PaletteShade(ShadeRef("Beckers","501","Krita",0xF5F3F0),"Vita & Ljusa","https://beckers.se/kulorer/krita-501"),
        PaletteShade(ShadeRef("Beckers","916","Slöjmoln",0xE3E4E2),"Vita & Ljusa","https://beckers.se/kulorer/slojmoln-916"),
        PaletteShade(ShadeRef("Beckers","627","Näckros",0xEDEBED),"Vita & Ljusa","https://beckers.se/kulorer/nackros-627"),
        PaletteShade(ShadeRef("Beckers","522","Mjölk",0xF0ECE1),"Vita & Ljusa","https://beckers.se/kulorer/mjolk-522")
    )
    fun catalogue(manufacturer:String):String=when(manufacturer){
        "Tikkurila"->"https://tikkurila.fi/varit/sisavarikartat"
        "Teknos"->"https://www.teknos.com/fi-FI/kuluttajat-ja-ammattilaiset/varit/sisavarit/"
        "Flügger"->"https://www.flugger.dk/farver/"
        "Jotun"->"https://www.jotun.com/et-en/decorative/colours/colour-charts/interior/nuances-colour-chart"
        "Caparol"->"https://www.caparol.de/en/service/digital-service/digital-colour-collections"
        "Dulux"->"https://www.dulux.ca/all-colours"
        "Beckers"->"https://beckers.se/kulorer"
        else->error("Unknown manufacturer")
    }
    val manufacturers get()=entries.map{it.shade.manufacturer}.distinct()
    fun search(manufacturer:String?,query:String):List<PaletteShade> {
        val q=query.trim().lowercase(Locale.ROOT)
        fun normalized(v:String)=v.lowercase(Locale.ROOT).filterNot{it.isWhitespace()||it=='-'}
        return entries.filter{(manufacturer==null || it.shade.manufacturer==manufacturer) &&
            (q.isEmpty() || (it.shade.label+" "+it.collection).lowercase(Locale.ROOT).contains(q) ||
                normalized(q).isNotEmpty() && normalized(it.shade.code).contains(normalized(q)))}
    }
}
