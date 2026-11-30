package fi.vladi.renovateit.painting
import fi.vladi.renovateit.geometry.*
import java.math.BigDecimal
import fi.vladi.renovateit.math.CatalogIdentityCodec
import java.security.MessageDigest
import java.util.Base64

data class SavedPaint(val coatings:List<Coating>,val excludeCeilingObstacles:Boolean,val hash:String){
    init { require(coatings.size in 1..258 && hash.matches(Regex("[a-f0-9]{64}"))) }
}
object PaintAssignments {
    /** Replace the chosen surfaces only, in the chosen coating layer. */
    fun assign(groups:List<Coating>,next:Coating):List<Coating>{
        return groups.mapNotNull{old->
            if(old.kind!=next.kind)old else {
                val rest=old.surfaces.filterNot{it in next.surfaces}
                if(rest.isEmpty())null else old.copy(surfaces=rest)
            }
        }+next
    }
    fun removeFinish(groups:List<Coating>,surface:Int):List<Coating>{
        return groups.mapNotNull{old->
            if(old.kind!=ProductKind.PAINT)old else {
                val surfaces=old.surfaces.filterNot{it==surface}
                if(surfaces.isEmpty())null else old.copy(surfaces=surfaces)
            }
        }
    }
    /** Replace one surface of a shared coating while preserving all other
     * surfaces and the original product identity on the retained group. */
    fun replaceSurface(groups:List<Coating>,index:Int,surface:Int,replacement:Coating):List<Coating>{
        val old=groups[index]
        require(surface in old.surfaces&&replacement.kind==old.kind&&replacement.surfaces==listOf(surface))
        val rest=old.surfaces.filterNot{it==surface}
        return groups.flatMapIndexed{i,c->if(i!=index)listOf(c)else
            (if(rest.isEmpty())emptyList()else listOf(c.copy(surfaces=rest)))+replacement}
    }
}
object PaintSavedCodec {
    fun fingerprint(p:RoomPlan):String=MessageDigest.getInstance("SHA-256")
        .digest(PlanCodec.encode(p).toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(java.util.Locale.ROOT,it.toInt() and 255)}
    private fun b64(s:String)=Base64.getUrlEncoder().withoutPadding().encodeToString(s.toByteArray(Charsets.UTF_8))
    private fun un64(s:String)=String(Base64.getUrlDecoder().decode(s),Charsets.UTF_8)
    fun encodeCoating(c:Coating):String=CatalogIdentityCodec.append((listOf(Base64.getUrlEncoder().withoutPadding().encodeToString(c.name.toByteArray(Charsets.UTF_8)),
        c.rgb,c.kind.name,c.surfaces.joinToString(","),c.coats,c.rate.toPlainString(),c.unit.name,c.reserve.toPlainString(),
        c.cans.joinToString(","){"${it.ml}:${it.price.toPlainString()}"},c.goal.name)+(c.shade?.let{listOf(b64(it.manufacturer),b64(it.code),b64(it.name))}?:emptyList())).joinToString("|"),c.product)
    fun decodeCoating(raw:String):Coating{
        require(raw.length<=64000)
        val (body,product)=CatalogIdentityCodec.split(raw)
        val a=body.split('|');require(a.size==10 || a.size==13)
        return Coating(String(Base64.getUrlDecoder().decode(a[0]),Charsets.UTF_8),a[1].toInt(),ProductKind.valueOf(a[2]),
            a[3].split(',').map{it.toInt()},a[4].toInt(),BigDecimal(a[5]),RateUnit.valueOf(a[6]),BigDecimal(a[7]),
            a[8].split(',').map{val v=it.split(':');require(v.size==2);Can(v[0].toLong(),BigDecimal(v[1]))},Goal.valueOf(a[9]),if(a.size==13)ShadeRef(un64(a[10]),un64(a[11]),un64(a[12]),a[1].toInt())else null,product)
    }
    fun encode(s:SavedPaint):String=(listOf(if(s.coatings.any{it.shade!=null})"2" else "1",s.hash,s.excludeCeilingObstacles.toString())+s.coatings.map(::encodeCoating)).joinToString("\n").also{require(it.length<=64000)}
    fun decode(raw:String):SavedPaint{
        require(raw.length<=64000)
        val a=raw.split('\n');require(a.size in 4..261 && a[0] in setOf("1","2"))
        val coatings=a.drop(3).map(::decodeCoating)
        require(a[0]=="2" || coatings.none{it.shade!=null})
        return SavedPaint(coatings,a[2].toBooleanStrict(),a[1])
    }
}
