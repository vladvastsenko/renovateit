package fi.vladi.renovateit.math

import org.junit.Assert.*
import org.junit.Test

class StoreSearchInputTest {
    @Test fun directProductLinksWinOverPrefilledSearch() {
        val link="https://www.homedepot.com/p/example/328056524?"+ "selection=" + "a".repeat(145)
        assertEquals(StoreSearchInput.Open(link),StoreSearchInput.resolve("laminate","  $link\n"))
        assertEquals(StoreSearchInput.Open("https://catalog.example.com/items/53"),
            StoreSearchInput.resolve("wallpaper","catalog.example.com/items/53"))
    }
    @Test fun aShopNameAndDomainRemainSearchableWithoutEnlargingDirectFetchPermission() {
        assertEquals(StoreSearchInput.Search("site:bunnings.com.au tiles"),StoreSearchInput.resolve("tiles","bunnings.com.au"))
        assertEquals(StoreSearchInput.Search("tiles My Local Shop"),StoreSearchInput.resolve("tiles","My Local Shop"))
        assertTrue(StoreSearchInput.resolve("tiles","http://127.0.0.1/") is StoreSearchInput.Search)
        val global=setOf("US","CA","MX","CL","AU","NZ")
        for(country in global)for(shop in EuropeanRetailers.forCountry(country).also{assertTrue(it.isNotEmpty())}){
            assertNull(EuropeanRetailers.importShop(shop.domain))
        }
    }
}
