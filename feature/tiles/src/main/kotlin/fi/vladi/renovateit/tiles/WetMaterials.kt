package fi.vladi.renovateit.tiles

import java.math.BigDecimal
import java.math.RoundingMode

enum class WetRole { PRIMER, MEMBRANE, MEMBRANE_B, TAPE, PIPE, DRAIN, INNER, OUTER, ADHESIVE, GROUT, SILICONE }
enum class WetUnit { KG, L, M, PIECE }
data class WetProduct(val role:WetRole,val name:String,val unit:WetUnit,val areaRate:Boolean,
    val suggestedRate:BigDecimal?=null,val sizes:List<BigDecimal> = emptyList(),val minimumRate:BigDecimal?=null,
    val variantRequired:Boolean=false,val packageHint:BigDecimal?=null, val rateContext:String?=null)
data class WetFamily(val brand:String,val name:String,val source:String,val products:List<WetProduct>)
private fun d(s:String)=BigDecimal(s)
private fun sizes(vararg s:String)=s.map(::d)
private fun area(role:WetRole,name:String,unit:WetUnit,rate:String?=null,packs:List<BigDecimal> = emptyList(),minimum:Boolean=false,context:String?=null)=
    WetProduct(role,name,unit,true,rate?.let(::d),packs,if(minimum)rate?.let(::d)else null,rateContext=context)
