package fi.vladi.renovateit.math
import org.junit.Test
import org.junit.Assert.*
class ProductBarcodeTest{
    @Test fun exactCodeRequired(){
        assertEquals("4006559495249",ProductBarcode.resolve(listOf("4006559495249"),"4006559495249"))
        assertTrue(runCatching{ProductBarcode.verify("4006559495249","")}.isFailure)
        assertTrue(runCatching{ProductBarcode.verify("4006559495249","4006381333931")}.isFailure)
        assertEquals("",ProductBarcode.resolve(listOf("4006559495249, 4006381333931")))
        assertEquals("4006381333931",ProductBarcode.resolve(listOf("4006559495249, 4006381333931"),"4006381333931"))
        assertEquals("",ProductBarcode.resolve(listOf("4006381333932")))
    }
    @Test fun singleProductMicrodataNotRecommendations(){
        val url="https://www.obi.de/p/8564627/obi-wandfarbe-arcticweiss-weiss-matt-10-l"
        val html="""<h1>Wandfarbe 10 l</h1><div itemscope itemtype="https://schema.org/Product"><meta itemprop="gtin13" content="4006559495249"></div>"""
        assertEquals("4006559495249",RetailProductSource.parse(url,CatalogKind.PAINT,html,"one","4006559495249").barcode)
        val ambiguous=html+"""<div itemscope itemtype="https://schema.org/Product"><meta itemprop="gtin13" content="4006381333931"></div>"""
        assertTrue(runCatching{RetailProductSource.parse(url,CatalogKind.PAINT,ambiguous,"ambiguous","4006559495249")}.isFailure)
    }
    @Test fun obiPageAndBarcode(){
        val url="https://www.obi.de/p/8564627/obi-wandfarbe-arcticweiss-weiss-matt-10-l"
        val html="""<h1>OBI Wandfarbe Arcticweiss Weiß Matt 10 l</h1><p>EAN(s): 4006559495249</p><table><tr><th>Inhalt (l)</th><td>10.0 l</td></tr></table>"""
        val v=RetailProductSource.parse(url,CatalogKind.PAINT,html,"obi","4006559495249")
        assertEquals("10",v.volume);assertEquals("4006559495249",v.barcode);assertEquals("",v.rate)
        assertTrue(runCatching{RetailProductSource.parse(url,CatalogKind.PAINT,html,"obi","4006381333931")}.isFailure)
    }
    @Test fun bauhofAndWickes(){
        val ee=RetailProductSource.parse("https://www.bauhof.ee/et/p/619036/seinavarv-sadolin-easycare-10l-valge-matt",CatalogKind.PAINT,
            """<h1>SEINAVÄRV SADOLIN EASYCARE 10L VALGE MATT</h1><table><tr><th>Tootja</th><td>Sadolin</td></tr><tr><th>Tootekood</th><td>619036</td></tr><tr><th>Pakendi suurus</th><td>10</td></tr><tr><th>Pakendi suuruse ühik</th><td>L</td></tr><tr><th>Pakendi laius, cm</th><td>31</td></tr></table>""","ee")
        assertEquals("10",ee.volume);assertEquals("",ee.width);assertEquals("EUR",ee.currency)
        val gb=RetailProductSource.parse("https://www.wickes.co.uk/Wickes-Matt-Emulsion-Paint---Pure-Brilliant-White---10L/p/122427",CatalogKind.PAINT,
            """<h1>Wickes Matt Emulsion Paint - Pure Brilliant White - 10L</h1><ul><li>Size: 10 L</li><li>Brand Name: Wickes</li><li>Coverage per Litre: 13 m2</li><li>Coverage per litre: 11-13m2 (on average)</li></ul>""","gb")
        assertEquals("10",gb.volume);assertEquals("",gb.rate);assertEquals("GBP",gb.currency);assertEquals("0",gb.price)
    }
}
