package fi.vladi.renovateit.math
import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test

class MeasurementsTest {
    private fun d(s: String) = BigDecimal(s)
    @Test fun inchIsExact() { assertEquals(25400L, Length.of(d("1"), LengthUnit.IN).um) }
    @Test fun footIsExact() { assertEquals(304800L, Length.of(d("1"), LengthUnit.FT).um) }
    @Test fun largeAreaDoesNotOverflow() {
        val rect = Rectangle(Length(10_000_000_000), Length(10_000_000_000))
        assertEquals(0, d("100000000").compareTo(rect.areaSquareMetres()))
    }
    @Test fun exactPackageBoundary() { assertEquals(10L, Procurement.packs(d("50"), d("5"))) }
    @Test fun fractionalPackage() { assertEquals(11L, Procurement.packs(d("50.000001"), d("5"))) }
    @Test fun reserveBeforePackaging() { assertEquals(10L, Procurement.packs(d("45"), d("5"), d("10"))) }
    @Test fun zeroRequirement() { assertEquals(0L, Procurement.packs(d("0"), d("5"))) }
    @Test(expected = IllegalArgumentException::class) fun rejectZeroPack() { Procurement.packs(d("1"), d("0")) }
    @Test(expected = IllegalArgumentException::class) fun rejectNegativeLength() { Length(-1) }
    @Test(expected = ArithmeticException::class) fun rejectSubMicrometre() { Length.of(d("0.0001"), LengthUnit.MM) }
    @Test fun paintNeverRoundsDown() { assertEquals(d("0.333334"), Procurement.paintLitres(d("1"), 1, d("3"), d("0"))) }
    @Test fun paintReserve() { assertEquals(d("11.550000"), Procurement.paintLitres(d("42"), 2, d("8"), d("10"))) }
    @Test fun decimalCommaAndSignedCoordinates(){
        assertEquals(d("-12.75"),DecimalInput.parse(" -12,75 "))
        assertEquals(d("0.5"),DecimalInput.parse(".5"))
    }
    @Test fun rejectExponentAndHugeInput(){
        for(v in listOf("1E+1000000000","1,2.3","NaN","1".repeat(65),"0.0000000000001")){
            try{DecimalInput.parse(v);fail("Accepted invalid input")}catch(_:IllegalArgumentException){}
        }
    }
}
