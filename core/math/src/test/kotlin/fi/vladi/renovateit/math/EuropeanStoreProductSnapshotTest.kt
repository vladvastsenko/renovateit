package fi.vladi.renovateit.math

import org.junit.Assert.*
import org.junit.Test

class EuropeanStoreProductSnapshotTest {
    private val wallpaper = "https://www.bauhof.ee/et/p/705988/tapeet-as-creation-four-seasons-35899-1-0-53x10-05m"
    private val title = "TAPEET AS CREATION FOUR SEASONS 35899-1 0,53X10,05M"
    private val image = "https://media.bauhof.ee/media/catalog/product/cache/74c1057f7991b4edb2bc7bdaa94de933/7/0/705988_E1_e822.jpg"
    // A reduced fixture of factual fields from the public 705988 product page.
    private val html = """
        <meta property="og:url" content="$wallpaper">
        <meta property="og:title" content="$title">
        <meta property="og:type" content="product">
        <meta property="og:image" content="$image">
        <script type="application/ld+json">{"@type":"Product","name":"$title","sku":"705988","gtin13":"4051315350843","brand":{"@type":"Brand","name":"A.S. Création"}}</script>
        <h1>$title</h1>
        <table>
         <tr><th>Mustrisamm, cm</th><th>18.00</th></tr>
         <tr><th>Mustripaigutus</th><th>Otse paigutus</th></tr>
         <tr><th>Paani laius</th><th>53 cm</th></tr>
         <tr><th>Rulli pikkus, cm</th><th>1005.00</th></tr>
        </table>
    """.trimIndent()

    @Test fun bauhofPublicFieldsWorkWithoutVisibleBrowserText() {
        val raw = RenderedProductSource.parse(wallpaper, CatalogKind.WALLPAPER, html, "wp")
        val facts = SelectedProductSpecs.read(wallpaper,CatalogKind.WALLPAPER,html,"",id="facts")
        val merged = StoreSpecMerge.combine(raw,facts)
        assertEquals(listOf("530","10050","180","0"),
            listOf(merged.width,merged.length,merged.repeat,merged.offset))
        assertTrue(merged.readyForCalculation)
        assertEquals(listOf(image), StoreImageLinks.candidates(wallpaper,html,merged.barcode))
        assertEquals(listOf(merged),CatalogCodec.decode(CatalogCodec.encode(listOf(merged))))
    }

    @Test fun openGraphCannotChangeProductIdentityOrImageHost() {
        assertTrue(StoreImageLinks.candidates(wallpaper,html.replace("content=\"$wallpaper\"",
            "content=\"$wallpaper-other\"")).isEmpty())
        assertTrue(StoreImageLinks.candidates(wallpaper,html.replace(image,
            "https://unrelated.example/photo.jpg")).isEmpty())
        assertTrue(runCatching{StoreImageLinks.candidates(wallpaper,html,"4006381333931")}.isFailure)
    }

    @Test fun bauhausStarlightUsesPublishedDimensionsWithoutInventingPackSize() {
        val url="https://www.bauhaus.fi/laminaatti-starlight-7-x-192-x-1285-mm"
        val data="""<h1>Laminaatti Starlight 7 x 192 x 1285 mm</h1><table>
          <tr><th>Mitat</th><td>1285 x 192 x 7 mm</td></tr>
          <tr><th>Pituus</th><td>1285 mm</td></tr><tr><th>Leveys</th><td>192 mm</td></tr>
        </table>"""
        val facts=SelectedProductSpecs.read(url,CatalogKind.LAMINATE,data,"Määrä\n2.47 M2")
        assertEquals("192",facts.width)
        assertEquals("1285",facts.length)
        assertTrue(facts.pack.isBlank())
        assertFalse(facts.readyForCalculation)
    }
}
