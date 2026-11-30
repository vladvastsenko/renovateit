package fi.vladi.renovateit.math

import java.util.Base64

/** Immutable purchase identity copied into the saved calculation. */
data class CatalogIdentity(val id:String,val name:String,val barcode:String=""){
    init{
        require(id.matches(Regex("[A-Za-z0-9_-]{1,80}")))
        require(name.isNotBlank()&&name.length<=120&&name.none{it.isISOControl()})
        require(barcode.length<=120&&barcode.none{it.isISOControl()})
    }
    // A barcode can be shared by different user-defined colours, sizes or variants.
    val compatibility get()="catalog:"+id+(if(barcode.isBlank())""else "/barcode:"+barcode)
    companion object{
        fun from(v:CatalogMaterial)=CatalogIdentity(v.id,v.displayName.map{if(it.isISOControl())' ' else it}.joinToString("").trim().take(120),v.barcode.takeIf{it.length<=120}.orEmpty())
    }
}
object CatalogIdentityCodec{
    private fun e(s:String)=Base64.getUrlEncoder().withoutPadding().encodeToString(s.toByteArray(Charsets.UTF_8))
    private fun d(s:String)=String(Base64.getUrlDecoder().decode(s),Charsets.UTF_8)
    fun encode(v:CatalogIdentity)=listOf(v.id,v.name,v.barcode).joinToString(".",transform=::e)
    fun decode(raw:String):CatalogIdentity{
        require(raw.length<=1600)
        val a=raw.split('.');require(a.size==3)
        return CatalogIdentity(d(a[0]),d(a[1]),d(a[2]))
    }
    fun append(payload:String,v:CatalogIdentity?)=if(v==null)payload else payload+"|@"+encode(v)
    fun split(payload:String):Pair<String,CatalogIdentity?>{
        val i=payload.lastIndexOf("|@")
        return if(i<0)payload to null else payload.substring(0,i) to decode(payload.substring(i+2))
    }
}