private fun piece(role:WetRole,name:String,variant:Boolean=false)=WetProduct(role,name,WetUnit.PIECE,false,sizes=listOf(BigDecimal.ONE),variantRequired=variant)
private fun tape(name:String,vararg packs:String)=WetProduct(WetRole.TAPE,name,WetUnit.M,false,sizes=sizes(*packs))
object WetCatalogue {
    val families=listOf(
        WetFamily("Kiilto","KeraPro","https://www.kiilto.fi/rakentaminen/ratkaisut/vedeneristys/kiilto-kerapro-vedeneristysjarjestelma/",listOf(
            area(WetRole.PRIMER,"Kiilto Pro Keraprimer",WetUnit.L,packs=sizes("1","3","10")),
            area(WetRole.MEMBRANE,"Kiilto KeraPro",WetUnit.L,"0.75",sizes("5","15"),true),
            tape("Kiilto Nurkkavahvikenauha"),piece(WetRole.PIPE,"Kiilto Läpivientivahvike",true),
            piece(WetRole.DRAIN,"Kiilto Kaivolaippa / Easy Kaivolaippa",true),
            piece(WetRole.INNER,"Kiilto sisänurkkavahvike"),piece(WetRole.OUTER,"Kiilto ulkonurkkavahvike"),
            area(WetRole.ADHESIVE,"Kiilto Pro Lightfix",WetUnit.KG,"1.8",sizes("15"),context="10 mm"))),
        WetFamily("Mapei","Mapegum WPS","https://cdnmedia.mapei.com/docs/librariesprovider41/products-documents/17_mapegum-wps-asennusohje-4-9-2023_20ef40fe5307486d896e21b65ca791c0.pdf?sfvrsn=50403ff1_0",listOf(
            area(WetRole.PRIMER,"Primer G",WetUnit.KG),
            area(WetRole.MEMBRANE,"Mapegum WPS",WetUnit.KG,"1.0",sizes("5","10","20"),true),
            tape("Mapeband Easy","10","30"),piece(WetRole.PIPE,"Mapeguard PC",true),
            piece(WetRole.DRAIN,"Mapeband B DC / DCL",true),piece(WetRole.INNER,"Mapeband Easy Internal 90"),piece(WetRole.OUTER,"Mapeband Easy External 270"),
            area(WetRole.ADHESIVE,"Keraflex Extra S1",WetUnit.KG))),
        WetFamily("ARDEX","8+9","https://ardex.fi/tyoohjeet/markatilat/",listOf(
            area(WetRole.PRIMER,"ARDEX P 51",WetUnit.KG,packs=sizes("1","5","10","25")),
            area(WetRole.MEMBRANE,"ARDEX 8",WetUnit.KG,"0.75",sizes("5","20"),true),
            area(WetRole.MEMBRANE_B,"ARDEX 9",WetUnit.KG,"0.75",sizes("5","20"),true),
            tape("ARDEX SK 12","10","50"),piece(WetRole.PIPE,"ARDEX SRM",true),
            piece(WetRole.DRAIN,"ARDEX STA",true),piece(WetRole.INNER,"ARDEX SK 90"),piece(WetRole.OUTER,"ARDEX SK 270"),
            area(WetRole.ADHESIVE,"ARDEX X 77",WetUnit.KG,"2.2",sizes("5","20"),context="8 mm"))),
        WetFamily("SCHÖNOX","HA","https://www.schonox.com/media/schonox-vedeneriste-092022-web.pdf",listOf(
            area(WetRole.PRIMER,"SCHÖNOX KH",WetUnit.KG,packs=sizes("5","10")),
            area(WetRole.MEMBRANE,"SCHÖNOX HA",WetUnit.KG,"1.1",sizes("7","16","22"),true),
            tape("WetStop KL","15","30"),piece(WetRole.PIPE,"WetStop putkiläpivienti",true),
            piece(WetRole.DRAIN,"WetStop MG",true),piece(WetRole.INNER,"WetStop PC"),piece(WetRole.OUTER,"WetStop PC-E"),
            area(WetRole.ADHESIVE,"SCHÖNOX Q9 W",WetUnit.KG,"2.5",sizes("15"),context="8 mm"))),
        WetFamily("Weber","weberSafe WP+","https://www.fi.weber/files/fi/2025-03/8-70-weberSafe-Vedeneristysjarjestelma-Tyoohje-FI.pdf",listOf(
            area(WetRole.PRIMER,"weber MD 16",WetUnit.L),
            area(WetRole.MEMBRANE,"weber WP+",WetUnit.L,"0.8",sizes("5","15"),true),
            tape("webertec sealstrip 120"),piece(WetRole.PIPE,"webertec PC",true),
            piece(WetRole.DRAIN,"webertec DC",true),piece(WetRole.INNER,"webertec IC"),piece(WetRole.OUTER,"webertec OC"),
            area(WetRole.ADHESIVE,"weber rex fix",WetUnit.KG,"3",sizes("20"),context="9 × 6 × 6 mm")))
    )
    fun family(brand:String)=requireNotNull(families.singleOrNull{it.brand==brand})
    fun products(brand:String,grout:GroutChoice):List<WetProduct>{
        val f=family(brand);val g=GroutCatalogue.family(grout);require(g.brand==brand)
        val pack=when(brand){"Kiilto"->sizes("1","3","10","20");"Weber"->sizes("3","15");else->emptyList()}
        return f.products+area(WetRole.GROUT,GroutCatalogue.labels(grout)[0],WetUnit.KG,packs=pack)+
            WetProduct(WetRole.SILICONE,GroutCatalogue.labels(grout)[1],WetUnit.L,false,packageHint=d(if(brand=="SCHÖNOX")"0.300" else "0.310"))
    }
}
private fun bounded(v:BigDecimal,max:String="1000000"){
    require(v.precision()<=32 && v.scale() in -6..12 && v.signum()>=0 && v<=d(max))
}
/** Rate for area products, measured quantity for accessories, seam metres for silicone.
 * Variant identifies exact diameter/model/size; never consolidate unnamed different cuffs.
 * All prices and variable rates explicitly confirmed by user. */
