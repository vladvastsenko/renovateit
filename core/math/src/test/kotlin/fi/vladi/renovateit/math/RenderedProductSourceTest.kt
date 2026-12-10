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
    @Test fun selectedProductImagesOnly(){
        val withImage=html.replace("\"brand\":{\"name\":\"Brand\"}","\"image\":[\"/photos/paint.jpg\",\"https://cdn.example/paint.webp\",\"http://unsafe.example/photo.jpg\"],\"brand\":{\"name\":\"Brand\"}")
            .replace("\"name\":\"Different paint 3 L\"","\"name\":\"Different paint 3 L\",\"image\":\"/wrong.jpg\"")
        assertEquals(listOf("https://shop.example/photos/paint.jpg","https://cdn.example/paint.webp"),RenderedProductSource.imageUrls(url,withImage,"4006559495249"))
        assertTrue(runCatching{RenderedProductSource.imageUrls(url,withImage,"4006381333931")}.isFailure)
    }
    @Test fun packageCountIndependentOfRetailer(){
        val url="https://other.example/floor/123"
        val html="""<h1>Oak laminate</h1><script type="application/ld+json">{"@type":"Product","name":"Oak laminate","gtin13":"4006559495249","additionalProperty":[{"name":"Width","value":"195","unitText":"mm"},{"name":"Length","value":"1288","unitText":"mm"},{"name":"Package area","value":"2.26","unitText":"m²"}]}</script>"""
        val v=RenderedProductSource.parse(url,CatalogKind.LAMINATE,html,"p")
        assertEquals("195",v.width);assertEquals("1288",v.length);assertEquals("",v.pack);assertEquals("2.26",v.packAreaM2)
        val visible="""<h1>Oak laminate</h1><table><tr><th>EAN</th><td>4006559495249</td></tr><tr><th>Width</th><td>195 mm</td></tr><tr><th>Length</th><td>1288 mm</td></tr><tr><th>Package area</th><td>2.26 m²</td></tr></table>"""
        val r=RetailProductSource.parseRendered(url,CatalogKind.LAMINATE,visible,"p")
        assertEquals("",r.pack);assertEquals("2.26",r.packAreaM2)
        assertTrue(runCatching{RetailProductSource.normalize(url)}.isFailure)
    }
    @Test fun explicitSchemaUnitsAndNestedQuantitiesReachTheConstructor(){
        val label="""<h1>Oak laminate</h1><script type="application/ld+json">
            {"@type":"Product","name":"Oak laminate","gtin13":"4006559495249",
            "width":{"@type":"QuantitativeValue","value":19.2,"unitCode":"CMT"},
            "additionalProperty":[{"name":"Product length","value":{"@type":"QuantitativeValue","value":1285,"unitCode":"MMT"}},
            {"name":"Area per pack","value":2.22,"unitCode":"MTK"},{"name":"Liczba sztuk w opakowaniu","value":9},
            {"name":"Shipping width","value":32,"unitCode":"CMT"}]}
            </script>"""
        val item=RenderedProductSource.parse("https://other.example/floor/sku",CatalogKind.LAMINATE,label,"p")
        assertEquals("192",item.width);assertEquals("1285",item.length)
        assertEquals("9",item.pack);assertEquals("2.22",item.packAreaM2);assertTrue(item.readyForCalculation)
    }
    @Test fun openGraphFallbackStillRequiresSameSelectedProductAndUrl(){
        val metadata="""<meta property="og:url" content="$url">
            <meta property="og:title" content="Wall paint 9 L"><meta property="og:type" content="product">
            <meta property="og:image" content="/images/selected.jpg">"""
        assertEquals(listOf("https://shop.example/images/selected.jpg"),
            StoreImageLinks.candidates(url,html+metadata,"4006559495249"))
        assertTrue(StoreImageLinks.candidates(url,html+metadata.replace(url,"https://shop.example/different")).isEmpty())
    }
    @Test fun ignoresShippingAndUnknownFields(){
        val v=RenderedProductSource.parse(url,CatalogKind.PAINT,html.replace("\"Coverage\"","\"Shipping volume\""),"p")
        assertEquals("",v.rate);assertFalse(v.readyForCalculation)
    }
}
