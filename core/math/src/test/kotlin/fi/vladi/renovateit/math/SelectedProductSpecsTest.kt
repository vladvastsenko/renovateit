package fi.vladi.renovateit.math
import org.junit.Assert.*
import org.junit.Test
class SelectedProductSpecsTest{
    @Test fun parquetWithoutGtin(){
        val v=SelectedProductSpecs.read("https://shop.example/parquet/123",CatalogKind.PARQUET,"<h1>Oak parquet</h1><table><tr><th>Board width</th><td>180 mm</td></tr><tr><th>Board length</th><td>2200 mm</td></tr><tr><th>Package area</th><td>2.376 m²</td></tr></table>","","p")
        assertEquals("180",v.width);assertEquals("2200",v.length);assertEquals("",v.pack);assertEquals("2.376",v.packAreaM2)
    }
    @Test fun wallpaperSeparateRollDimensions(){
        val v=SelectedProductSpecs.read("https://shop.example/wallpaper/123",CatalogKind.WALLPAPER,"<h1>Nordic flowers</h1>","Rullan leveys\n53 cm\nRullan pituus\n10,05 m\nRaportti\n64 cm\nKuvion siirtymä\n32 cm","p")
        assertEquals("530",v.width);assertEquals("10050",v.length);assertEquals("640",v.repeat);assertEquals("320",v.offset);assertTrue(v.readyForCalculation)
    }
    @Test fun realShopFreeMatch(){
        val v=SelectedProductSpecs.read("https://www.bauhaus.fi/tasoite-taustatapetti-easywall",CatalogKind.WALLPAPER,"<h1>Tasoite/taustatapetti Easywall</h1>","Kohdistus: Vapaa\nPituus\n12.5 m\nLeveys\n0.75 m","p")
        assertEquals("750",v.width);assertEquals("12500",v.length);assertEquals("0",v.repeat);assertEquals("0",v.offset);assertTrue(v.readyForCalculation)
        val partial=SelectedProductSpecs.read("https://www.bauhaus.fi/kuitutapetti-rantaniitty-pensas-valkoinen",CatalogKind.WALLPAPER,"<h1>Kuitutapetti Rantaniitty Pensas Valkoinen</h1>","Rullan mitat: 0,53 x 11,20 m\nVuorokohdistus: 53 cm\nPituus\n11.2 m\nLeveys\n0.53 m","p")
        assertEquals("530",partial.width);assertEquals("11200",partial.length);assertFalse(partial.readyForCalculation)
    }
    @Test fun paradorQuantityAndCombinedWallpaperMatch(){
        val v=SelectedProductSpecs.read("https://www.bauhaus.fi/parketti-parador-basic-11-5-european-maple-white-matt",CatalogKind.PARQUET,"<h1>Parketti Parador Basic 11-5 European Maple White M</h1>","Määrä\n2.20 M2\nPituus\n1080 mm\nLeveys\n185 mm","p",quantityOne=true)
        assertEquals("185",v.width);assertEquals("1080",v.length);assertEquals("",v.pack);assertEquals("2.20",v.packAreaM2)
        val paper=SelectedProductSpecs.read("https://shop.example/paper",CatalogKind.WALLPAPER,"<h1>Flowers</h1>","Roll width (cm): 53\nRoll length (m): 10.05\nPattern match: 64/32 cm","p")
        assertEquals("530",paper.width);assertEquals("10050",paper.length);assertEquals("640",paper.repeat);assertEquals("320",paper.offset);assertTrue(paper.readyForCalculation)
    }
    @Test fun mergeConflictsCannotBecomeReady(){
        val a=CatalogMaterial("a",CatalogKind.PARQUET,"Oak",width="185",length="1080",sourceUrl="https://shop.example/oak")
        val b=a.copy(id="b",pack="11")
        assertTrue(StoreSpecMerge.combine(a,b).readyForCalculation)
        assertFalse(StoreSpecMerge.combine(a,b.copy(width="200")).readyForCalculation)
    }
    @Test fun bauhofRealProductFieldsAndDescriptions(){
        val paper=SelectedProductSpecs.read("https://www.bauhof.ee/et/p/764638/tapeet-as-creation-396081-pintwalls-ii-0-53x10-05m",CatalogKind.WALLPAPER,"<h1>Tapeet AS Creation 396081 0,53X10,05M</h1><table><tr><th>Pakendi laius, cm</th><td>7.2</td></tr><tr><th>Paani laius</th><td>53 cm</td></tr><tr><th>Rulli pikkus, cm</th><td>1005.00</td></tr><tr><th>Mustrisamm, cm</th><td>64.00</td></tr></table>","Mustri kordus: 64 / 32 cm (nihkega sobitus).","p")
        assertEquals("530",paper.width);assertEquals("10050",paper.length);assertEquals("640",paper.repeat);assertEquals("320",paper.offset);assertTrue(paper.readyForCalculation)
        val wood=SelectedProductSpecs.read("https://www.bauhof.ee/et/p/725860/parkett-baltic-wood-3-lippi-saar-nature-valge-matt-lakk",CatalogKind.PARQUET,"<h1>Parkett Baltic Wood</h1><table><tr><th>Toote laius, cm</th><td>18.2</td></tr><tr><th>Toote sügavus, cm</th><td>219</td></tr><tr><th>Pakendi laius, cm</th><td>19</td></tr><tr><th>Pakendi sügavus, cm</th><td>220</td></tr><tr><th>Kogus pakendis, m2</th><td>3.587</td></tr><tr><th>Kogus pakendis, tk</th><td>9</td></tr></table>","Pakendis 9 paneeli ehk 3,587 m².","w")
        assertEquals("182",wood.width);assertEquals("2190",wood.length);assertEquals("9",wood.pack);assertTrue(wood.readyForCalculation)
        val straight=SelectedProductSpecs.read("https://shop.example/paper",CatalogKind.WALLPAPER,"<h1>Wallpaper 0,53 x 10,05 m</h1>","Pattern match: 53/0 cm","s")
        assertEquals("530",straight.repeat);assertEquals("0",straight.offset);assertTrue(straight.readyForCalculation)
    }
    @Test fun finnishWallpaperDescriptionFacts(){
        val dimensions="Pituus\n11.2 m\nLeveys\n0.53 m"
        val moomin=SelectedProductSpecs.read("https://www.bauhaus.fi/kuitutapetti-sandudd-moomin-5162-2",CatalogKind.WALLPAPER,"<h1>Sandudd Moomin 5162-2</h1>",dimensions+"\nTapetin voi asentaa vapaa- tai vuorokohdisteisesti oman maun mukaan. Tapetin kuviokorkeus on 64 cm.","m")
        assertEquals("530",moomin.width);assertEquals("11200",moomin.length);assertEquals("640",moomin.repeat);assertEquals("",moomin.offset)
        val free=SelectedProductSpecs.read("https://www.bauhaus.fi/kuitutapetti-shadows-struktuuri-vaaleanharmaa",CatalogKind.WALLPAPER,"<h1>Shadows</h1>","Pituus\n10.4 m\nLeveys\n0.53 m\nShadows-mallistosta löytyy tapetit. Vapaa kohdistus.","f")
        assertEquals("530",free.width);assertEquals("10400",free.length);assertEquals("0",free.repeat);assertEquals("0",free.offset);assertTrue(free.readyForCalculation)
        val ambiguous=SelectedProductSpecs.read("https://shop.example/paper",CatalogKind.WALLPAPER,"<h1>Paper</h1>",dimensions+"\nVapaa kohdistus tai vuorokohdistus.","a")
        assertEquals("",ambiguous.repeat);assertEquals("",ambiguous.offset)
    }
    @Test fun hornbachPackageDescription(){
        val wood=SelectedProductSpecs.read("https://www.hornbach.de/p/ter-huerne-parkett-lichtbeige-eiche-landhausdiele-gebuerstet-2390-x-200-x-13-mm/5743349/",CatalogKind.PARQUET,"<h1>Ter hürne Parkett 2390 x 200 x 13 mm</h1>","Breite: 200 mm\nLänge: 2390 mm\nDer Paketinhalt von 7 Stück entspricht 3,346 m².","h")
        assertEquals("200",wood.width);assertEquals("2390",wood.length);assertEquals("7",wood.pack);assertTrue(wood.readyForCalculation)
    }
    @Test fun germanWallpaperShopSpecifications(){
        val v=SelectedProductSpecs.read("https://www.bauhaus.info/vliestapeten/tadessi-vliestapete-m1-no11309/p/MP-000036285",CatalogKind.WALLPAPER,"<h1>Tadessi Vliestapete M1-No.11309</h1>","Länge\n10,05 m\nBreite\n0,53 m\nRapporthöhe\n64 cm\nVersatz\n32 cm\nMusteranschluss\nVersetzter Ansatz","de")
        assertEquals("530",v.width);assertEquals("10050",v.length);assertEquals("640",v.repeat);assertEquals("320",v.offset);assertTrue(v.readyForCalculation)
        val straight=SelectedProductSpecs.read("https://www.tapetenshop.de/karierte-vliestapete-mit-netz-motiv-rot-weiss-4011393802/",CatalogKind.WALLPAPER,"<h1>Vliestapete</h1>","Breite: 0,53 m\nLänge: 10,05 m\nDer Rapport von 53 cm mit geradem Ansatz bedeutet, dass jedes Muster direkt passt.","st")
        assertEquals("530",straight.repeat);assertEquals("0",straight.offset);assertTrue(straight.readyForCalculation)
        val offset=SelectedProductSpecs.read("https://www.tapetenshop.de/waldszene-vliestapete-mit-feiner-strukturpraegung-und-dezent-glaenzendem-finish-creme-creme-grau-4004793171/",CatalogKind.WALLPAPER,"<h1>Waldszene Vliestapete</h1>","Breite: 0,53 m\nLänge: 10,05 m\nDank des versetzten Ansatzes von 64/32 cm wird das Anbringen unkompliziert.","off")
        assertEquals("640",offset.repeat);assertEquals("320",offset.offset);assertTrue(offset.readyForCalculation)
    }
    @Test fun bauhofDescriptionOnlyAndEquivalentAreaFormats(){
        val wood=SelectedProductSpecs.read("https://www.bauhof.ee/et/p/789264/laudparkett-boen-14mm-tamm-alamo-vivo-1-l-olivaha-3-04m-pakis",CatalogKind.PARQUET,"<h1>Boen Alamo Vivo</h1><table><tr><th>Kogus pakendis, m2</th><td>3.04</td></tr><tr><th>Kogus pakendis, tk</th><td>10</td></tr></table>","Laudparketi mõõtmed on 138 x 2200 mm. Pakendis on 10 paneeli ehk 3,04 m².","boen")
        assertEquals("138",wood.width);assertEquals("2200",wood.length);assertEquals("10",wood.pack)
        val laminate=SelectedProductSpecs.read("https://www.bauhof.ee/et/p/766787/laminaatparkett-egger-7-5mm-liivabeez-titaniit-1-lipp-2-53m-pakis",CatalogKind.LAMINATE,"<h1>Egger laminate</h1>","Laminaatparkett on mõõtmetega 1292 x 327 mm. Pakis on 6 paneeli ehk 2,5349 m².","egger")
        assertEquals("327",laminate.width);assertEquals("1292",laminate.length);assertEquals("6",laminate.pack)
        val conflict=SelectedProductSpecs.read("https://shop.example/wood",CatalogKind.PARQUET,"<h1>Oak parquet</h1>","Board width: 200 mm\nBoard length: 1000 mm\nPieces per pack: 6\nBoards per pack: 7\nPackage area: 1.2 m²","c")
        assertEquals("",conflict.pack);assertFalse(conflict.readyForCalculation)
    }
    @Test fun tapetenshopFormatAndRapportWithTextPrefix(){
        val paper=SelectedProductSpecs.read("https://www.tapetenshop.de/grafisches-halbkreismuster-tapete-im-retro-70er-jahre-stil-beige-rosa-4011395401/",CatalogKind.WALLPAPER,"<h1>Vliestapete</h1>","Format\n0.53x10.05 m\nRapport\nversetzter Ansatz 53/26 cm","p")
        assertEquals("530",paper.width);assertEquals("10050",paper.length);assertEquals("530",paper.repeat);assertEquals("260",paper.offset);assertTrue(paper.readyForCalculation)
    }
    @Test fun multipleSourcesCannotReinstateConflictingFacts(){
        val a=CatalogMaterial("a",CatalogKind.PARQUET,"Oak",width="200",length="1000",pack="6",sourceUrl="https://shop.example/wood")
        val b=a.copy(id="b",width="220")
        val c=a.copy(id="c")
        val result=StoreSpecMerge.combineAll(listOf(a,b,c))
        assertEquals("",result.width);assertEquals("",result.pack);assertFalse(result.readyForCalculation)
        val blocked=mutableSetOf<String>()
        val visible=SelectedProductSpecs.read(a.sourceUrl,a.kind,"<h1>Oak</h1>","Width: 200 mm\nLength: 1000 mm\nPieces per pack: 6\nBoards per pack: 7","v",conflicts=blocked)
        assertTrue("pack" in blocked)
        assertEquals("",StoreSpecMerge.combineAll(listOf(a,visible),blocked).pack)
    }
    @Test fun conflictingWallpaperFieldsCannotBeReinstated(){
        val url="https://www.tapetenshop.de/grafisches-halbkreismuster-tapete-im-retro-70er-jahre-stil-beige-rosa-4011395401/"
        val base="Roll width: 53 cm\nRoll length: 10.05 m\n"
        val blocked=mutableSetOf<String>()
        val v=SelectedProductSpecs.read(url,CatalogKind.WALLPAPER,"<h1>Vliestapete</h1>",base+"Pattern match: 53/26 cm\nRapport: 64/32 cm","p",conflicts=blocked)
        assertEquals("",v.repeat);assertEquals("",v.offset);assertFalse(v.readyForCalculation)
        assertTrue(blocked.containsAll(listOf("repeat","offset")))
        val straight=SelectedProductSpecs.read(url,CatalogKind.WALLPAPER,"<h1>Vliestapete</h1>",base+"Pattern repeat: 53 cm\nPattern offset: 26 cm\nPattern match: Straight match","s")
        assertEquals("530",straight.repeat);assertEquals("",straight.offset);assertFalse(straight.readyForCalculation)
        val free=SelectedProductSpecs.read(url,CatalogKind.WALLPAPER,"<h1>Vliestapete</h1>",base+"Pattern repeat: 53 cm\nPattern match: Free match","f")
        assertEquals("",free.repeat);assertEquals("",free.offset)
    }
    @Test fun noGuessing(){
        assertTrue(runCatching{SelectedProductSpecs.read("https://shop.example/item",CatalogKind.WALLPAPER,"<h1>Flowers</h1>","","p")}.isFailure)
        assertTrue(runCatching{SelectedProductSpecs.read("https://shop.example/item",CatalogKind.PARQUET,"<h1>Oak parquet</h1>","Width: 180 mm","p","4006559495249")}.isFailure)
    }
}
