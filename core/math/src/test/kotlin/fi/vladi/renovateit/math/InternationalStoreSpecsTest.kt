package fi.vladi.renovateit.math

import org.junit.Assert.*
import org.junit.Test

class InternationalStoreSpecsTest {
    private fun rows(title:String,vararg values:Pair<String,String>)=
        "<h1>$title</h1><table>"+values.joinToString(""){(key,value)->"<tr><th>$key</th><td>$value</td></tr>"}+"</table>"

    @Test fun frenchScalarDimensionsUseTheirPrintedUnitsNotTheShippingSize(){
        // Public Leroy Merlin 79722355 product specification, simplified as a stable DOM fixture.
        val url="https://www.leroymerlin.fr/produits/sol-stratifie-79722355.html"
        val html=rows("Sol stratifié Chamonix", "Largeur (en cm)" to "21.4","Longueur (en cm)" to "129",
            "Contenance de la boîte (en m²)" to "1.932","Nombre de lames ou dalles dans le pack" to "7",
            "Produit emballé : largeur (en cm)" to "23","Produit emballé : profondeur (en cm)" to "130.5")
        val item=SelectedProductSpecs.read(url,CatalogKind.LAMINATE,html,"")
        assertEquals("214",item.width)
        assertEquals("1290",item.length)
        assertEquals("1.932",item.packAreaM2)
        assertEquals("7",item.pack)
        assertTrue(item.readyForCalculation)
    }

    @Test fun polishStoreFieldsRemainUsableOnUnknownRetailers(){
        // Public Castorama PL 5063022715647 product specification.
        val url="https://www.castorama.pl/panele-podlogowe-laminowane-goodhome-claycross-ac4-2-22-m2/5063022715647_CAPL.prd"
        val html=rows("Panele podłogowe laminowane GoodHome Claycross", "Marka" to "GoodHome","Kod produktu" to "5063022715647",
            "Szerokość produktu" to "192mm","Długość produktu" to "1285mm",
            "Pokrycie" to "2.22m²","Liczba sztuk w opakowaniu" to "9")
        val item=RetailProductSource.parseRendered(url,CatalogKind.LAMINATE,html,"item",currency="PLN")
        assertEquals("192",item.width)
        assertEquals("1285",item.length)
        assertEquals("2.22",item.packAreaM2)
        assertEquals("9",item.pack)
        assertEquals("PLN",item.currency)
        assertTrue(item.readyForCalculation)
    }

    @Test fun explicitImperialMeasurementsAreConvertedWithoutUsingShippingDimensions(){
        val url="https://www.homedepot.com/p/example-flooring/204349970"
        // Fixture for North American product-table headings, not a live Home Depot import.
        val html=rows("Oak laminate flooring", "Product Width (in.)" to "7-3/4 in.", "Product Length (in.)" to "50-5/8 in.",
            "Square Feet per Case" to "24.52", "Shipping width (in.)" to "9")
        val item=SelectedProductSpecs.read(url,CatalogKind.LAMINATE,html,"",currency="USD")
        assertEquals("196.85",item.width)
        assertEquals("1285.875",item.length)
        assertEquals("2.278",item.packAreaM2)
        assertTrue(item.readyForCalculation)
        assertEquals("",RetailPackage.dimension("7-9 in"))
        assertEquals("",RetailPackage.area("24.52 sq ft per pallet"))
    }

    @Test fun finnishProductDimensionsAndPackLabels(){
        val html=rows("Laminaatti", "Tuotteen leveys (mm)" to "190","Tuotteen pituus (mm)" to "1200",
            "Paketin pinta-ala" to "1.824 m²","Kpl pakkauksessa" to "8","Pakkauksen leveys" to "200 mm")
        val item=SelectedProductSpecs.read("https://example.fi/laminaatti",CatalogKind.LAMINATE,html,"")
        assertEquals("190",item.width)
        assertEquals("1200",item.length)
        assertEquals("1.824",item.packAreaM2)
        assertEquals("8",item.pack)
        assertTrue(item.readyForCalculation)
    }
    @Test fun conflictingProductWidthRemainsUnknown(){
        val url="https://other.example/floor/sku"
        val html=rows("Oak laminate 200 x 1000 mm", "Brand" to "Brand","Sku" to "sku",
            "Width" to "200 mm","Largeur (en cm)" to "25","Length" to "1 m","Package area" to "2 m²")
        val item=RetailProductSource.parseRendered(url,CatalogKind.LAMINATE,html,"item")
        assertEquals("",item.width)
        assertFalse(item.readyForCalculation)
    }
}
