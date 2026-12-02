package fi.vladi.renovateit.math
import org.junit.Test
import org.junit.Assert.*
class ProjectMarketTest{
    @Test fun independentCountryCurrencyAndNoImplicitConversion(){
        val market=ProjectMarket("DE","SEK")
        assertEquals("19.99",market.priceFrom("19.99","SEK"))
        assertEquals("0",market.priceFrom("19.99","EUR"))
        assertTrue(runCatching{ProjectMarket("DE","XXX")}.isFailure)
    }
    @Test fun legacyAndCurrencyVariants(){
        val base=CatalogMaterial("a",CatalogKind.TILE,"Tile",width="600",length="300",pack="8",price="12",tileUse=TileUse.WALL)
        val other=base.copy(id="b",currency="PLN")
        val paint=CatalogMaterial("p",CatalogKind.PAINT,"Paint",volume="10",rate="8",price="90",currency="GBP")
        val wet=CatalogMaterial("w",CatalogKind.WATERPROOFING,"Membrane",pack="15",wetUnit="KG",currency="SEK")
        val list=listOf(base,other,paint,wet)
        assertEquals(list,CatalogCodec.decode(CatalogCodec.encode(list)))
        assertEquals("EUR",CatalogCodec.decode(CatalogCodec.encode(listOf(base))).single().currency)
        assertEquals("0",other.priceIn("EUR"));assertEquals("12",other.priceIn("PLN"))
    }
}
