package fi.vladi.renovateit.shopping

import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.tiles.*
import fi.vladi.renovateit.flooring.*
import fi.vladi.renovateit.wallpaper.*
import fi.vladi.renovateit.painting.*
import java.math.BigDecimal
import fi.vladi.renovateit.math.CatalogIdentity
import java.math.RoundingMode
import java.security.MessageDigest

enum class Material { TILE, BOARD, UNDERLAY, SKIRTING, PAPER, GLUE, PAINT, PRIMER, EXTRA, WET_COMPONENT }
enum class Measure { PIECE, M2, KG, L, M }
enum class Issue { STALE, INVALID, LOCAL_REMNANTS, UNKNOWN, INCOMPATIBLE, PURCHASE_LIMIT, NO_CALCULATIONS, OVERLAP, WET_MIX, WET_REVIEW }
data class SavedCalculation(val roomId:String,val roomName:String,val kind:String,val surface:Int,val payload:String){
    val id get()="$roomId/$kind/$surface"
}
data class SourceRoom(val id:String,val name:String,val plan:String?,val calculations:List<SavedCalculation>)
data class Warning(val source:String,val issue:Issue)
data class Pack(val size:BigDecimal,val price:BigDecimal){
    init { require(size.signum()>0 && price.signum()>=0) }
}
data class Demand(val id:String,val revision:String,val room:String,val material:Material,val name:String,val unit:Measure,
    val need:BigDecimal,val packs:List<Pack>,val compatibility:String,val goal:Goal=Goal.COST,val surface:Int?=null,val sku:String=""){
    init { require(need.signum()>=0 && packs.isNotEmpty()) }
}
data class SourceResult(val demands:List<Demand>,val warnings:List<Warning>)
data class ItemEdit(val name:String="",val sku:String="") { init { require(name.length<=120 && sku.length<=120) } }
data class RowEdit(val inventory:BigDecimal=BigDecimal.ZERO,val acquired:Boolean=false){
    init { require(inventory.signum()>=0 && inventory<=BigDecimal("1000000000")) }
}
data class Extra(val id:String,val name:String,val count:Long,val price:BigDecimal,val acquired:Boolean=false){
    init { require(id.isNotBlank() && name.isNotBlank() && name.length<=120 && count in 1..1000000 && price.signum()>=0) }
}
data class ShoppingState(val edits:Map<String,ItemEdit> = emptyMap(),val rows:Map<String,RowEdit> = emptyMap(),val extras:List<Extra> = emptyList())
data class Order(val pack:Pack,val count:Long)
data class ShoppingRow(val id:String,val material:Material,val unit:Measure,val name:String,val sku:String,
    val sourceIds:List<String>,val rooms:List<String>,val need:BigDecimal,val inventory:BigDecimal,
    val orders:List<Order>,val cost:BigDecimal,val acquired:Boolean){
    val purchased get()=orders.fold(BigDecimal.ZERO){a,b->a+b.pack.size*BigDecimal.valueOf(b.count)}
    val surplus get()=(purchased+inventory-need).max(BigDecimal.ZERO)
}
data class ShoppingResult(val rows:List<ShoppingRow>,val warnings:List<Warning>){
    val total get()=rows.fold(BigDecimal.ZERO){a,b->a+b.cost}
    val remainingCost get()=rows.filter{!it.acquired}.fold(BigDecimal.ZERO){a,b->a+b.cost}
}
internal fun hash(s:String)=MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(java.util.Locale.ROOT,it.toInt() and 255)}
private fun canonical(v:BigDecimal)=v.stripTrailingZeros().toPlainString()
private fun reserved(v:BigDecimal,r:BigDecimal)=v.multiply(BigDecimal.ONE+r.movePointLeft(2))
private fun bd(n:Number)=BigDecimal(n.toString())
object DemandEngine {
    fun collect(rooms:List<SourceRoom>):SourceResult {
        val demands=mutableListOf<Demand>();val warnings=mutableListOf<Warning>()
        for(room in rooms){
            if(room.calculations.none{it.kind!="room_type"})warnings.add(Warning(room.id,Issue.NO_CALCULATIONS))
            val active=mutableSetOf<Int>();var overlap=false
            val wetBrands=mutableSetOf<String>()
            val roomStart=demands.size
            val standalone=room.calculations.any{it.kind=="waterproofing"}
            var duplicateWet=false
            fun register(ids:List<Int>){for(id in ids)if(!active.add(id))overlap=true}
            for(c in room.calculations){
            if(Thread.currentThread().isInterrupted)throw InterruptedException()
            if(c.kind=="room_type")continue
            try{
                val p=room.plan?.let(PlanCodec::decode)
                if(p==null){warnings.add(Warning(c.id,Issue.STALE));continue}
                val fingerprint=hash(PlanCodec.encode(p))
                val revision=hash(c.payload)
                fun add(material:Material,unit:Measure,quantity:BigDecimal,pack:BigDecimal,price:BigDecimal,signature:String,name:String="",suffix:String=material.name,product:CatalogIdentity?=null){
                    if(quantity.signum()>0)demands.add(Demand(c.id+"/"+suffix+"/"+revision,revision,room.name,material,product?.name?:name,unit,quantity,listOf(Pack(pack,price)),signature+(product?.let{"/"+it.compatibility}?:""),surface=if(c.kind=="tiles")c.surface else null,sku=product?.barcode.orEmpty()))
                }
                val start=demands.size
                try{
                    when(c.kind){
                        "tiles"->{
                            val v=TileSavedCodec.decode(c.payload)
                            if(v.planHash!=fingerprint){warnings.add(Warning(c.id,Issue.STALE));continue}
                            val s=v.spec
                            val g=if(c.surface==-1)TileSurface.floor(p)else TileSurface.wall(p,c.surface)
                            if(g.area>0){
                                val r=TileEngine.layout(g,s,v.placement)
                                add(Material.TILE,Measure.PIECE,reserved(bd(r.stock),s.reserve),bd(s.perPack),s.packPrice,"${s.width}/${s.height}",product=v.product)
                                v.wet?.let{wet->
                                    wetBrands.add(wet.brand)
                                    if(standalone)duplicateWet=true
                                    val wetStart=demands.size
                                    try{
                                    WetEngine.validateSurface(wet,c.surface==-1)
                                    WetAudit.validatePurchase(wet,s.joint)
                                    val seen=mutableMapOf<WetRole,Int>()
                                    for(n in WetEngine.calculate(wet,WetEngine.areaM2(g.area),s.reserve)){
                                        val index=seen.getOrDefault(n.product.role,0);seen[n.product.role]=index+1
                                        val unit=when(n.product.unit){WetUnit.KG->Measure.KG;WetUnit.L->Measure.L;WetUnit.M->Measure.M;WetUnit.PIECE->Measure.PIECE}
                                        add(Material.WET_COMPONENT,unit,n.required,n.pack,n.price,wet.brand+"/"+n.product.name+"/"+n.variant,n.name,"wet-"+n.product.role.name+(if(index==0)"" else "-"+index))
                                    }
                                    }catch(e:InterruptedException){throw e}catch(_:Exception){
                                        while(demands.size>wetStart)demands.removeAt(demands.lastIndex)
                                        warnings.add(Warning(c.id,Issue.WET_REVIEW))
                                    }
                                }
                                register(listOf(if(c.surface==-1)-2 else c.surface))
                            }
                        }
                        "waterproofing"->{
                            val v=WaterproofCodec.decode(c.payload)
                            if(v.hash!=fingerprint){warnings.add(Warning(c.id,Issue.STALE));continue}
                            wetBrands.add(v.brand)
                            val seen=mutableMapOf<WetRole,Int>()
                            for(n in WaterproofEngine.calculate(p,v)){
                                val i=seen.getOrDefault(n.product.role,0);seen[n.product.role]=i+1
                                val unit=when(n.product.unit){WetUnit.KG->Measure.KG;WetUnit.L->Measure.L;WetUnit.M->Measure.M;WetUnit.PIECE->Measure.PIECE}
                                add(Material.WET_COMPONENT,unit,n.required,n.pack,n.price,v.brand+"/"+n.product.name+"/"+n.variant,n.name,"waterproof-"+n.product.role.name+"-"+i)
                            }
                        }
                        "flooring"->{
                            val v=FloorSavedCodec.decode(c.payload)
                            if(v.planHash!=fingerprint){warnings.add(Warning(c.id,Issue.STALE));continue}
                            val s=v.spec;val r=FloorEngine.layout(p,s)
                            add(Material.BOARD,Measure.PIECE,reserved(bd(r.stock),s.reserve),bd(s.perPack),s.packPrice,"${s.material}/${s.connection}/${s.length}/${s.width}",product=v.product)
                            if(s.underlayPackM2.signum()>0)add(Material.UNDERLAY,Measure.M2,reserved(bd(r.underlayM2),s.reserve),s.underlayPackM2,s.underlayPrice,"underlay")
                            if(s.skirtingLength>0)add(Material.SKIRTING,Measure.PIECE,reserved(bd(r.skirtingCuts.maxOfOrNull{it.stock}?:0),s.reserve),BigDecimal.ONE,s.skirtingPrice,s.skirtingLength.toString())
                            register(listOf(-2))
                        }
                        "wallpaper"->{
                            val groups=PaperSavedCodec.decodeAll(c.payload)
                            for(v in groups){
                            if(v.hash!=fingerprint){warnings.add(Warning(c.id,Issue.STALE));continue}
                            // A saved room's remnants have no project-wide inventory identity.
                            // Recompute without them rather than consuming the same remainder twice.
                            val s=v.spec.copy(existing=emptyList())
                            if(v.spec.existing.isNotEmpty())warnings.add(Warning(c.id,Issue.LOCAL_REMNANTS))
                            val r=WallpaperEngine.calculate(p,s,v.walls)
                            val suffix=if(groups.size==1)""else "-"+v.walls.min()
                            add(Material.PAPER,Measure.PIECE,reserved(bd(r.newRolls),s.reserve),BigDecimal.ONE,s.rollPrice,"${s.width}/${s.rollLength}/${s.repeat}/${s.offset}/${s.match}/${s.reverse}/${s.rollPhase}",suffix=Material.PAPER.name+suffix,product=v.product)
                            if(s.gluePackKg.signum()>0)add(Material.GLUE,Measure.KG,reserved(r.glueKg,s.reserve),s.gluePackKg,s.gluePrice,"glue",suffix=Material.GLUE.name+suffix)
                            register(v.walls)
                            }
                        }
                        "painting"->{
                            val v=PaintSavedCodec.decode(c.payload)
                            if(v.hash!=fingerprint){warnings.add(Warning(c.id,Issue.STALE));continue}
                            val r=PaintEngine.calculate(p,v.coatings,v.excludeCeilingObstacles)
                            r.materials.forEachIndexed{i,m->
                                val a=m.coating
                                val type=if(a.kind==ProductKind.PAINT)Material.PAINT else Material.PRIMER
                                if(m.requiredL.signum()>0)demands.add(Demand(c.id+"/$i/"+revision,revision,room.name,type,a.product?.name?:a.displayName,Measure.L,m.requiredL,
                                    a.cans.map{Pack(BigDecimal.valueOf(it.ml,3),it.price)}.sortedBy{it.size},a.rgb.toString()+(a.shade?.let{"/"+it.identity}?:"")+(a.product?.let{"/"+it.compatibility}?:""),a.goal,sku=a.product?.barcode.orEmpty()))
                            }
                            register(v.coatings.filter{it.kind==ProductKind.PAINT}.flatMap{it.surfaces})
                        }
                        else->warnings.add(Warning(c.id,Issue.UNKNOWN))
                    }
                }catch(e:Exception){while(demands.size>start)demands.removeAt(demands.lastIndex);throw e}
            }catch(e:InterruptedException){throw e}catch(e:Exception){warnings.add(Warning(c.id,Issue.INVALID))}
        }
            if(overlap)warnings.add(Warning(room.id,Issue.OVERLAP))
            if(duplicateWet){
                demands.subList(roomStart,demands.size).removeAll{it.material==Material.WET_COMPONENT}
                warnings.add(Warning(room.id,Issue.WET_REVIEW))
            }
            if(wetBrands.size>1){
                // A restored project can contain mixed systems even if current editing blocks them.
                // Retain tile counts, but do not recommend purchasing mixed waterproofing families.
                demands.subList(roomStart,demands.size).removeAll{it.material==Material.WET_COMPONENT}
                warnings.add(Warning(room.id,Issue.WET_MIX))
            }
        }
        return SourceResult(demands,warnings)
    }
}
object ShoppingEngine {
    private fun signature(d:Demand)=listOf(d.material.name,d.unit.name,d.compatibility,d.goal.name,
        d.packs.sortedBy{it.size}.joinToString(";"){canonical(it.size)+":"+canonical(it.price)}).joinToString("|")
    fun prune(source:SourceResult,result:ShoppingResult,state:ShoppingState):ShoppingState = state.copy(
        edits=state.edits.filterKeys{key->source.demands.any{it.id==key}},rows=state.rows.filterKeys{key->result.rows.any{it.id==key}})
    fun calculate(source:SourceResult,state:ShoppingState):ShoppingResult{
        val warnings=source.warnings.toMutableList()
        val bySku=source.demands.filter{!state.edits[it.id]?.sku.isNullOrBlank()}.groupBy{state.edits.getValue(it.id).sku.trim()}
        val conflicts=bySku.filterValues{it.map(::signature).distinct().size>1}.keys
        for(sku in conflicts)warnings.add(Warning(sku,Issue.INCOMPATIBLE))
        val groups=source.demands.groupBy{d->
            val sku=state.edits[d.id]?.sku?.trim().orEmpty()
            if(sku.isEmpty()||sku in conflicts)"single:"+d.id else "sku:"+sku+"|"+signature(d)
        }
        val rows=mutableListOf<ShoppingRow>()
        for((key,group)in groups){
            if(Thread.currentThread().isInterrupted)throw InterruptedException()
            try{
                val first=group.first()
                val id=hash(key+"|"+group.sortedBy{it.id}.joinToString(";"){it.id+":"+it.revision})
                val edit=state.rows[id]?:RowEdit()
                require(first.unit!=Measure.PIECE || edit.inventory.stripTrailingZeros().scale()<=0)
                val need=group.fold(BigDecimal.ZERO){a,b->a+b.need}
                val remaining=(need-edit.inventory).max(BigDecimal.ZERO)
                val orders=if(remaining.signum()==0)emptyList()else if(first.packs.size==1){
                    val p=first.packs.single();listOf(Order(p,remaining.divide(p.size,0,RoundingMode.CEILING).longValueExact()))
                }else{
                    val result=CanOptimizer.optimize(remaining,first.packs.map{Can(it.size.movePointRight(3).longValueExact(),it.price)},first.goal)
                    result.counts.map{Order(Pack(BigDecimal.valueOf(it.can.ml,3),it.can.price),it.count)}
                }
                val cost=orders.fold(BigDecimal.ZERO){a,b->a+b.pack.price*BigDecimal.valueOf(b.count)}
                val label=group.mapNotNull{state.edits[it.id]?.name?.takeIf{n->n.isNotBlank()}}.firstOrNull()?:first.name
                rows.add(ShoppingRow(id,first.material,first.unit,label,state.edits[first.id]?.sku?.takeIf{it.isNotBlank()}?:first.sku,group.map{it.id},
                    group.map{it.room}.distinct(),need,edit.inventory,orders,cost,edit.acquired))
            }catch(e:InterruptedException){throw e}catch(e:Exception){warnings.add(Warning(key,Issue.PURCHASE_LIMIT))}
        }
        for(e in state.extras){
            val p=Pack(BigDecimal.ONE,e.price)
            rows.add(ShoppingRow("extra:"+e.id,Material.EXTRA,Measure.PIECE,e.name,"",emptyList(),emptyList(),bd(e.count),BigDecimal.ZERO,listOf(Order(p,e.count)),p.price*bd(e.count),e.acquired))
        }
        return ShoppingResult(rows,warnings)
    }
}
object ShoppingCsv {
    // One row per package type; demand/stock appear only once per material.
    // Summary and warning records are padded to the same ten-column schema.
    fun report(result:ShoppingResult,names:Map<String,String>,header:List<String>,totalLabel:String,remainingLabel:String,warningLabel:String,warnings:List<String>):List<List<String>>{
        require(header.size==10)
        fun n(v:BigDecimal)=v.stripTrailingZeros().toPlainString()
        fun unit(v:Measure)=when(v){Measure.PIECE->"×";Measure.M2->"m²";Measure.KG->"kg";Measure.L->"L";Measure.M->"m"}
        val rows=result.rows.flatMap{r->
            val orders:List<Order?> = if(r.orders.isEmpty())listOf(null)else r.orders
            orders.mapIndexed{i,o->listOf(names.getValue(r.id),r.sku,
                if(i==0)n(r.need)+" "+unit(r.unit)else "",if(i==0)n(r.inventory)else "",
                o?.count?.toString()?:"0",o?.pack?.size?.let(::n)?:"",o?.pack?.price?.let(::n)?:"",
                o?.let{n(it.pack.price*BigDecimal.valueOf(it.count))}?:"0",if(r.acquired)"1"else "0",r.rooms.joinToString(", "))}
        }
        fun summary(label:String,value:BigDecimal)=List(10){i->when(i){0->label;7->n(value);else->""}}
        return listOf(header)+rows+listOf(summary(totalLabel,result.total),summary(remainingLabel,result.remainingCost))+
            warnings.map{w->List(10){i->when(i){0->warningLabel;1->w;else->""}}}
    }
    // All values quoted; neutralize spreadsheet formula prefixes in user-controlled text.
    fun cell(value:String):String{
        val dangerous=value.trimStart().firstOrNull() in listOf('=','+','-','@','\t','\r','\n')
        val safe=if(dangerous)"'"+value else value
        return "\""+safe.replace("\"","\"\"")+"\""
    }
    fun encode(rows:List<List<String>>):String=rows.joinToString("\r\n"){it.joinToString(";"){v->cell(v)}}+"\r\n"
}
