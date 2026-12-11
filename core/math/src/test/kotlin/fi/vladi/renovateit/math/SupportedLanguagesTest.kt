package fi.vladi.renovateit.math

import org.junit.Assert.*
import org.junit.Test

class SupportedLanguagesTest {
    @Test fun all25LanguagesHaveNativeNames() {
        assertEquals("en fi ru et sv nb da de fr es it pl lt lv nl pt cs sk hu ro bg hr sl el uk".split(" "), SupportedLanguages.tags.toList())
        assertEquals(25, SupportedLanguages.names.size)
        assertTrue(SupportedLanguages.names.values.all { it.isNotBlank() })
    }
}
