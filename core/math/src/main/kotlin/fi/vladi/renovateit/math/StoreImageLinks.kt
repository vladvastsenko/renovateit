package fi.vladi.renovateit.math

import java.net.URI
import java.util.Locale
import org.jsoup.Jsoup

/** Public images selected by the browser or the selected Product metadata.
 * Host policy is independent of page content; callers must separately approve
 * the retailer/manufacturer product page before native network access. */
object StoreImageLinks{
    /** Specific verified storefront/CDN pair, not a general external-host permission. */
    fun approvedExternalPage(page:String):Boolean=runCatching{
        val uri=URI(SharedProductLink.normalize(page))
        uri.host.lowercase(Locale.ROOT).removePrefix("www.")=="tapetenshop.de"&&
            uri.path.matches(Regex("/[a-zA-Z0-9-]+-[0-9]{10}/?"))
    }.getOrDefault(false)
    fun candidates(page:String,html:String,barcode:String=""):List<String>{
        val base=URI(SharedProductLink.normalize(page))
        val host=base.host.lowercase(Locale.ROOT).removePrefix("www.")
        require(html.length<=4_000_000)
        fun allowed(raw:String):String?=runCatching{
            val url=SharedProductLink.normalize(base.resolve(raw).toString())
            val h=URI(url).host.lowercase(Locale.ROOT).removePrefix("www.")
            val target=URI(url)
            val approvedCdn=approvedExternalPage(page)&&target.host.equals("cdn.new-walls.com",true)&&
                target.rawPath.orEmpty().matches(Regex("""/media/[a-zA-Z0-9/_-]+\.(?:jpg|jpeg|png|webp)""",RegexOption.IGNORE_CASE))
            require(h==host||h.endsWith("."+host)||approvedCdn)
            url
        }.getOrNull()
        val structured=try{RenderedProductSource.imageUrls(page,html,barcode)}
            catch(e:ProductBarcodeMismatch){throw e}
            catch(_:Exception){emptyList()}
        val hints=Jsoup.parse(html,page).select("img[data-renovate-product-image=1]").take(6).map{it.attr("src")}
        return (structured+hints).mapNotNull(::allowed).distinct().take(6)
    }
}
