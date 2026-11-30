package fi.vladi.renovateit.tiles

import fi.vladi.renovateit.geometry.*
import java.math.BigDecimal
import java.math.RoundingMode

/** Waterproofing only: primer, membrane and system accessories. Tile adhesive,
 * grout and silicone remain separate finishing materials. */
data class WaterproofPlan(val brand:String,val surfaces:List<Int>,val lines:List<WetLine>,val reserve:BigDecimal,val hash:String){
    init{
        require(surfaces.isNotEmpty()&&surfaces.distinct().size==surfaces.size&&surfaces.all{it in -1..127})
        require(hash.matches(Regex("[a-f0-9]{64}"))&&reserve.signum()>=0&&reserve<=BigDecimal("1000")&&reserve.scale() in -6..12)
        val products=WaterproofEngine.products(brand)
        require(lines.size in products.size..30&&lines.map{it.role}.toSet()==products.map{it.role}.toSet())
        for(p in products){
            val group=lines.filter{it.role==p.role}
            require(group.size==1||p.role in setOf(WetRole.PIPE,WetRole.DRAIN))
            require(group.filter{it.value.signum()>0}.map{it.variant.trim().lowercase(java.util.Locale.ROOT)}.distinct().size==group.count{it.value.signum()>0})
            for(l in group){
                require(!p.areaRate||l.value.signum()>0)
                require(p.minimumRate==null||l.value>=p.minimumRate)
                if(l.value.signum()==0)continue
                val packs=WetAudit.waterproofPacks(brand,p,l.variant)
                require(packs.isEmpty()||packs.any{it.compareTo(l.pack)==0})
                if(p.unit==WetUnit.PIECE)require(l.value.stripTrailingZeros().scale()<=0&&l.pack.stripTrailingZeros().scale()<=0)
                if(p.variantRequired)require(l.variant.isNotBlank())
                if(brand=="Kiilto"&&p.role==WetRole.TAPE)require(l.variant in setOf("100 mm","200 mm"))
                if(brand=="Kiilto"&&p.role==WetRole.DRAIN)require(listOf("Kiilto Kaivolaippa","Kiilto Easy Kaivolaippa").any{l.variant.startsWith(it+" ",true)&&l.variant.length>it.length+1})
                if(p.role==WetRole.DRAIN)require(-1 in surfaces)
            }
        }
        if(brand=="ARDEX")require(lines.single{it.role==WetRole.MEMBRANE}.value.compareTo(lines.single{it.role==WetRole.MEMBRANE_B}.value)==0)
    }
}
object WaterproofEngine{
    val roles=setOf(WetRole.PRIMER,WetRole.MEMBRANE,WetRole.MEMBRANE_B,WetRole.TAPE,WetRole.PIPE,WetRole.DRAIN,WetRole.INNER,WetRole.OUTER)
    fun products(brand:String)=WetCatalogue.family(brand).products.filter{it.role in roles}
    fun area(plan:RoomPlan,surfaces:List<Int>):BigDecimal{
        require(surfaces.isNotEmpty()&&surfaces.distinct().size==surfaces.size&&surfaces.all{it==-1||it in plan.vertices.indices})
        return surfaces.fold(BigDecimal.ZERO){sum,i->sum+WetEngine.areaM2(if(i==-1)TileSurface.floor(plan).area else TileSurface.wall(plan,i).area)}
    }
    fun calculate(plan:RoomPlan,saved:WaterproofPlan):List<WetNeed>{
        require(saved.hash==TileSavedCodec.fingerprint(plan))
        val area=area(plan,saved.surfaces)
        require(area.signum()>0)
        val factor=BigDecimal.ONE+saved.reserve.movePointLeft(2)
        val products=products(saved.brand).associateBy{it.role}
        return saved.lines.map{l->
            val p=products.getValue(l.role)
            val qty=if(p.areaRate)area*l.value else l.value
            val required=if(p.unit==WetUnit.PIECE)qty else qty*factor
            WetNeed(p,l.variant,required,l.pack,l.price,required.divide(l.pack,0,RoundingMode.CEILING).longValueExact())
        }
    }
}
object WaterproofCodec{
    fun encode(v:WaterproofPlan):String=(listOf("1",v.brand,v.hash,v.surfaces.joinToString(","),v.reserve.toPlainString())+
        v.lines.map{listOf(it.role.name,it.value.toPlainString(),it.pack.toPlainString(),it.price.toPlainString(),it.variant).joinToString(";")}).joinToString("|")
    fun decode(raw:String):WaterproofPlan{
        require(raw.length<=64000)
        val p=raw.split('|');require(p.size in 12..35&&p[0]=="1")
        return WaterproofPlan(p[1],p[3].split(',').map(String::toInt),p.drop(5).map{
            val a=it.split(';');require(a.size==5);WetLine(WetRole.valueOf(a[0]),BigDecimal(a[1]),BigDecimal(a[2]),BigDecimal(a[3]),a[4])
        },BigDecimal(p[4]),p[2])
    }
}
