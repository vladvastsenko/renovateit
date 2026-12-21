package fi.vladi.renovateit.tiles

import fi.vladi.renovateit.geometry.PlanCodec
import fi.vladi.renovateit.geometry.RoomPlan
import java.math.BigDecimal
import fi.vladi.renovateit.math.CatalogIdentity
import fi.vladi.renovateit.math.CatalogIdentityCodec
import java.security.MessageDigest

data class SavedTile(val spec:TileSpec,val placement:Placement,val planHash:String,val grout:GroutChoice?=null,val wet:WetPlan?=null,val product:CatalogIdentity?=null) {
    init { require(planHash.matches(Regex("[a-f0-9]{64}")));require(wet==null || wet.grout==grout) }
}
object TileSavedCodec {
    fun fingerprint(plan:RoomPlan):String =
        MessageDigest.getInstance("SHA-256").digest(PlanCodec.encode(plan).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(java.util.Locale.ROOT,it.toInt() and 255) }
    fun encode(saved:SavedTile):String {
        val s=saved.spec;val p=saved.placement
        return CatalogIdentityCodec.append((listOf(if(p.fromRight)"6" else if(p.fromLeft)"5" else if(p.floorAnchor!=null)"4" else if(saved.wet!=null)"3" else if(saved.grout==null)"1" else "2",saved.planHash,s.width,s.height,s.joint,s.kerf,s.narrow,s.perPack,
            s.reserve.toPlainString(),s.packPrice.toPlainString(),p.pattern.name,p.angle,p.shiftX,p.shiftY,p.centered)+(saved.grout?.let{GroutCatalogue.encode(it).split('|')}?:emptyList())+(saved.wet?.let{listOf(java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(WetCodec.encode(it).toByteArray(Charsets.UTF_8)))}?:emptyList())+(if(p.fromWall || p.floorAnchor!=null)listOf(p.floorAnchor?.toString()?:"-") else emptyList())).joinToString("|"),saved.product).also{require(it.length<=4096)}
    }
    fun decode(value:String):SavedTile {
        require(value.length<=4096)
        val (body,product)=CatalogIdentityCodec.split(value)
        val fields=body.split('|')
        val fromLeft=fields.firstOrNull()=="5"
        val fromRight=fields.firstOrNull()=="6"
        val hasPlacementSuffix=fromLeft || fromRight || fields.firstOrNull()=="4"
        val anchor=if(hasPlacementSuffix){
            require(fields.size in listOf(16,18,19))
            if((fromLeft || fromRight) && fields.last()=="-") null else fields.last().toLong()
        }else null
        val a=if(!hasPlacementSuffix)fields else fields.dropLast(1).toMutableList().apply{this[0]=when(size){15->"1";17->"2";18->"3";else->error("Invalid tile record")}}
        require(((a.size==15 && a[0]=="1") || (a.size==17 && a[0]=="2") || (a.size==18 && a[0]=="3")) && a[14] in listOf("true","false"))
        return SavedTile(TileSpec(a[2].toLong(),a[3].toLong(),a[4].toLong(),a[5].toLong(),a[6].toLong(),a[7].toInt(),
            BigDecimal(a[8]),BigDecimal(a[9])),Placement(TilePattern.valueOf(a[10]),a[11].toDouble(),a[12].toLong(),a[13].toLong(),a[14].toBooleanStrict(),anchor,fromLeft,fromRight),a[1],if(a.size>=17)GroutCatalogue.choice(a[15],a[16])else null,if(a.size==18)WetCodec.decode(String(java.util.Base64.getUrlDecoder().decode(a[17]),Charsets.UTF_8))else null,product)
    }
}
