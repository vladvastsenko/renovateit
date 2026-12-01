package fi.vladi.renovateit.tiles

import fi.vladi.renovateit.math.CatalogKind
import fi.vladi.renovateit.math.CatalogMaterial
import java.math.BigDecimal

object WetPersonalCatalog {
/** Reuse the audited system catalogue, not a second set of consumption rules.
 * Each package is a selectable independent card; unknown prices and sizes require confirmation. */
fun templates():List<CatalogMaterial>{
    val cards=mutableListOf<CatalogMaterial>()
    fun add(brand:String,p:WetProduct,url:String,variant:String="",packs:List<java.math.BigDecimal>){
        for(pack in packs.map{it.stripTrailingZeros().toPlainString()}.ifEmpty{listOf("")}){
            cards+=CatalogMaterial("template-"+cards.size,CatalogKind.WATERPROOFING,p.name,brand,
                color=variant,pack=pack,rate=p.suggestedRate?.stripTrailingZeros()?.toPlainString().orEmpty(),
                sourceUrl=url,wetUnit=p.unit.name)
        }
    }
    for(f in WetCatalogue.families)for(p in f.products){
        val variants=if(f.brand=="Kiilto"&&p.role==WetRole.TAPE)listOf("100 mm","200 mm")else listOf("")
        for(v in variants)add(f.brand,p,f.source,v,WetAudit.waterproofPacks(f.brand,p,v))
    }
    for(g in GroutCatalogue.families)for(c in g.colours){
        val choice=GroutCatalogue.choice(g.key,c)
        for(p in WetCatalogue.products(g.brand,choice).filter{it.role==WetRole.GROUT||it.role==WetRole.SILICONE}){
            add(g.brand,p,if(p.role==WetRole.GROUT)g.groutSource else g.siliconeSource,packs=WetAudit.purchasePacks(choice,p))
        }
    }
    return cards.distinctBy{listOf(it.brand,it.name,it.color,it.pack,it.wetUnit)}
}


    /** Exact system product and units only; no cross-brand or cross-colour substitution.
     * Blank fitting variants can still supply a package price, but must be confirmed before saving the plan. */
    fun matches(cards:List<CatalogMaterial>,brand:String,product:WetProduct,grout:GroutChoice?=null,variant:String=""):List<CatalogMaterial>{
        return cards.filter{v->
            if(v.kind!=CatalogKind.WATERPROOFING||!v.readyForCalculation||v.brand!=brand||v.name!=product.name||v.wetUnit!=product.unit.name)return@filter false
            val pack=v.pack.toBigDecimalOrNull()?:return@filter false
            val rate=v.rate.toBigDecimalOrNull()
            if(product.areaRate&&rate!=null&&product.minimumRate!=null&&rate<product.minimumRate)return@filter false
            val chosenVariant=v.color.ifBlank{variant}
            if(brand=="Kiilto"&&product.role==WetRole.TAPE&&chosenVariant !in setOf("100 mm","200 mm"))return@filter false
            if((product.variantRequired||product.role==WetRole.TAPE)&&(chosenVariant.length>80||chosenVariant.any{it=='|'||it==';'||it.isISOControl()}))return@filter false
            val allowed=if(grout!=null)WetAudit.purchasePacks(grout,product,chosenVariant)else WetAudit.waterproofPacks(brand,product,chosenVariant)
            allowed.isEmpty()||allowed.any{it.compareTo(pack)==0}
        }
    }

    data class Selection(val value:String,val pack:String,val price:String,val variant:String)

    /** Keep partially entered quantities intact when selecting an accessory or a card without a rate. */
    fun select(card:CatalogMaterial,brand:String,product:WetProduct,value:String,variant:String,grout:GroutChoice?=null):Selection{
        require(matches(listOf(card),brand,product,grout,variant).isNotEmpty())
        return Selection(if(product.areaRate&&card.rate.isNotBlank())card.rate else value,card.pack,card.price,
            if(product.variantRequired||product.role==WetRole.TAPE)card.color.ifBlank{variant}else variant)
    }

    /** Snapshot card parameters, never link mutable catalog data to an already saved estimate. */
    fun apply(card:CatalogMaterial,brand:String,product:WetProduct,current:WetLine,grout:GroutChoice?=null):WetLine{
        require(current.role==product.role)
        val selected=select(card,brand,product,current.value.toPlainString(),current.variant,grout)
        return current.copy(value=BigDecimal(selected.value),pack=BigDecimal(selected.pack),price=BigDecimal(selected.price),variant=selected.variant)
    }
}
