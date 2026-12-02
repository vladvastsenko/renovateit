package fi.vladi.renovateit.math

import org.junit.Assert.*
import org.junit.Test

class RoomLengthInputTest {
    @Test fun roomCentimetresAndImperialRoundTrip() {
        assertEquals(4_000_000L,RoomLengthInput.parse("400",true))
        assertEquals(2_505_000L,RoomLengthInput.parse("250,5",true))
        assertEquals(900_000L,RoomLengthInput.parse("90",true))
        assertEquals(2_100_000L,RoomLengthInput.parse("210",true))
        assertEquals(0L,RoomLengthInput.parse("0",true))
        assertEquals(-25_000L,RoomLengthInput.parse("-2.5",true))
        assertEquals(25_400L,RoomLengthInput.parse("1",false))
        for(metric in listOf(true,false))for(n in listOf(0L,1L,-1L,4_000_001L,2_500_000L,900_000L)){
            assertEquals(n,RoomLengthInput.parse(RoomLengthInput.format(n,metric),metric))
        }
        assertEquals("400",RoomLengthInput.format(4_000_000L,true))
        assertEquals("cm",RoomLengthInput.unit(true))
    }
}
