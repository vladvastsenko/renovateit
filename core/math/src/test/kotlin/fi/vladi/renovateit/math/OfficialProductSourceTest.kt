package fi.vladi.renovateit.math

import org.junit.Assert.*
import org.junit.Test

class OfficialProductSourceTest{
    @Test fun listingFiltersExternalLinksAndDuplicates(){
        val brand=OfficialBrand.BORASTAPETER
        val base=requireNotNull(OfficialProductSource.listing(brand))
        val found=OfficialProductSource.links(brand,base,"""<a href="/en/products/herman-8730">Herman</a><a href="/en/products/herman-8730?utm=x">Duplicate</a><a href="https://evil.test/en/products/other">External</a><a href="/en/collections/foo">Collection</a>""")
        assertEquals(1,found.size);assertEquals("Herman",found.single().title)
        assertEquals("https://www.borastapeter.com/en/products/herman-8730",found.single().page.url)
    }
    @Test fun sandbergListingRejectsNavigation(){
        val b=OfficialBrand.SANDBERG
        val found=OfficialProductSource.links(b,requireNotNull(OfficialProductSource.listing(b)),"""<nav><a href="/fi/lastenhuoneen-tapetti">Children</a></nav><article><img src="p.jpg"><a href="/fi/raphael-light-blue">Raphael, Light Blue</a></article>""")
        assertEquals(listOf("Raphael, Light Blue"),found.map{it.title})
    }
    @Test fun borastapeterMetricAndStraightMatch(){
        val page=OfficialProductSource.normalize("https://www.borastapeter.com/en/products/herman-8730?utm_source=x",CatalogKind.WALLPAPER)
        val html="""<h1>Herman</h1><h6>Width (m)</h6><p>0.53</p><h6>Length (m)</h6><p>10.05</p><h6>Pattern repeat (cm)</h6><p>4.82</p><h6>Pattern match</h6><p>Straight match</p>"""
        val v=OfficialProductSource.parse(page,html)
        assertEquals("530",v.width);assertEquals("10050",v.length);assertEquals("48.2",v.repeat);assertEquals("0",v.offset)
        assertFalse(page.url.contains("?"))
    }
    @Test fun sandbergUsesMetricNotRoundedImperial(){
        val page=OfficialProductSource.normalize("https://sandbergwallpaper.com/elmire-soft-blue",CatalogKind.WALLPAPER)
        val v=OfficialProductSource.parse(page,"""<h1>Elmire, Soft Blue</h1><table><tr><th>SKU</th><td>S10148</td></tr><tr><th>Roll Width</th><td>1 ft 9 in / 0.53 m</td></tr><tr><th>Roll Length</th><td>33 ft / 10.05 m</td></tr><tr><th>Pattern Repeat</th><td>21 inches / 53 cm</td></tr><tr><th>Pattern Match</th><td>Half Drop</td></tr></table>""")
        assertEquals("530",v.width);assertEquals("10050",v.length);assertEquals("530",v.repeat);assertEquals("265",v.offset)
        assertEquals("S10148",v.article)
    }
    @Test fun floorPackAreaDoesNotInventCount(){
        val page=OfficialProductSource.normalize("https://www.kahrs.com/fi/b2b/tuote/tammi-clay",CatalogKind.PARQUET)
        val v=OfficialProductSource.parse(page,"""<h1>TAMMI CLAY</h1><p>Tammiparketti, 1 pakkaus = 3.4m²</p><dl><dt>Leveys</dt><dd>200 mm</dd><dt>Pituus</dt><dd>2423 mm</dd></dl>""")
        assertEquals("200",v.width);assertEquals("2423",v.length);assertEquals("3.4",v.packageArea);assertEquals("",v.pack)
        val saved=CatalogMaterial("x",CatalogKind.PARQUET,"Clay",width=v.width,length=v.length,pack="7",sourceUrl=v.page.url)
        assertEquals(saved,CatalogCodec.decode(CatalogCodec.encode(listOf(saved))).single())
    }
    @Test fun finnishSandbergLabels(){
        val p=OfficialProductSource.normalize("https://sandbergwallpaper.com/fi/raphael-light-blue",CatalogKind.WALLPAPER)
        val v=OfficialProductSource.parse(p,"""<h1>Raphael, Light Blue</h1><table><tr><th>Varastonimike</th><td>444-36</td></tr><tr><th>Kuvion toistuminen</th><td>21 tuumaa / 53 cm</td></tr><tr><th>Kuvion kohdistus</th><td>vuorokohdistus</td></tr><tr><th>Rullan pituus</th><td>33 jalkaa / 10,05 m</td></tr><tr><th>Rullan leveys</th><td>1 ft 9 in / 0,53 m</td></tr></table>""")
        assertEquals("444-36",v.article);assertEquals("530",v.width);assertEquals("10050",v.length);assertEquals("530",v.repeat);assertEquals("265",v.offset)
    }
    @Test fun europeanColeSonInlineDimensions(){
        val p=OfficialProductSource.normalize("https://cole-and-son.com/en-eu/products/pavo-parade-roll",CatalogKind.WALLPAPER)
        val v=OfficialProductSource.parse(p,"""<h1>Pavo Parade</h1><p>Roll Length: 10 m</p><p>Roll Width: 0.52 m</p><p>Pattern Repeat: 76.2 cm</p><p>Match: Straight</p>""")
        assertEquals("520",v.width);assertEquals("10000",v.length);assertEquals("762",v.repeat);assertEquals("0",v.offset)
    }
    @Test fun rakoUsesActualNotNominalTileDimensions(){
        val p=OfficialProductSource.normalize("https://www.rako.cz/en/dak92900",CatalogKind.TILE)
        val v=OfficialProductSource.parse(p,"""<h1>RAKO Rave DAK92900 fully sintered tile grey 120x120 cm</h1><table><tr><th>Product type</th><td>fully sintered tile</td></tr><tr><th>Dimension (cm)</th><td>120 x 120</td></tr><tr><th>Size (mm)</th><td>1,198 x 1,198 x 8.5</td></tr><tr><th>pc/carton</th><td>2</td></tr><tr><th>m²/carton</th><td>2.88</td></tr></table>""")
        assertEquals("1198",v.width);assertEquals("1198",v.length);assertEquals("2",v.pack);assertEquals("2.88",v.packageArea);assertEquals("DAK92900",v.article)
    }
    @Test fun atlasNominalFormatWithoutInventedPackage(){
        val p=OfficialProductSource.normalize("https://www.atlasconcorde.com/en/ac-collection/boost-stone/clay/matte-sensitech-60x120-9-a6q5",CatalogKind.TILE)
        val v=OfficialProductSource.parse(p,"""<h1>Boost Stone Clay 60x120 Matte Sensitech</h1><dl><dt>Product code</dt><dd>a6q5</dd></dl>""")
        assertEquals("600",v.width);assertEquals("1200",v.length);assertEquals("",v.pack);assertEquals("a6q5",v.article)
    }
    @Test fun quickStepCategoryAndPackaging(){
        val url="https://int.quick-step.com/en/laminate/paluma/qspa925_luma"
        val p=OfficialProductSource.normalize(url,CatalogKind.LAMINATE)
        val v=OfficialProductSource.parse(p,"""<h1>Luma</h1><table><tr><th>Length</th><td>1200 mm</td></tr><tr><th>Width</th><td>215 mm</td></tr><tr><th>m²/pack</th><td>2.322</td></tr><tr><th>Planks/pack</th><td>9</td></tr></table>""")
        assertEquals("215",v.width);assertEquals("1200",v.length);assertEquals("9",v.pack);assertEquals("QSPA925",v.article)
        assertTrue(runCatching{OfficialProductSource.normalize(url,CatalogKind.VINYL)}.isFailure)
    }
    @Test fun internationalKahrsKeepsLegacyFinnishLinks(){
        val p=OfficialProductSource.normalize("https://www.kahrs.com/global/b2b/product/oak-finnveden",CatalogKind.PARQUET)
        val v=OfficialProductSource.parse(p,"""<h1>OAK FINNVEDEN</h1><p>Art.nr 151NDSEK03KW240</p><p>Wood flooring</p><p>1 pack = 2.72m²</p><table><tr><th>Width</th><td>187 mm</td></tr><tr><th>Length</th><td>2420 mm</td></tr><tr><th>Construction</th><td>3-layer parquet</td></tr></table>""")
        assertEquals("187",v.width);assertEquals("2420",v.length);assertEquals("2.72",v.packageArea);assertEquals("",v.pack)
        assertEquals("151NDSEK03KW240",v.article)
        assertEquals(OfficialBrand.KAHRS,OfficialProductSource.normalize("https://www.kahrs.com/fi/b2b/tuote/tammi-clay",CatalogKind.PARQUET).brand)
    }
    @Test fun pergoReadsExplicitUnitsAndChecksVariant(){
        val p=OfficialProductSource.normalize("https://int.pergo.com/en/laminate/visby-uc/l0371-08301_sand-drift-oak",CatalogKind.LAMINATE)
        val html="""<h1>Sand Drift Oak</h1><table><tr><th>Length</th><td>1380 mm</td></tr><tr><th>Width</th><td>190 mm</td></tr><tr><th>Planks/pack</th><td>7 planks</td></tr><tr><th>m²/pack</th><td>1.835 m²</td></tr><tr><th>Floor type</th><td>Laminate</td></tr><tr><th>Commercial code</th><td>L0371-08301</td></tr></table>"""
        val v=OfficialProductSource.parse(p,html)
        assertEquals("190",v.width);assertEquals("1380",v.length);assertEquals("7",v.pack);assertEquals("1.835",v.packageArea)
        assertEquals("L0371-08301",v.article)
        assertTrue(runCatching{OfficialProductSource.parse(p,html.replace("L0371-08301","L0371-08474"))}.isFailure)
        assertTrue(runCatching{OfficialProductSource.parse(p,html.replace(">Laminate<",">Vinyl<"))}.isFailure)
    }
    @Test fun boenThicknessIsNotBoardWidth(){
        val p=OfficialProductSource.normalize("https://boen.com/en/parquet/10156640",CatalogKind.PARQUET)
        val v=OfficialProductSource.parse(p,"""<h1>Plank 181 Oak Transparent</h1><dl><dt>Product category</dt><dd>3-layer parquet</dd><dt>Dimensions</dt><dd>13.2 x 181 x 2200 mm</dd><dt>Article number</dt><dd>10156640</dd></dl>""")
        assertEquals("181",v.width);assertEquals("2200",v.length);assertEquals("",v.pack)
    }
    @Test fun raschGermanDecimalAndHalfDrop(){
        val p=OfficialProductSource.normalize("https://rasch.de/Vliestapete-Ornamente-Blau-Weiss-570533/10-570533/",CatalogKind.WALLPAPER)
        val v=OfficialProductSource.parse(p,"""<h1>Vliestapete Ornamente Blau-Weiß 570533</h1><table><tr><th>Länge:</th><td>10,05 m</td></tr><tr><th>Breite:</th><td>0,53 m</td></tr><tr><th>Material:</th><td>Vlies</td></tr><tr><th>Rapport:</th><td>15,0 cm</td></tr><tr><th>Versatzart:</th><td>versetzter Ansatz</td></tr><tr><th>Versatz:</th><td>7,5 cm</td></tr><tr><th>Produktnummer:</th><td>10-570533</td></tr></table>""")
        assertEquals("530",v.width);assertEquals("10050",v.length);assertEquals("150",v.repeat);assertEquals("75",v.offset)
    }
    @Test fun paradyzSingleTileDimensionsAndPackage(){
        val p=OfficialProductSource.normalize("https://www.paradyz.com/en/products/p108162-invisible-white-gres-szkl-rekt-mat-598x1198-g1",CatalogKind.TILE)
        val html="""<h1>Invisible white gres szkl. rekt. mat</h1><dl><dt>Size</dt><dd>119,8 x 59,8 cm</dd><dt>Purpose</dt><dd>hall, kitchen, bathroom, living room, terrace, floor</dd><dt>Number of products in the packaging</dt><dd>2</dd><dt>m2 in a packaging</dt><dd>1,43</dd></dl>"""
        val v=OfficialProductSource.parse(p,html)
        assertEquals("1198",v.width);assertEquals("598",v.length);assertEquals("2",v.pack);assertEquals("1.43",v.packageArea)
        assertEquals("P108162",v.article)
        assertTrue(runCatching{OfficialProductSource.parse(p,html.replace("terrace, floor","decorations, wall"))}.isFailure)
        assertTrue(runCatching{OfficialProductSource.parse(p,html.replace("119,8 x 59,8 cm","119,8 x 59,8 x 0,9 cm"))}.isFailure)
    }
    @Test fun coleSonQuarterDropAndRandomMatch(){
        val p=OfficialProductSource.normalize("https://cole-and-son.com/en-eu/collections/plain-and-textured-wallpaper/products/moire-roll",CatalogKind.WALLPAPER)
        val html="""<h1>Moire</h1><p>Roll Length: 10.05 m</p><p>Roll Width: 0.53 m</p><p>Pattern Repeat: 53 cm</p><p>Match: Quarter drop</p>"""
        val v=OfficialProductSource.parse(p,html)
        assertEquals("530",v.repeat);assertEquals("132.5",v.offset)
        val random=OfficialProductSource.parse(p,html.replace("Quarter drop","Random"))
        assertEquals("0",random.repeat);assertEquals("0",random.offset)
    }
    @Test fun unspecifiedGermanOffsetIsNotAssumedHalf(){
        val p=OfficialProductSource.normalize("https://rasch.de/Vliestapete-Ornamente-Blau-Weiss-570533/10-570533/",CatalogKind.WALLPAPER)
        val v=OfficialProductSource.parse(p,"""<h1>Vliestapete</h1><dl><dt>Länge</dt><dd>10,05 m</dd><dt>Breite</dt><dd>0,53 m</dd><dt>Material</dt><dd>Vlies</dd><dt>Rapport</dt><dd>15 cm</dd><dt>Versatzart</dt><dd>versetzter Ansatz</dd></dl>""")
        assertEquals("",v.repeat);assertEquals("",v.offset)
    }
    @Test fun unknownMatchNeedsManualConfirmation(){
        val p=OfficialProductSource.normalize("https://sandbergwallpaper.com/elmire-soft-blue",CatalogKind.WALLPAPER)
        val v=OfficialProductSource.parse(p,"""<h1>Elmire</h1><dl><dt>Roll Width</dt><dd>0.53 m</dd><dt>Roll Length</dt><dd>10.05 m</dd><dt>Pattern Repeat</dt><dd>53 cm</dd></dl>""")
        assertEquals("",v.repeat);assertEquals("",v.offset)
    }
    @Test fun rejectsUnsupportedUrls(){
        for(url in listOf("http://sandbergwallpaper.com/elmire","https://sandbergwallpaper.com.evil.test/elmire","https://user@sandbergwallpaper.com/elmire","https://sandbergwallpaper.com:444/elmire","https://127.0.0.1/elmire","https://www.kahrs.com/fi/b2b/tuote/clay")){
            assertTrue(runCatching{OfficialProductSource.normalize(url,CatalogKind.WALLPAPER)}.isFailure)
        }
    }
    @Test fun ambiguousRangesAndAssortmentsAreNotSingleDimensions(){
        val p=OfficialProductSource.normalize("https://www.kahrs.com/global/b2b/product/oak-finnveden",CatalogKind.PARQUET)
        for(width in listOf("185–230 mm","185-230 mm","185/230 mm","185, 230 mm","-185 mm")){
            val html="""<h1>Oak parquet</h1><dl><dt>Width</dt><dd>$width</dd><dt>Length</dt><dd>2420 mm</dd></dl>"""
            assertTrue(width,runCatching{OfficialProductSource.parse(p,html)}.isFailure)
        }
    }
    @Test fun conflictingWidthsRejected(){
        val p=OfficialProductSource.normalize("https://www.kahrs.com/fi/tuote/tammi-clay",CatalogKind.PARQUET)
        assertTrue(runCatching{OfficialProductSource.parse(p,"""<h1>Oak parquet</h1><dl><dt>Width</dt><dd>200 mm</dd><dt>Width</dt><dd>185 mm</dd><dt>Length</dt><dd>2423 mm</dd></dl>""")}.isFailure)
    }
}
