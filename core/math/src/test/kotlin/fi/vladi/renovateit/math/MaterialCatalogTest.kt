package fi.vladi.renovateit.math
import org.junit.Test
import org.junit.Assert.*
class MaterialCatalogTest{
    private val a=CatalogMaterial("a",CatalogKind.TILE,"Плитка","Kiilto","0012345678905",width="600",length="300",pack="8",price="25.50")
    @Test fun roundTripAndLeadingZeros(){
        val b=CatalogMaterial("b",CatalogKind.PAINT,"White",volume="9",rate="10",color="#ffffff",price="55")
        val c=CatalogMaterial("c",CatalogKind.WALLPAPER,"Paper",width="530",length="10050",repeat="640",offset="320")
        assertEquals(listOf(a,b,c),CatalogCodec.decode(CatalogCodec.encode(listOf(a,b,c))))
    }
    @Test fun mergeKeepsExisting(){
        val b=a.copy(id="b",price="99")
        val c=a.copy(id="c",barcode="0123456789012")
        assertEquals(listOf(a,c),CatalogCodec.merge(listOf(a),listOf(b,c)))
    }
    @Test(expected=IllegalArgumentException::class) fun duplicateBarcodeRejected(){CatalogCodec.encode(listOf(a,a.copy(id="b")))}
    @Test(expected=IllegalArgumentException::class) fun negativeDimensionRejected(){a.copy(width="-1")}
    @Test(expected=IllegalArgumentException::class) fun invalidWallpaperOffsetRejected(){CatalogMaterial("x",CatalogKind.WALLPAPER,"Paper",width="530",length="10050",repeat="640",offset="640")}
}
