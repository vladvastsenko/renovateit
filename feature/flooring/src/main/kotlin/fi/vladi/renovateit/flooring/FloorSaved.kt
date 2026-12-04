package fi.vladi.renovateit.flooring

import fi.vladi.renovateit.geometry.PlanCodec
import fi.vladi.renovateit.geometry.RoomPlan
import java.security.MessageDigest
import java.math.BigDecimal
import fi.vladi.renovateit.math.CatalogIdentity
import fi.vladi.renovateit.math.CatalogIdentityCodec

data class SavedFloor(val spec:FloorSpec,val planHash:String,val product:CatalogIdentity?=null) {
    init { require(planHash.matches(Regex("[a-f0-9]{64}"))) }
}
object FloorSavedCodec {
    fun fingerprint(plan:RoomPlan):String =
        MessageDigest.getInstance("SHA-256").digest(PlanCodec.encode(plan).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(java.util.Locale.ROOT,it.toInt() and 255) }
    fun encode(value:SavedFloor):String {
        val s=value.spec
        return CatalogIdentityCodec.append((listOf(if(s.packAreaM2==null)"1" else "2",value.planHash,s.length,s.width,s.gap,s.kerf,s.minEnd,s.minWidth,s.minStagger,s.stagger,s.perPack?.toString().orEmpty(),
            s.reserve.toPlainString(),s.packPrice.toPlainString(),s.material.name,s.connection.name,s.pattern.name,s.angle,s.phase,s.crossPhase,
            s.underlayPackM2.toPlainString(),s.underlayPrice.toPlainString(),s.skirtingLength,s.skirtingPrice.toPlainString())+listOfNotNull(s.packAreaM2?.toPlainString())).joinToString("|"),value.product).also{require(it.length<=8192)}
    }
    fun decode(value:String):SavedFloor {
        require(value.length<=8192)
        val (body,product)=CatalogIdentityCodec.split(value)
        val a=body.split('|');require((a.size==23 && a[0]=="1") || (a.size==24 && a[0]=="2"))
        fun n(i:Int)=a[i].toLong()
        fun d(i:Int)=BigDecimal(a[i])
        return SavedFloor(FloorSpec(n(2),n(3),n(4),n(5),n(6),n(7),n(8),n(9),a[10].takeIf{it.isNotEmpty()}?.toInt(),d(11),d(12),
            FloorMaterial.valueOf(a[13]),Connection.valueOf(a[14]),FloorPattern.valueOf(a[15]),a[16].toDouble(),n(17),n(18),
            d(19),d(20),n(21),d(22),a.getOrNull(23)?.toBigDecimal()),a[1],product)
    }
}