data class WetLine(val role:WetRole,val value:BigDecimal,val pack:BigDecimal,val price:BigDecimal,val variant:String=""){
    init { bounded(value);bounded(pack);bounded(price);require(pack.signum()>0 && variant.length<=80 && variant.none{it=='|'||it==';'||it.anyControl()}) }
}
private fun Char.anyControl()=isISOControl()
data class WetPlan(val brand:String,val grout:GroutChoice,val lines:List<WetLine>,val siliconeWidth:BigDecimal,val siliconeDepth:BigDecimal){
    init {
        bounded(siliconeWidth,"100");bounded(siliconeDepth,"100")
        require(siliconeWidth.signum()>0 && siliconeDepth.signum()>0)
        val products=WetCatalogue.products(brand,grout)
        require(lines.map{it.role}.toSet()==products.map{it.role}.toSet() && lines.size in products.size..20)
        for(p in products){
            val group=lines.filter{it.role==p.role}
            require(group.size==1 || p.role in setOf(WetRole.PIPE,WetRole.DRAIN))
            val variants=group.filter{it.value.signum()>0}.map{it.variant.trim().lowercase(java.util.Locale.ROOT)}
            require(variants.distinct().size==variants.size)
            for(l in group){
            require(!p.areaRate || l.value.signum()>0)
            require(p.minimumRate==null || l.value>=p.minimumRate)
            require(p.sizes.isEmpty() || p.sizes.any{it.compareTo(l.pack)==0})
            if(p.unit==WetUnit.PIECE)require(l.value.stripTrailingZeros().scale()<=0 && l.pack.stripTrailingZeros().scale()<=0)
            if(p.variantRequired && l.value.signum()>0)require(l.variant.isNotBlank())
            }
        }
        if(brand=="ARDEX")require(lines.single{it.role==WetRole.MEMBRANE}.value.compareTo(lines.single{it.role==WetRole.MEMBRANE_B}.value)==0)
    }
}
data class WetNeed(val product:WetProduct,val variant:String,val required:BigDecimal,val pack:BigDecimal,val price:BigDecimal,val count:Long){
    val cost get()=price*BigDecimal.valueOf(count)
    val name get()=product.name+if(variant.isBlank())"" else " · "+variant
}
object WetEngine {
    fun areaM2(squareMicrometres:Double):BigDecimal {
        require(squareMicrometres.isFinite() && squareMicrometres>=0)
        return BigDecimal.valueOf(squareMicrometres).movePointLeft(12).setScale(9,RoundingMode.HALF_UP)
    }
    fun groutRate(widthUm:Long,heightUm:Long,jointUm:Long,depthMm:BigDecimal,factor:BigDecimal):BigDecimal {
        require(widthUm>0 && heightUm>0 && jointUm>0 && jointUm<=minOf(widthUm,heightUm))
        bounded(depthMm,"100");bounded(factor,"10");require(depthMm.signum()>0 && factor.signum()>0)
        // Manufacturer-style theoretical grid estimate (not a measured cut-list volume).
        val w=BigDecimal.valueOf(widthUm,3);val h=BigDecimal.valueOf(heightUm,3);val j=BigDecimal.valueOf(jointUm,3)
        return (w+h).multiply(j).multiply(depthMm).multiply(factor).divide(w*h,6,RoundingMode.CEILING)
    }
    fun validateSurface(plan:WetPlan,floor:Boolean?) {
        if(plan.brand=="Weber" && floor!=null)require(if(floor)plan.grout.brand=="Weber rapid grout" else plan.grout.brand=="Weber")
        if(floor==false)require(plan.lines.filter{it.role==WetRole.DRAIN}.all{it.value.signum()==0})
    }
    fun calculate(plan:WetPlan,areaM2:BigDecimal,reserve:BigDecimal):List<WetNeed>{
        bounded(areaM2,"1000000000");bounded(reserve,"1000")
        val factor=BigDecimal.ONE+reserve.movePointLeft(2)
        val products=WetCatalogue.products(plan.brand,plan.grout).associateBy{it.role}
        return plan.lines.map{l->
            val p=products.getValue(l.role)
            val quantity=when{
                p.areaRate->areaM2*l.value
                p.role==WetRole.SILICONE->(l.value*plan.siliconeWidth*plan.siliconeDepth).movePointLeft(3)
                else->l.value
            }
            // Discrete fittings counted explicitly; reserve for bulk consumables only.
            val required=if(p.unit==WetUnit.PIECE)quantity else quantity*factor
            val count=required.divide(l.pack,0,RoundingMode.CEILING).longValueExact()
            WetNeed(p,l.variant,required,l.pack,l.price,count)
        }
    }
}
object WetCodec {
    fun encode(v:WetPlan):String=(listOf(v.brand,v.grout.brand,v.grout.colour,v.siliconeWidth.toPlainString(),v.siliconeDepth.toPlainString())+
        v.lines.map{listOf(it.role.name,it.value.toPlainString(),it.pack.toPlainString(),it.price.toPlainString(),it.variant).joinToString(";")}).joinToString("|")
    fun decode(raw:String):WetPlan{
        require(raw.length<=3000)
        val a=raw.split('|');require(a.size in 15..25)
        val lines=a.drop(5).map{v->val t=v.split(';');require(t.size==5);WetLine(WetRole.valueOf(t[0]),d(t[1]),d(t[2]),d(t[3]),t[4])}
        return WetPlan(a[0],GroutCatalogue.choice(a[1],a[2]),lines,d(a[3]),d(a[4]))
    }
}
