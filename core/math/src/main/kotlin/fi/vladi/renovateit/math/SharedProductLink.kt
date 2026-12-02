package fi.vladi.renovateit.math

import java.net.URI
import java.util.Locale

/** Shared text is untrusted. Only one public HTTPS link may be imported.
 * Network extraction still requires the separate retailer/manufacturer allowlist. */
object SharedProductLink{
    fun normalize(input:String):String{
        require(input.length in 1..2048&&!input.any{it.isISOControl()})
        val u=URI(input.trim())
        val host=requireNotNull(u.host).lowercase(Locale.ROOT)
        require(u.scheme=="https"&&u.userInfo==null&&u.port==-1)
        require(host.contains('.')&&host.matches(Regex("[a-z0-9.-]+"))&&host.any{it in 'a'..'z'})
        require(!host.endsWith(".local")&&!host.endsWith(".localhost")&&!host.endsWith(".internal"))
        return u.toASCIIString()
    }
    fun fromText(text:String):String?{
        if(text.length>16000)return null
        return Regex("""https://[^\s<>"']+""").findAll(text).mapNotNull{m->
            runCatching{normalize(m.value.trimEnd('.',',',')',']',';'))}.getOrNull()
        }.distinct().toList().singleOrNull()
    }
}
