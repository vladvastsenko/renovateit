package fi.vladi.renovateit.math

import java.net.URI

/** Keep explicitly selected product links out of broad search queries. */
sealed interface StoreSearchInput {
    data class Open(val url:String):StoreSearchInput
    data class Search(val query:String):StoreSearchInput
    companion object {
        fun resolve(query:String,shopOrLink:String):StoreSearchInput {
            val term=query.trim()
            val entered=shopOrLink.trim()
            val explicit=entered.startsWith("https://")
            val url=runCatching {
                SharedProductLink.normalize(if(explicit)entered else "https://"+entered)
            }.getOrNull()
            if(url!=null){
                val uri=URI(url)
                if(term.isBlank()||explicit||uri.path.trim('/').isNotEmpty()||uri.rawQuery!=null)return Open(url)
                return Search("site:${uri.host} $term")
            }
            return Search(listOf(term,entered).filter{it.isNotBlank()}.joinToString(" "))
        }
    }
}
