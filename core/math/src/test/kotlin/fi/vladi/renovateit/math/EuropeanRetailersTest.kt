package fi.vladi.renovateit.math
import org.junit.Test
import org.junit.Assert.*
class EuropeanRetailersTest{
    @Test fun countriesAndRoutes(){
        assertTrue(EuropeanRetailers.countries.size>=25)
        assertTrue(EuropeanRetailers.forCountry("EE").any{it.domain=="espak.ee"})
        assertEquals("https://www.leroymerlin.fr/produits/peinture-mur-blanc-10l-82005921.html",RetailProductSource.normalize("https://www.leroymerlin.fr/produits/peinture-mur-blanc-10l-82005921.html?tracking=1"))
        assertTrue(runCatching{RetailProductSource.normalize("https://www.leroymerlin.fr/produits/peinture-p.html")}.isFailure)
        assertTrue(runCatching{RetailProductSource.normalize("https://www.hornbach.de.evil.example/p/farbe/123456/")}.isFailure)
        assertTrue(runCatching{RetailProductSource.normalize("https://www.hornbach.de/p/../123456/")}.isFailure)
        assertTrue(runCatching{RetailProductSource.normalize("https://www.castorama.pl/product-123")}.isFailure)
    }
    @Test fun frenchAndPolishFields(){
        val fr=RetailProductSource.parse("https://www.leroymerlin.fr/produits/peinture-mur-blanc-10l-82005921.html",CatalogKind.PAINT,
            """<h1>Peinture mur blanc 10 l</h1><table><tr><th>Marque du produit</th><td>LUXENS</td></tr><tr><th>Capacité (en L)</th><td>10</td></tr><tr><th>Rendement (en m²/l)</th><td>10</td></tr></table>""","fr")
        assertEquals("10",fr.volume);assertEquals("10",fr.rate);assertEquals("LUXENS",fr.brand);assertTrue(fr.readyForCalculation)
        val pl=RetailProductSource.parse("https://www.leroymerlin.pl/produkty/farba-luxens-akrylowa-biala-10-l-85152462.html",CatalogKind.PAINT,
            """<h1>Farba Luxens 10 l</h1><dl><dt>Marka produktu</dt><dd>LUXENS</dd><dt>Pojemność (w l)</dt><dd>10</dd><dt>Wydajność</dt><dd>8–12 m²/l</dd></dl>""","pl")
        assertEquals("10",pl.volume);assertEquals("",pl.rate);assertFalse(pl.readyForCalculation)
    }
    @Test fun britishProductPage(){
        val url="https://www.diy.com/departments/dulux-trade-essentials-white-matt-wall-contract-emulsion-10l/5010212674307_BQ.prd"
        val p=RetailProductSource.parse(url,CatalogKind.PAINT,
            """<h1>Dulux Trade Essentials White Matt Wall Contract emulsion paint, 10L</h1><table><tr><th>Brand</th><td>Dulux Trade</td></tr><tr><th>Product code</th><td>5010212674307</td></tr><tr><th>Volume</th><td>10000ml</td></tr><tr><th>Coverage per litre</th><td>13m²/L</td></tr><tr><th>Coverage</th><td>130m²</td></tr></table>""","gb")
        assertEquals("10",p.volume);assertEquals("13",p.rate);assertEquals("0",p.price)
    }
    @Test fun swedishAndFinnishRoutes(){
        val se=RetailProductSource.parse("https://www.bauhaus.se/vaggfarg-col-r-prfct-wall-mjukmossa-10l",CatalogKind.PAINT,
            """<h1>Väggfärg 10L</h1><table><tr><td>Varumärke</td><td>COL.R</td></tr><tr><td>Artikelnummer</td><td>1528878</td></tr><tr><td>EAN-nr</td><td>7319740101162</td></tr><tr><td>Volym (l)</td><td>10</td></tr></table>""","se")
        assertEquals("10",se.volume);assertEquals("COL.R",se.brand);assertEquals("7319740101162",se.barcode)
        assertEquals("https://www.k-rauta.fi/tuote/paint/123",RetailProductSource.normalize("https://www.k-rauta.fi/tuote/paint/123"))
    }
}
