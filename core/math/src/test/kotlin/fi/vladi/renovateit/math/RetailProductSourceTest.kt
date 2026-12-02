package fi.vladi.renovateit.math

import org.junit.Test
import org.junit.Assert.*

class RetailProductSourceTest{
    private val url="https://www.bauhaus.fi/sisamaali-tikkurila-remontti-assa-2-7-l"
    private val html="""<h1>Sisämaali Tikkurila Remontti-Ässä 2,7 l</h1><table>
        <tr><th>Tuotemerkki</th><td>TIKKURILA</td></tr>
        <tr><th>Tuotenumero</th><td>1561920</td></tr>
        <tr><th>EAN</th><td>6408070001615</td></tr>
        <tr><th>Koko</th><td>2,7 l</td></tr>
        <tr><th>Riittoisuus</th><td>8–12 m²/l</td></tr></table>"""
    @Test fun exactVariantWithUnknownCoverage(){
        val p=RetailProductSource.parse(url,CatalogKind.PAINT,html,"test")
        assertEquals("2.7",p.volume);assertEquals("6408070001615",p.barcode)
        assertEquals("TIKKURILA",p.brand);assertEquals("",p.rate);assertFalse(p.readyForCalculation)
        assertEquals(listOf(p),CatalogCodec.decode(CatalogCodec.encode(listOf(p))))
        val ready=RetailProductSource.parse(url,CatalogKind.PAINT,html.replace("8–12","10"),"test")
        assertTrue(ready.readyForCalculation)
    }
    @Test fun rejectsWrongHostCategoryAndNonProduct(){
        assertTrue(runCatching{RetailProductSource.normalize("https://www.bauhaus.fi.evil.example/a-b-c")}.isFailure)
        assertTrue(runCatching{RetailProductSource.redirect(url,"https://www.stark-suomi.fi/tuote/test")}.isFailure)
        assertTrue(runCatching{RetailProductSource.parse(url,CatalogKind.TILE,html,"test")}.isFailure)
        assertTrue(runCatching{RetailProductSource.parse(url,CatalogKind.PAINT,"<h1>Maali</h1>","test")}.isFailure)
    }
    @Test fun wetPackageUnitsAndCyrillicSizes(){
        val w=MaterialLabelParser.parse("15 kg\n0,8 kg/m²",CatalogKind.WATERPROOFING)
        assertEquals("15",w.pack);assertEquals("KG",w.wetUnit);assertEquals("0.8",w.rate)
        val v=MaterialLabelParser.parse("30 × 60 см\n8 шт/упак",CatalogKind.TILE)
        assertEquals("300",v.width);assertEquals("600",v.length);assertEquals("8",v.pack)
    }
}
