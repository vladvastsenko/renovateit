package fi.vladi.renovateit.math
import org.junit.Assert.*
import org.junit.Test

class RetailPackageTest{
    // Reduced factual fixture from the public Estonian product specification, 2026-12-04.
    @Test fun narvikPublishedPackageAreaSurvivesWithoutPieceCount(){
        val url="https://www.bauhaus.ee/laminaatparkett-logoclic-mand-narvik-8-mm"
        val html="""<h1>Laminaatparkett Logoclic mänd Narvik 8 mm</h1><ul><li>Pakis: 2,22 m2</li></ul>
            <table><tr><th>Pikkus</th><td>1285 mm</td></tr><tr><th>Laius</th><td>192 mm</td></tr>
            <tr><th>Paksus</th><td>8 mm</td></tr><tr><th>EAN</th><td>4042456402379</td></tr></table>"""
        val card=SelectedProductSpecs.read(url,CatalogKind.LAMINATE,html,"")
        assertEquals(listOf("192","1285","8","2.22",""),listOf(card.width,card.length,card.thicknessMm,card.packAreaM2,card.pack))
        assertEquals(5L, Procurement.packs("9.00".toBigDecimal(),card.packAreaM2.toBigDecimal()))
    }
    @Test fun exactCometCase(){
        val url="https://www.bauhaus.fi/laminaatti-tammi-comet-7-1-x-195-x-1288-mm"
        val html="""<h1>Laminaatti Tammi Comet 7+1 x 195 x 1288 mm</h1><table><tr><th>Tuotenumero</th><td>1549880</td></tr><tr><th>Mitat</th><td>1288 x 195 x 8 mm ( P x L x Paks. )</td></tr><tr><th>EAN</th><td>4042456597327</td></tr><tr><th>Pituus</th><td>1288 mm</td></tr><tr><th>Leveys</th><td>195 mm</td></tr></table>"""
        val visible="Määrä\n2.26 M2\nTekniset tiedot\nTuotenumero\n1549880\nEAN\n4042456597327\nPituus\n1288 mm\nLeveys\n195 mm\nArvostelut\nSamankaltaiset tuotteet\nMäärä\n9.2 M2"
        val card=RetailProductSource.parse(url,CatalogKind.LAMINATE,html,"comet",visible=visible,quantityOne=true)
        assertEquals("195",card.width);assertEquals("1288",card.length);assertEquals("",card.pack);assertEquals("2.26",card.packAreaM2)
        assertEquals("4042456597327",card.barcode)
        // A confirmed area is sufficient for calculating flooring cartons without inventing a plank count.
        assertTrue(card.readyForCalculation)
        val divOnly=RetailProductSource.parse(url,CatalogKind.LAMINATE,"<h1>Laminaatti Tammi Comet 7+1 x 195 x 1288 mm</h1>","comet",visible=visible,quantityOne=true)
        assertEquals(card,divOnly)
        assertFalse(RetailProductSource.parse(url,CatalogKind.LAMINATE,html,"comet",visible=visible,quantityOne=false).readyForCalculation)
    }
    @Test fun explicitQuantityMustAgreeWithPublishedArea(){
        assertEquals(true,RetailPackage.agrees("327","1292","2.5349","6"))
        assertEquals(true,RetailPackage.agrees("327","1292","2.53","6"))
        assertEquals(true,RetailPackage.agrees("200","2390","3.346","7"))
        assertEquals(false,RetailPackage.agrees("195","1288","2.30","9"))
        val conflicts=mutableSetOf<String>()
        val card=SelectedProductSpecs.read("https://shop.example/wood",CatalogKind.LAMINATE,"<h1>Laminate</h1>","Width: 195 mm\nLength: 1288 mm\nPieces per pack: 9\nPackage area: 2.30 m²","x",conflicts=conflicts)
        assertEquals("",card.pack);assertFalse(card.readyForCalculation);assertTrue("pack" in conflicts)
    }
    @Test fun roundedAreaOnlyWhenUnique(){
        assertEquals("9",RetailPackage.count("195","1288","2.26"))
        assertEquals("9",RetailPackage.count("195","1288","2,26"))
        assertEquals("",RetailPackage.count("10","10","2.26"))
        assertEquals("",RetailPackage.count("195","1288","2.30"))
        assertEquals("",RetailPackage.count("0","1288","2.26"))
    }
}
