package fi.vladi.renovateit.math
import org.junit.Assert.*
import org.junit.Test
class StartupWelcomeTest {
    @Test fun durationAndRestoration(){
        assertEquals(2000L,StartupWelcome.DURATION_MS)
        assertEquals(2000L,StartupWelcome.remaining(12000,10000))
        assertEquals(750L,StartupWelcome.remaining(12000,11250))
        assertEquals(0L,StartupWelcome.remaining(12000,12001))
        assertEquals(2000L,StartupWelcome.remaining(12000,0))
    }
}
