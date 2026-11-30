package fi.vladi.renovateit.tiles

import java.math.BigDecimal

/** Finland product specifications. Keep legacy saved payloads readable:
 * validate current purchase suitability separately from decoding. */
object WetAudit {
    data class JointRange(val minMm:Int,val maxMm:Int)
    fun jointRange(choice:GroutChoice):JointRange {
        GroutCatalogue.family(choice)
        return when(choice.brand){
            "Kiilto","ARDEX"->JointRange(1,6)
            "Mapei","Weber rapid grout"->JointRange(2,20)
            "SCHÖNOX"->JointRange(1,10) // 1–5 for absorbent ceramic; 10 only suitable large glazed tiles
            "Weber"->JointRange(1,8)
            else->error("Unsupported grout")
        }
    }
    fun validateJoint(choice:GroutChoice,jointUm:Long){
        val r=jointRange(choice)
        require(jointUm in r.minMm*1000L..r.maxMm*1000L)
    }
    fun validateGroutDepth(choice:GroutChoice,depth:BigDecimal){
        if(choice.brand=="Kiilto")require(depth>=BigDecimal("3"))
    }
    private fun packs(vararg sizes:String)=sizes.map(::BigDecimal)
    /** Individual retail package sizes, not distributor carton minimums. */
    fun groutPacks(choice:GroutChoice):List<BigDecimal>{
        GroutCatalogue.family(choice)
        return when(choice.brand){
            "Kiilto"->when(choice.colour.substringBefore(' ')){
                "10","39","40","41","43","44","46","48","50"->packs("1","3","10","20")
                "28","38","42"->packs("3","10")
                else->packs("1","3","10")
            }
            "ARDEX"->if(choice.colour in setOf("basaltti","harmaa","hopeanharmaa","sementinharmaa"))packs("5","12.5")else packs("5")
            "SCHÖNOX"->packs("5")
            "Weber","Weber rapid grout"->packs("3","15")
            // Finnish assortment varies by colour; no blanket 20kg availability claim.
            "Mapei"->emptyList()
            else->emptyList()
        }
    }
    fun purchasePacks(plan:WetPlan,product:WetProduct,variant:String=""):List<BigDecimal> = purchasePacks(plan.grout,product,variant)
    fun purchasePacks(choice:GroutChoice,product:WetProduct,variant:String=""):List<BigDecimal> =
        if(product.role==WetRole.GROUT)groutPacks(choice) else waterproofPacks(GroutCatalogue.family(choice).brand,product,variant)
    fun waterproofPacks(brand:String,product:WetProduct,variant:String=""):List<BigDecimal> = when {
        brand=="Kiilto" && product.role==WetRole.TAPE->if(variant=="200 mm")packs("25")else packs("25","100")
        brand=="Weber" && product.role==WetRole.TAPE->packs("30")
        brand=="SCHÖNOX" && product.role==WetRole.TAPE->packs("30")
        brand=="Mapei" && product.role==WetRole.PRIMER->packs("1","5","10","25")
        brand=="Mapei" && product.role==WetRole.ADHESIVE->packs("20")
        product.role==WetRole.SILICONE->listOf(requireNotNull(product.packageHint))
        brand=="Weber" && product.role==WetRole.PRIMER->packs("1","3","10","20")
        else->product.sizes
    }
    fun validatePurchase(plan:WetPlan,jointUm:Long){
        validateJoint(plan.grout,jointUm)
        val products=WetCatalogue.products(plan.brand,plan.grout).associateBy{it.role}
        for(line in plan.lines.filter{it.value.signum()>0}){
            val p=products.getValue(line.role)
            val allowed=purchasePacks(plan,p,line.variant)
            if(plan.brand=="Kiilto" && line.role==WetRole.TAPE)require(line.variant in setOf("100 mm","200 mm"))
            require(allowed.isEmpty() || allowed.any{it.compareTo(line.pack)==0})
            if(plan.brand=="ARDEX" && line.role==WetRole.SILICONE)require(plan.siliconeWidth<BigDecimal("30"))
            // Do not assume Easy fits all drains; require the actual choice and model.
            if(plan.brand=="Kiilto" && line.role==WetRole.DRAIN){
                val text=line.variant.trim()
                require(listOf("Kiilto Kaivolaippa","Kiilto Easy Kaivolaippa").any{
                    text.startsWith(it+" ",ignoreCase=true) && text.length>it.length+1
                })
            }
        }
    }
    fun membraneThicknessMm(brand:String):String=when(brand){
        "Kiilto"->"0.5";"Mapei"->"0.5";"ARDEX"->"0.8";"SCHÖNOX","Weber"->"0.4";else->error("Unknown brand")
    }
}
