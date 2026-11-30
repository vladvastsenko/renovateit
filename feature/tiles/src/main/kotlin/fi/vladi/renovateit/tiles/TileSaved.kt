package fi.vladi.renovateit.tiles

import fi.vladi.renovateit.geometry.PlanCodec
import fi.vladi.renovateit.geometry.RoomPlan
import java.math.BigDecimal
import java.security.MessageDigest

data class SavedTile(val spec:TileSpec,val placement:Placement,val planHash:String) {
    init { require(planHash.matches(Regex("[a-f0-9]{64}"))) }
}
object TileSavedCodec {
    fun fingerprint(plan:RoomPlan):String =
        MessageDigest.getInstance("SHA-256").digest(PlanCodec.encode(plan).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(java.util.Locale.ROOT,it.toInt() and 255) }
    fun encode(saved:SavedTile):String {
        val s=saved.spec;val p=saved.placement
        return listOf("1",saved.planHash,s.width,s.height,s.joint,s.kerf,s.narrow,s.perPack,
            s.reserve.toPlainString(),s.packPrice.toPlainString(),p.pattern.name,p.angle,p.shiftX,p.shiftY,p.centered).joinToString("|")
    }
    fun decode(value:String):SavedTile {
        require(value.length<=4096)
        val a=value.split('|');require(a.size==15 && a[0]=="1" && a[14] in listOf("true","false"))
        return SavedTile(TileSpec(a[2].toLong(),a[3].toLong(),a[4].toLong(),a[5].toLong(),a[6].toLong(),a[7].toInt(),
            BigDecimal(a[8]),BigDecimal(a[9])),Placement(TilePattern.valueOf(a[10]),a[11].toDouble(),a[12].toLong(),a[13].toLong(),a[14].toBooleanStrict()),a[1])
    }
}
