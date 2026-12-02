package fi.vladi.renovateit.math
import org.junit.Test
import org.junit.Assert.*
class StoreDraftTest{
    @Test fun exactBarcodeAndPackage(){
        assertTrue(StoreDraft.sameVerifiedCode("4006559495249","04006559495249"))
        assertFalse(StoreDraft.sameVerifiedCode("123","123"))
        assertFalse(StoreDraft.sameVerifiedCode("4006559495249","4006381333931"))
        val paint=CatalogMaterial("p",CatalogKind.PAINT,"Paint",volume="9",rate="10")
        assertTrue(StoreDraft.compatibleLabel(paint,LabelFacts(volume="9.0")))
        assertTrue(StoreDraft.compatibleLabel(paint,LabelFacts()))
        assertFalse(StoreDraft.compatibleLabel(paint,LabelFacts(volume="2.7")))
        val wet=CatalogMaterial("w",CatalogKind.WATERPROOFING,"Membrane",pack="10",wetUnit="KG")
        assertFalse(StoreDraft.compatibleLabel(wet,LabelFacts(pack="10",wetUnit="L")))
        val tile=CatalogMaterial("t",CatalogKind.TILE,"Tile",width="300",length="600",pack="8")
        assertFalse(StoreDraft.compatibleLabel(tile,LabelFacts(width="300",length="600",pack="4")))
    }
}
