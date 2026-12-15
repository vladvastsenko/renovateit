package fi.vladi.renovateit.geometry
import org.junit.Assert.*
import org.junit.Test
class TechnicalPrintTest{
    @Test fun physicalScale(){
        assertEquals(40.0,1000000*TechnicalPrint.pointsPerMicrometre(DrawingScale.S25)*25.4/72,1e-8)
        assertEquals(50.0,1000000*TechnicalPrint.pointsPerMicrometre(DrawingScale.S20)*25.4/72,1e-8)
        assertEquals(20.0,1000000*TechnicalPrint.pointsPerMicrometre(DrawingScale.S50)*25.4/72,1e-8)
        assertTrue(TechnicalPrint.fits(5000000.0,3000000.0,DrawingPaper.A4,DrawingScale.S25))
        assertFalse(TechnicalPrint.fits(10000000.0,6000000.0,DrawingPaper.A4,DrawingScale.S25))
        assertTrue(TechnicalPrint.fits(10000000.0,6000000.0,DrawingPaper.A3,DrawingScale.S50))
    }
}
