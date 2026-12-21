package fi.vladi.renovateit.math

import org.junit.Assert.*
import org.junit.Test

class PanelCatalogTest {
    @Test fun panelCardRoundTripsWithWorkingWidthAndKeepsExactDimensionsInEitherUnitSystem() {
        val board=CatalogMaterial("board",CatalogKind.PANELING,"Pine",width="95.125",length="2700")
        val paint=CatalogMaterial("paint",CatalogKind.PAINT,"Primer sample",volume="3",rate="8")
        val restored=CatalogCodec.decode(CatalogCodec.encode(listOf(board,paint)))
        assertEquals(listOf(board,paint),restored)
        assertTrue(restored.first().readyForCalculation)
        val (width,length)=restored.first().panelDimensionsMicrometres()
        assertEquals(95_125L,width)
        assertEquals(2_700_000L,length)
        for(metric in listOf(true,false)){
            assertEquals(width,RoomLengthInput.parse(RoomLengthInput.format(width,metric),metric))
            assertEquals(length,RoomLengthInput.parse(RoomLengthInput.format(length,metric),metric))
        }
    }

    @Test fun panelCardRejectsMissingAndOutOfRangeDimensionsAndRejectsUnsupportedPricing() {
        fun rejects(width:String,length:String,price:String="0")=assertTrue(runCatching {
            CatalogMaterial("board",CatalogKind.PANELING,"Pine",width=width,length=length,price=price)
        }.isFailure)
        rejects("","2700")
        rejects("9.99","2700")
        rejects("1000.01","2700")
        rejects("95","99")
        rejects("95","20001")
        rejects("95","2700","4.99")
        assertTrue(CatalogMaterial("edge",CatalogKind.PANELING,"Pine",width="10",length="20000").readyForCalculation)
    }
}
