package fi.vladi.renovateit.math
import org.junit.Test
import org.junit.Assert.*
class MaterialLabelParserTest{
    @Test fun checksGtinAndPreservesLeadingZeros(){
        assertEquals("04006381333931",MaterialLabelParser.gtin("4006381333931"))
        assertNull(MaterialLabelParser.gtin("4006381333932"))
        assertTrue(MaterialLabelParser.sameCode("036000291452","0036000291452"))
        assertFalse(MaterialLabelParser.sameCode("4006381333931","4006381333932"))
    }
    @Test fun paintUnitsAndRanges(){
        val v=MaterialLabelParser.parse("Tikkurila\n2,7 L\n10 m²/L",CatalogKind.PAINT,listOf("Tikkurila"))
        assertEquals("Tikkurila",v.brand);assertEquals("2.7",v.volume);assertEquals("10",v.rate)
        val range=MaterialLabelParser.parse("900 ml\n8–12 m²/l",CatalogKind.PRIMER)
        assertEquals("0.9",range.volume);assertEquals("",range.rate)
        assertEquals("",MaterialLabelParser.parse("0.9 L / 2.7 L",CatalogKind.PAINT).volume)
        assertEquals("",MaterialLabelParser.parse("10 m²/l",CatalogKind.PAINT).volume)
    }
    @Test fun dimensionsPackAndArticle(){
        val v=MaterialLabelParser.parse("Art. no: P108162\n30 × 60 cm\n8 pcs/box",CatalogKind.TILE)
        assertEquals("300",v.width);assertEquals("600",v.length);assertEquals("8",v.pack);assertEquals("P108162",v.article)
        val ambiguous=MaterialLabelParser.parse("30 x 60 cm\n60 x 60 cm",CatalogKind.TILE)
        assertEquals("",ambiguous.width);assertEquals("",ambiguous.length)
        assertEquals("",MaterialLabelParser.parse("30 x 60",CatalogKind.TILE).width)
    }
    @Test fun boardDimensionsExcludeThicknessAndRetainOrientation(){
        for(text in listOf("2390 x 200 x 13 mm","13 x 200 x 2390 mm","200 x 2390 mm","2390 x 200 mm")){
            val v=MaterialLabelParser.parse(text,CatalogKind.PARQUET)
            assertEquals(text,"200",v.width);assertEquals(text,"2390",v.length)
        }
        val invalid=MaterialLabelParser.parse("2390 x 200 x 120 mm",CatalogKind.PARQUET)
        assertEquals("",invalid.width);assertEquals("",invalid.length)
    }
    @Test fun wallpaperAndCodec(){
        val v=MaterialLabelParser.parse("0.53 m x 10.05 m\nrapport: 64 cm\noffset: 32 cm",CatalogKind.WALLPAPER)
        assertEquals("530",v.width);assertEquals("10050",v.length);assertEquals("640",v.repeat);assertEquals("320",v.offset)
        val card=CatalogMaterial("label",CatalogKind.WALLPAPER,"Paper",width=v.width,length=v.length,repeat=v.repeat,offset=v.offset)
        assertTrue(card.readyForCalculation);assertEquals(listOf(card),CatalogCodec.decode(CatalogCodec.encode(listOf(card))))
    }
    @Test fun brandMatchingDoesNotGuess(){
        assertTrue(MaterialLabelParser.containsPhrase("SCHÖNOX Q8","Schonox"))
        assertFalse(MaterialLabelParser.containsPhrase("Harmony 20","Harmony 2"))
        assertEquals("",MaterialLabelParser.parse("Kiilto / Weber",CatalogKind.TILE,listOf("Kiilto","Weber")).brand)
    }
}
