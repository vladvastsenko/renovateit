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
    @Test fun noGuessing(){
        assertTrue(runCatching{SelectedProductSpecs.read("https://shop.example/item",CatalogKind.WALLPAPER,"<h1>Flowers</h1>","","p")}.isFailure)
        assertTrue(runCatching{SelectedProductSpecs.read("https://shop.example/item",CatalogKind.PARQUET,"<h1>Oak parquet</h1>","Width: 180 mm","p","4006559495249")}.isFailure)
    }
}
