package fi.vladi.renovateit.math

import org.junit.Assert.*
import org.junit.Test

class StorePageResolverTest {
    private val page = "https://www.bauhaus.fi/sisamaali-tikkurila-remontti-assa-2-7-l"
    private val html = """
        <h1>Sisämaali Tikkurila Remontti-Ässä 2,7 l</h1>
        <script type="application/ld+json">{"@type":"Product","url":"https://www.bauhaus.fi/sisamaali-tikkurila-remontti-assa-2-7-l","name":"Sisämaali Tikkurila Remontti-Ässä 2,7 l","gtin13":"6408070001615","image":"/images/remontti-assa.webp"}</script>
        <table>
          <tr><th>Tuotemerkki</th><td>TIKKURILA</td></tr>
          <tr><th>Tuotenumero</th><td>1561920</td></tr>
          <tr><th>EAN</th><td>6408070001615</td></tr>
          <tr><th>Koko</th><td>2,7 l</td></tr>
          <tr><th>Riittoisuus</th><td>10 m²/l</td></tr>
        </table>
    """.trimIndent()

    @Test fun missingDomReusesOnePublicResponseForSpecsAndPhoto() {
        var requests = 0
        val payload = StorePageResolver.resolve(page, "", CatalogKind.PAINT) { url, redirect ->
            requests++
            redirect(url) to html
        }
        val card = RetailProductSource.parse(payload.url, CatalogKind.PAINT, payload.html, "test")
        assertEquals(1, requests)
        assertEquals("2.7", card.volume)
        assertEquals("10", card.rate)
        assertTrue(card.readyForCalculation)
        assertEquals(listOf("https://www.bauhaus.fi/images/remontti-assa.webp"),
            StoreImageLinks.candidates(payload.url, payload.html, card.barcode))
    }

    @Test fun renderedSnapshotDoesNotRequestPageAgain() {
        val payload = StorePageResolver.resolve(page, html, CatalogKind.PAINT) { _, _ ->
            error("Unexpected network request")
        }
        assertEquals(StorePagePayload(page, html), payload)
    }

    @Test fun refusesUnapprovedNetworkHostAndCrossStoreRedirect() {
        var requested = false
        assertTrue(runCatching {
            StorePageResolver.resolve("https://example.com/product", "", CatalogKind.PAINT) { _, _ ->
                requested = true
                page to html
            }
        }.isFailure)
        assertFalse(requested)
        assertTrue(runCatching {
            StorePageResolver.resolve(page, "", CatalogKind.PAINT) { _, _ ->
                "https://www.stark-suomi.fi/tuote/test" to html
            }
        }.isFailure)
    }
}
