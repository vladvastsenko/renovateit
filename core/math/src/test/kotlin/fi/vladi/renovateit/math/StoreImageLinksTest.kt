package fi.vladi.renovateit.math
import org.junit.Assert.*
import org.junit.Test
class StoreImageLinksTest{
    @Test fun browserIdentifiedBauhofPhotoWithTableOnlyGtin(){
        val page="https://www.bauhof.ee/et/p/764638/tapeet-as-creation-396081-pintwalls-ii-0-53x10-05m"
        val image="https://www.bauhof.ee/_ipx/f_webp,q_80,fit_inside,s_1536x1010/product/cache/74c1057f7991b4edb2bc7bdaa94de933/7/6/764638_D1_2f7b.jpg"
        val html="""<h1>Wallpaper</h1><img data-renovate-product-image="1" src="$image"><img data-renovate-product-image="1" src="https://bauhof.ee.evil.example/photo.jpg"><img data-renovate-product-image="1" src="https://127.0.0.1/photo.jpg"><img src="https://www.bauhof.ee/logo.jpg">"""
        assertEquals(listOf(image),StoreImageLinks.candidates(page,html,"4006559495249"))
    }
    @Test fun mismatchNeverFallsBackToPhotoHint(){
        val page="https://shop.example/p"
        val html="""<h1>Wallpaper</h1><script type="application/ld+json">{"@type":"Product","name":"Wallpaper","gtin13":"4006559495249","image":"https://shop.example/photo.jpg"}</script><img data-renovate-product-image="1" src="https://shop.example/hint.jpg">"""
        assertTrue(runCatching{StoreImageLinks.candidates(page,html,"4006381333931")}.isFailure)
    }
}
