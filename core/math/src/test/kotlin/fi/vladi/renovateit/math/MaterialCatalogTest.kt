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
        assertEquals(listOf(a,b,c),CatalogCodec.merge(listOf(a),listOf(b,c)))
        assertEquals(listOf(a),CatalogCodec.merge(listOf(a),listOf(a.copy(price="99"))))
    }
    @Test fun independentVariantsAndIncompleteImportedCards(){
        val variants=(1..20).map{a.copy(id="tile-"+it,name="Tile "+it)}
        val incomplete=a.copy(id="draft",pack="",price="0",sourceUrl="https://www.rako.cz/old-route")
        val paint=CatalogMaterial("paint",CatalogKind.PAINT,"Paint")
        val paper=CatalogMaterial("paper",CatalogKind.WALLPAPER,"Paper",width="530",length="10050",repeat="",offset="")
        val cards=variants+listOf(incomplete,paint,paper)
        assertEquals(cards,CatalogCodec.decode(CatalogCodec.encode(cards)))
        assertTrue(variants.all{it.readyForCalculation})
        assertFalse(incomplete.readyForCalculation);assertFalse(paint.readyForCalculation);assertFalse(paper.readyForCalculation)
        assertTrue(incomplete.copy(pack="8").readyForCalculation)
        assertNotEquals(CatalogIdentity.from(variants[0]).compatibility,CatalogIdentity.from(variants[1]).compatibility)
    }
    @Test(expected=IllegalArgumentException::class) fun negativeDimensionRejected(){a.copy(width="-1")}
    @Test(expected=IllegalArgumentException::class) fun invalidWallpaperOffsetRejected(){CatalogMaterial("x",CatalogKind.WALLPAPER,"Paper",width="530",length="10050",repeat="640",offset="640")}
}
