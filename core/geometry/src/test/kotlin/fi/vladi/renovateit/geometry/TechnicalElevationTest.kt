package fi.vladi.renovateit.geometry
import org.junit.Assert.*
import org.junit.Test
class TechnicalElevationTest{
    @Test fun allWallsMustFitAtTrueScale(){
        val room=RoomPlan.rectangle(3000000,2500000,2200000)
        val wide=RoomPlan.rectangle(8000000,2500000,2200000)
        assertTrue(TechnicalPrint.elevationsFit(listOf(room),DrawingPaper.A4,DrawingScale.S25))
        assertFalse(TechnicalPrint.elevationsFit(listOf(room,wide),DrawingPaper.A4,DrawingScale.S25))
        assertTrue(TechnicalPrint.elevationsFit(listOf(room,wide),DrawingPaper.A3,DrawingScale.S25))
        assertFalse(TechnicalPrint.elevationsFit(emptyList(),DrawingPaper.A4,DrawingScale.S25))
    }
    @Test fun pageMarginsAreReserved(){
        val factor=TechnicalPrint.pointsPerMicrometre(DrawingScale.S25)
        val paper=DrawingPaper.A4
        val w=(paper.widthPt-198)/factor
        val h=(paper.heightPt-255)/factor
        assertTrue(TechnicalPrint.elevationFits(w-.01,h-.01,paper,DrawingScale.S25))
        assertFalse(TechnicalPrint.elevationFits(w+1,h,paper,DrawingScale.S25))
        assertFalse(TechnicalPrint.elevationFits(w,h+1,paper,DrawingScale.S25))
    }
}
