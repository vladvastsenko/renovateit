package fi.vladi.renovateit.wallpaper
import fi.vladi.renovateit.geometry.*
import java.math.BigDecimal
import fi.vladi.renovateit.math.CatalogIdentity
import fi.vladi.renovateit.math.CatalogIdentityCodec
import java.security.MessageDigest

data class SavedPaper(val spec:PaperSpec,val walls:List<Int>,val hash:String,val product:CatalogIdentity?=null) {
    init { require(walls.isNotEmpty() && walls.size<=128 && walls.distinct().size==walls.size && walls.all{it in 0..127})
        require(hash.matches(Regex("[a-f0-9]{64}"))) }
}
object PaperSavedCodec {
    fun fingerprint(p:RoomPlan):String=MessageDigest.getInstance("SHA-256")
        .digest(PlanCodec.encode(p).toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(java.util.Locale.ROOT,it.toInt() and 255)}
    fun encode(v:SavedPaper):String {
        val s=v.spec
        return CatalogIdentityCodec.append(listOf("2",v.hash,v.walls.joinToString(","),s.width,s.rollLength,s.repeat,s.offset,s.match.name,s.reverse,
            s.topTrim,s.bottomTrim,s.firstPhase,s.rollPhase,s.horizontalShift,s.reserve.toPlainString(),s.rollPrice.toPlainString(),
            s.glueGramsM2.toPlainString(),s.gluePackKg.toPlainString(),s.gluePrice.toPlainString(),s.existing.joinToString(";"){"${it.length},${it.phase}"}).joinToString("|"),v.product).also{require(it.length<=8192)}
    }
    /** Keep independent product groups, each owning a disjoint set of wall indices.
     * Single-group records retain the original format for backward compatibility. */
    fun encodeAll(groups:List<SavedPaper>):String{
        require(groups.size in 1..128)
        val walls=groups.flatMap{it.walls}
        require(walls.distinct().size==walls.size)
        return (if(groups.size==1)encode(groups.single())else "3\n"+groups.joinToString("\n",transform=::encode)).also{require(it.length<=64000)}
    }
    fun decodeAll(raw:String):List<SavedPaper>{
        require(raw.length<=64000)
        if(!raw.startsWith("3\n"))return listOf(decode(raw))
        return raw.lineSequence().drop(1).map(::decode).toList().also{encodeAll(it)}
    }
    /** Restore only the requested surfaces. Existing roll inventory belongs
     * to the saved group, not to each wall; a partial copy starts without it. */
    fun forSurfaces(groups:List<SavedPaper>,selected:List<Int>):SavedPaper?{
        val walls=selected.distinct().sorted()
        // Never silently change the target list or pick one of several different products.
        val group=groups.singleOrNull{g->walls.isNotEmpty()&&walls.all{it in g.walls}}?:return null
        return if(walls.toSet()==group.walls.toSet())group else group.copy(walls=walls,spec=group.spec.copy(existing=emptyList()))
    }
    fun removeSurface(groups:List<SavedPaper>,surface:Int):List<SavedPaper>{
        require(surface in 0..127)
        return groups.mapNotNull{old->
            val walls=old.walls.filterNot{it==surface}
            if(walls.isEmpty())null else old.copy(walls=walls)
        }
    }
    /** A new assignment replaces only the selected walls, not other products. */
    fun assign(previous:List<SavedPaper>,next:SavedPaper):List<SavedPaper>{
        val retained=previous.mapNotNull{old->
            val walls=old.walls.filterNot{it in next.walls}
            if(walls.isEmpty())null else old.copy(walls=walls)
        }
        return (retained+next).sortedBy{it.walls.min()}.also{encodeAll(it)}
    }
    fun decode(raw:String):SavedPaper {
        require(raw.length<=8192)
        val (body,product)=CatalogIdentityCodec.split(raw)
        val a=body.split('|');require((a.size==19 && a[0]=="1")||(a.size==20 && a[0]=="2"))
        val existing=if(a.size==19 || a[19].isEmpty()) emptyList() else a[19].split(';').map{val v=it.split(',');require(v.size==2);ExistingRoll(v[0].toLong(),v[1].toLong())}
        fun n(i:Int)=a[i].toLong()
        fun d(i:Int)=BigDecimal(a[i])
        return SavedPaper(PaperSpec(n(3),n(4),n(5),n(6),Match.valueOf(a[7]),a[8].toBooleanStrict(),n(9),n(10),n(11),n(12),n(13),d(14),d(15),d(16),d(17),d(18),existing),
            a[2].split(',').map{it.toInt()},a[1],product)
    }
}
