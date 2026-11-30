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
    @Test fun conflictingWidthsRejected(){
        val p=OfficialProductSource.normalize("https://www.kahrs.com/fi/tuote/tammi-clay",CatalogKind.PARQUET)
        assertTrue(runCatching{OfficialProductSource.parse(p,"""<h1>Oak parquet</h1><dl><dt>Width</dt><dd>200 mm</dd><dt>Width</dt><dd>185 mm</dd><dt>Length</dt><dd>2423 mm</dd></dl>""")}.isFailure)
    }
}
