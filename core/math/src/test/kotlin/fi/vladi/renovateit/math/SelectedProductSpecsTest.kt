package fi.vladi.renovateit.math
import org.junit.Assert.*
import org.junit.Test
class SelectedProductSpecsTest{
    @Test fun parquetWithoutGtin(){
        val v=SelectedProductSpecs.read("https://shop.example/parquet/123",CatalogKind.PARQUET,"<h1>Oak parquet</h1><table><tr><th>Board width</th><td>180 mm</td></tr><tr><th>Board length</th><td>2200 mm</td></tr><tr><th>Package area</th><td>2.376 m²</td></tr></table>","","p")
        assertEquals("180",v.width);assertEquals("2200",v.length);assertEquals("6",v.pack);assertTrue(v.readyForCalculation)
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
    @Test fun noGuessing(){
        assertTrue(runCatching{SelectedProductSpecs.read("https://shop.example/item",CatalogKind.WALLPAPER,"<h1>Flowers</h1>","","p")}.isFailure)
        assertTrue(runCatching{SelectedProductSpecs.read("https://shop.example/item",CatalogKind.PARQUET,"<h1>Oak parquet</h1>","Width: 180 mm","p","4006559495249")}.isFailure)
    }
}
