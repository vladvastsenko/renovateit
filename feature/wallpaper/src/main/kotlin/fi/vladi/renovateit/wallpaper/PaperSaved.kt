package fi.vladi.renovateit.wallpaper
import fi.vladi.renovateit.geometry.*
import java.math.BigDecimal
import java.security.MessageDigest

data class SavedPaper(val spec:PaperSpec,val walls:List<Int>,val hash:String) {
    init { require(walls.isNotEmpty() && walls.size<=128 && walls.distinct().size==walls.size && walls.all{it in 0..127})
        require(hash.matches(Regex("[a-f0-9]{64}"))) }
}
object PaperSavedCodec {
    fun fingerprint(p:RoomPlan):String=MessageDigest.getInstance("SHA-256")
        .digest(PlanCodec.encode(p).toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(java.util.Locale.ROOT,it.toInt() and 255)}
    fun encode(v:SavedPaper):String {
        val s=v.spec
        return listOf("2",v.hash,v.walls.joinToString(","),s.width,s.rollLength,s.repeat,s.offset,s.match.name,s.reverse,
            s.topTrim,s.bottomTrim,s.firstPhase,s.rollPhase,s.horizontalShift,s.reserve.toPlainString(),s.rollPrice.toPlainString(),
            s.glueGramsM2.toPlainString(),s.gluePackKg.toPlainString(),s.gluePrice.toPlainString(),s.existing.joinToString(";"){"${it.length},${it.phase}"}).joinToString("|")
    }
    fun decode(raw:String):SavedPaper {
        require(raw.length<=8192)
        val a=raw.split('|');require((a.size==19 && a[0]=="1")||(a.size==20 && a[0]=="2"))
        val existing=if(a.size==19 || a[19].isEmpty()) emptyList() else a[19].split(';').map{val v=it.split(',');require(v.size==2);ExistingRoll(v[0].toLong(),v[1].toLong())}
        fun n(i:Int)=a[i].toLong()
        fun d(i:Int)=BigDecimal(a[i])
        return SavedPaper(PaperSpec(n(3),n(4),n(5),n(6),Match.valueOf(a[7]),a[8].toBooleanStrict(),n(9),n(10),n(11),n(12),n(13),d(14),d(15),d(16),d(17),d(18),existing),
            a[2].split(',').map{it.toInt()},a[1])
    }
}
