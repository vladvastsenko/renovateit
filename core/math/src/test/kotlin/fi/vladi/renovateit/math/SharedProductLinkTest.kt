package fi.vladi.renovateit.math
import org.junit.Test
import org.junit.Assert.*
class SharedProductLinkTest{
    @Test fun shareTextWithOneProduct(){
        assertEquals("https://www.bauhof.ee/et/p/619036/paint",SharedProductLink.fromText("Paint\nhttps://www.bauhof.ee/et/p/619036/paint"))
        assertNull(SharedProductLink.fromText("https://one.example/a https://two.example/b"))
        assertNull(SharedProductLink.fromText("http://www.bauhof.ee/paint"))
        assertNull(SharedProductLink.fromText("https://evil.example@www.bauhof.ee/paint"))
        assertNull(SharedProductLink.fromText("https://127.0.0.1/paint"))
        assertNull(SharedProductLink.fromText("https://server.local/paint"))
    }
}
