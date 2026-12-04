package fi.vladi.renovateit.math

/** The single page snapshot used for both confirmed specs and image candidates. */
data class StorePagePayload(val url: String, val html: String)

object StorePageResolver {
    /** Use the user-selected DOM, or perform the existing bounded and allowlisted public request. */
    fun resolve(
        url: String,
        renderedHtml: String,
        kind: CatalogKind,
        fetch: (String, (String) -> String) -> Pair<String, String>
    ): StorePagePayload {
        if (renderedHtml.isNotBlank()) return StorePagePayload(url, renderedHtml)
        val retail = runCatching { RetailProductSource.normalize(url) }.getOrNull()
        val official = if (retail == null) OfficialProductSource.normalize(url, kind) else null
        val start = retail ?: requireNotNull(official).url
        val allowed: (String) -> String = if (retail != null) {
            { next -> RetailProductSource.redirect(retail, next) }
        } else {
            val brand = requireNotNull(official).brand
            val validate: (String) -> String = { next ->
                OfficialProductSource.normalize(next, kind).also { require(it.brand == brand) }.url
            }
            validate
        }
        val (finalUrl, html) = fetch(start, allowed)
        return StorePagePayload(allowed(finalUrl), html)
    }
}
