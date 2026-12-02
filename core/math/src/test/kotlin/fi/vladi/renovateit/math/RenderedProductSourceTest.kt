package fi.vladi.renovateit.math

import org.junit.Assert.*
import org.junit.Test

class RenderedProductSourceTest{
    private val url="https://shop.example/paint/123"
    private val html="""<h1>Wall paint 9 L</h1><script type="application/ld+json">{"@graph":[{"@type":"Product","name":"Wall paint 9 L","url":"https://shop.example/paint/123","brand":{"name":"Brand"},"gtin13":"4006559495249","additionalProperty":[{"name":"Coverage","value":"10","unitText":"m²/L"}]},{"@type":"Product","name":"Different paint 3 L","gtin13":"4006381333931"}]}</script>"""
    @Test fun renderedProductOnUnknownShop(){
        val v=RenderedProductSource.parse(url,CatalogKind.PAINT,html,"p","4006559495249","SEK")
        assertEquals("9",v.volume);assertEquals("10",v.rate);assertEquals("4006559495249",v.barcode)
        assertEquals("SEK",v.currency);assertEquals("0",v.price);assertTrue(v.readyForCalculation)
    }
    @Test fun rejectsSearchResultsAndMismatchedCode(){
        assertTrue(runCatching{RenderedProductSource.parse(url,CatalogKind.PAINT,html.replace("<h1>Wall paint 9 L</h1>","<h1>Search results</h1>"),"p")}.isFailure)
        assertTrue(runCatching{RenderedProductSource.parse(url,CatalogKind.PAINT,html,"p","4006381333931")}.isFailure)
        assertTrue(runCatching{RenderedProductSource.parse(url,CatalogKind.PAINT,html.replace("\"gtin13\":\"4006559495249\"","\"gtin13\":\"4006559495249\",\"gtin\":\"4006381333931\""),"p")}.isFailure)
    }
    @Test fun ignoresShippingAndUnknownFields(){
        val v=RenderedProductSource.parse(url,CatalogKind.PAINT,html.replace("\"Coverage\"","\"Shipping volume\""),"p")
        assertEquals("",v.rate);assertFalse(v.readyForCalculation)
    }
}
