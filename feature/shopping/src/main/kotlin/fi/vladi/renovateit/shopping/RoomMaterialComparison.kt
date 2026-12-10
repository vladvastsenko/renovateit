package fi.vladi.renovateit.shopping

import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.math.*
import fi.vladi.renovateit.tiles.*
import fi.vladi.renovateit.flooring.*
import fi.vladi.renovateit.wallpaper.*
import fi.vladi.renovateit.painting.*
import java.math.BigDecimal
import java.math.RoundingMode

/** Comparison is a read-only estimate on the exact measured plan. The caller
 * supplies explicit planning settings; product data is never inferred from names. */
data class CompareSettings(val reserve:BigDecimal=BigDecimal.TEN,val jointMm:BigDecimal=BigDecimal("3"),
    val coats:Int=2,val tilePattern:TilePattern=TilePattern.STRAIGHT,val angle:Double=0.0,
    val glueFloor:Boolean=false,val floorPattern:FloorPattern=FloorPattern.ROWS,val excludeCeilingObstacles:Boolean=false){
    init { require(reserve in BigDecimal.ZERO..BigDecimal("100")&&jointMm in BigDecimal.ZERO..BigDecimal("20")&&coats in 1..10&&angle.isFinite()) }
}
data class PreviewPolygon(val shell:List<Pair<Double,Double>>,val holes:List<List<Pair<Double,Double>>> = emptyList())
data class LayoutPreview(val surface:Int,val polygons:List<PreviewPolygon>,val rgb:Int?=null,val totalPieces:Int=polygons.size)
data class ComparedMaterial(val card:CatalogMaterial,val area:BigDecimal,val packages:Long,val cost:BigDecimal?,
    val unused:BigDecimal,val unit:Measure,val layouts:List<LayoutPreview>,val review:Boolean=false,val assignments:List<FinishAssignment> = emptyList())
data class FinishAssignment(val kind:String,val surface:Int,val payload:String?)
private fun mm(v:String)=BigDecimal(v).movePointRight(3).setScale(0,RoundingMode.HALF_UP).longValueExact()
private fun bd(v:Double)=BigDecimal.valueOf(v)
private fun tilePreview(surface:Int,r:LayoutResult)=LayoutPreview(surface,r.pieces.take(3000).flatMap{p->p.shapes.map{s->
    PreviewPolygon(s.shell.points.map{it.x to it.y},s.holes.map{h->h.points.map{it.x to it.y}})
}},totalPieces=r.pieces.size)
private fun floorPreview(r:FloorResult)=LayoutPreview(-1,r.pieces.take(3000).map{p->
    PreviewPolygon(p.shape.shell.map{it.x to it.y},p.shape.holes.map{h->h.map{it.x to it.y}})
},totalPieces=r.pieces.size)
private fun paperPreview(r:PaperResult)=r.walls.map{w->LayoutPreview(w.index,r.pieces.filter{it.wall==w.index}.take(3000).flatMap{p->p.shapes.map{s->
    PreviewPolygon(s.shell.map{it.x to it.y},s.holes.map{h->h.map{it.x to it.y}})
}},totalPieces=r.pieces.count{it.wall==w.index})}
private fun paintPreview(r:PaintResult,ids:List<Int>,rgb:Int)=r.surfaces.filter{it.id in ids}.map{s->
    LayoutPreview(if(s.id==-1)-2 else s.id,s.shapes.map{p->PreviewPolygon(p.shell.map{it.x to it.y},p.holes.map{h->h.map{it.x to it.y}})},rgb)
}
object RoomMaterialComparison{
    /** Surface identifiers are those of FinishRoom: -1 floor, -2 ceiling. */
    fun supports(card:CatalogMaterial,surfaces:List<Int>):Boolean{
        if(surfaces.isEmpty())return false
        return when(card.kind){
            CatalogKind.TILE->(surfaces==listOf(-1)||surfaces.all{it>=0})&&card.tileUse.allows(surfaces==listOf(-1))
            CatalogKind.PARQUET,CatalogKind.LAMINATE,CatalogKind.VINYL->surfaces==listOf(-1)
            CatalogKind.WALLPAPER->surfaces.all{it>=0}
            CatalogKind.PAINT,CatalogKind.PRIMER->surfaces.all{it>=0||it==-2}
            else->false
        }
    }
    fun calculate(plan:RoomPlan,surfaces:List<Int>,card:CatalogMaterial,settings:CompareSettings):ComparedMaterial{
        require(card.readyForCalculation&&supports(card,surfaces)&&surfaces.distinct().size==surfaces.size&&surfaces.all{it<0||it in plan.vertices.indices})
        val price=BigDecimal(card.price);val reserve=settings.reserve
        val hash=TileSavedCodec.fingerprint(plan)
        fun result(area:BigDecimal,count:Long,unused:BigDecimal,unit:Measure,layouts:List<LayoutPreview>,review:Boolean=false,assignments:List<FinishAssignment> = emptyList())=
            ComparedMaterial(card,area,count,price.takeIf{it.signum()>0}?.multiply(BigDecimal.valueOf(count)),unused.max(BigDecimal.ZERO),unit,layouts,review,assignments)
        return when(card.kind){
            CatalogKind.TILE->{
                val w=mm(card.width);val h=mm(card.length);val joint=settings.jointMm.movePointRight(3).setScale(0,RoundingMode.HALF_UP).longValueExact()
                val spec=TileSpec(w,h,joint,minOf(3000L,w,h),minOf(100000L,w,h),card.pack.toInt(),reserve,price)
                val rs=surfaces.map{id->id to TileEngine.layout(if(id==-1)TileSurface.floor(plan)else TileSurface.wall(plan,id),spec,Placement(settings.tilePattern,settings.angle,centered=true))}
                val packs=rs.sumOf{it.second.packs}
                val area=bd(rs.sumOf{it.second.installedM2})
                result(area,packs,bd(rs.sumOf{it.second.purchasedTiles*it.second.tileAreaM2-it.second.installedM2}),Measure.M2,
                    rs.map{tilePreview(it.first,it.second)},rs.any{it.second.narrow>0||it.second.reviewPieces>0},
                    rs.map{(id,r)->FinishAssignment("tiles",id,TileSavedCodec.encode(SavedTile(r.spec,r.placement,hash,product=CatalogIdentity.from(card))))})
            }
            CatalogKind.PARQUET,CatalogKind.LAMINATE,CatalogKind.VINYL->{
                val l=mm(card.length);val w=mm(card.width)
                val spec=FloorSpec(l,w,10000,minOf(l,3000),minOf(l,300000),minOf(w,50000),minOf(l,300000),l/3,
                    card.pack.takeIf{it.isNotEmpty()}?.toInt(),reserve,price,FloorMaterial.valueOf(card.kind.name),if(settings.glueFloor)Connection.GLUE else Connection.CLICK,settings.floorPattern,settings.angle,packAreaM2=card.packAreaM2.takeIf{it.isNotEmpty()}?.toBigDecimal())
                val r=FloorEngine.layout(plan,spec)
                result(bd(r.netM2),r.packs,bd((r.purchasedBoards?.let{it*spec.boardAreaM2.toDouble()} ?: (r.packs*requireNotNull(spec.packAreaM2).toDouble()))-r.netM2),Measure.M2,listOf(floorPreview(r)),!r.valid||r.review>0,listOf(FinishAssignment("flooring",-1,FloorSavedCodec.encode(SavedFloor(spec,hash,CatalogIdentity.from(card))))))
            }
            CatalogKind.WALLPAPER->{
                val repeat=mm(card.repeat);val offset=mm(card.offset)
                val spec=PaperSpec(mm(card.width),mm(card.length),repeat,offset,if(repeat==0L)Match.FREE else if(offset==0L)Match.STRAIGHT else Match.OFFSET,
                    false,50000,50000,0,0,0,reserve,price,BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO)
                val r=WallpaperEngine.calculate(plan,spec,surfaces)
                result(bd(r.netM2),r.purchasedRolls,bd(r.purchasedRolls*spec.rollLength.toDouble()/1e6-r.netM2/(spec.width.toDouble()/1e6)),Measure.M,paperPreview(r),assignments=listOf(FinishAssignment("wallpaper",-1,PaperSavedCodec.encode(SavedPaper(spec,surfaces,hash,CatalogIdentity.from(card))))))
            }
            CatalogKind.PAINT,CatalogKind.PRIMER->{
                val rgb=card.color.removePrefix("#").toIntOrNull(16)?:0xffffff
                val ids=surfaces.map{if(it==-2)-1 else it}
                val c=Coating(card.name.take(80),rgb,if(card.kind==CatalogKind.PRIMER)ProductKind.PRIMER else ProductKind.PAINT,ids,
                    if(card.kind==CatalogKind.PRIMER)1 else settings.coats,BigDecimal(card.rate),RateUnit.M2_PER_L,reserve,
                    listOf(Can(BigDecimal(card.volume).movePointRight(3).setScale(0,RoundingMode.HALF_UP).longValueExact(),price)),Goal.REMAINDER,product=CatalogIdentity.from(card))
                val r=PaintEngine.calculate(plan,listOf(c),settings.excludeCeilingObstacles);val m=r.materials.single()
                result(m.areaM2,m.purchase.counts.sumOf{it.count},m.purchase.leftoverL,Measure.L,paintPreview(r,ids,rgb),assignments=listOf(FinishAssignment("painting",-1,PaintSavedCodec.encode(SavedPaint(listOf(c),settings.excludeCeilingObstacles,hash)))))
            }
            else->error("Unsupported comparison")
        }
    }
    /** Replace the selected finish only. Preserve unselected surfaces and primer layers.
     * Explicit confirmation is required by the UI before these edits are persisted. */
    fun assignmentChanges(plan:RoomPlan,records:List<SavedCalculation>,candidate:ComparedMaterial):List<FinishAssignment>{
        val targets=candidate.layouts.map{it.surface}.distinct();require(targets.isNotEmpty())
        val hash=TileSavedCodec.fingerprint(plan)
        val chosen=candidate.assignments;require(chosen.isNotEmpty())
        require(chosen.all{v->val raw=requireNotNull(v.payload);when(v.kind){
            "tiles"->TileSavedCodec.decode(raw).planHash==hash
            "flooring"->FloorSavedCodec.decode(raw).planHash==hash
            "wallpaper"->PaperSavedCodec.decode(raw).hash==hash
            "painting"->PaintSavedCodec.decode(raw).hash==hash
            else->false
        }}){"Room changed during comparison"}
        val kind=chosen.first().kind
        val primerOnly=candidate.card.kind==CatalogKind.PRIMER
        val out=mutableListOf<FinishAssignment>()
        for(old in records){
            when(old.kind){
                "tiles"->if(!primerOnly&&old.surface in targets&&kind!="tiles")out.add(FinishAssignment(old.kind,old.surface,null))
                "flooring"->if(-1 in targets&&kind!="flooring")out.add(FinishAssignment(old.kind,-1,null))
                "wallpaper"->if(!primerOnly&&targets.any{it>=0}){
                    val original=PaperSavedCodec.decodeAll(old.payload)
                    val remaining=original.mapNotNull{g->val walls=g.walls.filterNot{it in targets};if(walls.isEmpty())null else g.copy(walls=walls)}
                    if(kind=="wallpaper"){
                        val next=PaperSavedCodec.decode(chosen.single().payload!!);require(next.hash==hash)
                        out.add(FinishAssignment("wallpaper",-1,PaperSavedCodec.encodeAll(PaperSavedCodec.assign(remaining,next))))
                    }else if(remaining!=original)out.add(FinishAssignment("wallpaper",-1,remaining.takeIf{it.isNotEmpty()}?.let(PaperSavedCodec::encodeAll)))
                }
                "painting"->if(targets.any{it!=-1}){
                    val oldPaint=PaintSavedCodec.decode(old.payload)
                    val ids=targets.filter{it!=-1}.map{if(it==-2)-1 else it}
                    if(kind=="painting"){
                        val next=PaintSavedCodec.decode(chosen.single().payload!!);require(next.hash==hash&&oldPaint.hash==hash&&next.excludeCeilingObstacles==oldPaint.excludeCeilingObstacles)
                        val c=next.coatings.single()
                        out.add(FinishAssignment("painting",-1,PaintSavedCodec.encode(oldPaint.copy(coatings=PaintAssignments.assign(oldPaint.coatings,c)))))
                    }else if(!primerOnly){
                        val remaining=oldPaint.coatings.mapNotNull{c->if(c.kind!=ProductKind.PAINT)c else c.surfaces.filterNot{it in ids}.takeIf{it.isNotEmpty()}?.let{c.copy(surfaces=it)}}
                        if(remaining!=oldPaint.coatings)out.add(FinishAssignment("painting",-1,remaining.takeIf{it.isNotEmpty()}?.let{PaintSavedCodec.encode(oldPaint.copy(coatings=it))}))
                    }
                }
            }
        }
        for(v in chosen)if(out.none{it.kind==v.kind&&it.surface==v.surface}){
            val old=records.firstOrNull{it.kind==v.kind&&it.surface==v.surface}
            val next=if(v.kind=="tiles"&&old!=null){
                // Keep grout colour, not obsolete waterproofing quantities.
                val previous=TileSavedCodec.decode(old.payload)
                val saved=TileSavedCodec.decode(v.payload!!)
                v.copy(payload=TileSavedCodec.encode(saved.copy(grout=previous.grout)))
            }else v
            out.add(next)
        }
        return out
    }
    /** Saved calculations drive display, never guessed textures. Stale records
     * remain excluded, just as in the shopping list and PDF. */
    fun savedPreviews(plan:RoomPlan,records:List<SavedCalculation>):List<LayoutPreview>{
        val hash=TileSavedCodec.fingerprint(plan)
        return records.flatMap{c->
            if(Thread.currentThread().isInterrupted)throw InterruptedException()
            try{when(c.kind){
                "tiles"->TileSavedCodec.decode(c.payload).let{v->if(v.planHash!=hash)emptyList()else listOf(tilePreview(c.surface,TileEngine.layout(if(c.surface==-1)TileSurface.floor(plan)else TileSurface.wall(plan,c.surface),v.spec,v.placement)))}
                "flooring"->FloorSavedCodec.decode(c.payload).let{v->if(v.planHash!=hash)emptyList()else listOf(floorPreview(FloorEngine.layout(plan,v.spec)))}
                "wallpaper"->PaperSavedCodec.decodeAll(c.payload).filter{it.hash==hash}.flatMap{v->paperPreview(WallpaperEngine.calculate(plan,v.spec,v.walls))}
                "painting"->PaintSavedCodec.decode(c.payload).let{v->if(v.hash!=hash)emptyList()else {
                    val r=PaintEngine.calculate(plan,v.coatings,v.excludeCeilingObstacles)
                    v.coatings.filter{it.kind==ProductKind.PAINT}.flatMap{paintPreview(r,it.surfaces,it.rgb)}
                }}
                else->emptyList()
            }}catch(e:InterruptedException){throw e}catch(_:Exception){emptyList()}
        }
    }
}
enum class AccessoryKind { TILE_ADHESIVE, GROUT, SILICONE, UNDERLAY, SKIRTING, THRESHOLD, PAPER_GLUE, PRIMER, MASKING_TAPE, PROTECTIVE_FILM }
data class AccessorySuggestion(val kind:AccessoryKind,val basis:BigDecimal?,val unit:Measure,val product:String="")
object AccessoryIdentity {
    fun legacy(roomId:String,s:AccessorySuggestion)=java.util.UUID.nameUUIDFromBytes(("accessory:"+roomId+":"+s.kind.name+":"+s.product).toByteArray(Charsets.UTF_8)).toString()
    fun prefix(roomId:String,s:AccessorySuggestion)="accessory:"+legacy(roomId,s)+":"
    fun key(roomId:String,s:AccessorySuggestion,plan:RoomPlan,records:List<SavedCalculation>):String {
        val revision=hash(PlanCodec.encode(plan)+"\n"+records.sortedWith(compareBy<SavedCalculation>{it.kind}.thenBy{it.surface}).joinToString("\n"){it.kind+"/"+it.surface+"/"+hash(it.payload)}+"\n"+s.unit.name+"/"+s.basis?.stripTrailingZeros()?.toPlainString())
        return prefix(roomId,s)+revision
    }
    fun sameItem(id:String,roomId:String,s:AccessorySuggestion)=id==legacy(roomId,s)||id.startsWith(prefix(roomId,s))
    fun outdated(id:String,active:Set<String>)=id.startsWith("accessory:")&&id !in active
}
data class AccessoryPreset(val name:String,val unit:Measure,val rate:BigDecimal?,val sizes:List<BigDecimal>,val context:String?,val source:String)
object AccessoryEngine{
    /** Reuse stored supplier data for adhesive/grout/silicone only.
     * The user explicitly chooses the product and confirms its context.
     * No waterproofing products or quantities are exposed. */
    fun presets(s:AccessorySuggestion):List<AccessoryPreset>{
        fun preset(p:WetProduct,source:String)=AccessoryPreset(p.name,when(p.unit){WetUnit.KG->Measure.KG;WetUnit.L->Measure.L;WetUnit.M->Measure.M;WetUnit.PIECE->Measure.PIECE},p.suggestedRate,p.sizes.ifEmpty{listOfNotNull(p.packageHint)},p.rateContext,source)
        if(s.kind==AccessoryKind.TILE_ADHESIVE)return WetCatalogue.families.flatMap{f->f.products.filter{it.role==WetRole.ADHESIVE&&(s.product.isBlank()||it.name==s.product)}.map{preset(it,f.source)}}
        if(s.kind !in setOf(AccessoryKind.GROUT,AccessoryKind.SILICONE)||s.product.isBlank())return emptyList()
        return GroutCatalogue.families.flatMap{f->f.colours.map{GroutChoice(f.key,it)}}.filter{c->
            GroutCatalogue.labels(c)[if(s.kind==AccessoryKind.GROUT)0 else 1]==s.product
        }.flatMap{c->
            val f=GroutCatalogue.family(c)
            WetCatalogue.products(f.brand,c).filter{it.role==if(s.kind==AccessoryKind.GROUT)WetRole.GROUT else WetRole.SILICONE}.map{preset(it,if(s.kind==AccessoryKind.GROUT)f.groutSource else f.siliconeSource)}
        }.distinct()
    }
    /** Suggestions only. Rates are intentionally not invented; exact quantities
     * need user-confirmed product coverage. Existing calculated ancillary items
     * are excluded to avoid suggesting the same purchase twice. */
    fun suggest(plan:RoomPlan,records:List<SavedCalculation>):List<AccessorySuggestion>{
        val hash=TileSavedCodec.fingerprint(plan)
        val out=mutableListOf<AccessorySuggestion>()
        val tileAreas=mutableListOf<Pair<BigDecimal,GroutChoice?>>()
        var excludeCeiling=false
        val primerSurfaces=mutableSetOf<Int>();val paintSurfaces=mutableSetOf<Int>();val paperSurfaces=mutableSetOf<Int>()
        for(c in records){
            if(Thread.currentThread().isInterrupted)throw InterruptedException()
            try{when(c.kind){
                "tiles"->TileSavedCodec.decode(c.payload).let{v->if(v.planHash==hash){
                    val area=(if(c.surface==-1)TileSurface.floor(plan)else TileSurface.wall(plan,c.surface)).area/1e12
                    tileAreas.add(bd(area) to v.grout)
                }}
                "flooring"->FloorSavedCodec.decode(c.payload).let{v->if(v.planHash==hash){
                    val s=v.spec
                    if(s.connection==Connection.CLICK&&s.underlayPackM2.signum()==0)out.add(AccessorySuggestion(AccessoryKind.UNDERLAY,bd(RoomGeometry.metrics(plan).netFloorM2),Measure.M2))
                    if(s.skirtingLength==0L)out.add(AccessorySuggestion(AccessoryKind.SKIRTING,bd(SkirtingEngine.calculate(plan,0,0).lengthM),Measure.M))
                    val doors=plan.openings.count{it.kind==OpeningKind.DOOR}
                    if(doors>0)out.add(AccessorySuggestion(AccessoryKind.THRESHOLD,BigDecimal.valueOf(doors.toLong()),Measure.PIECE))
                }}
                "wallpaper"->PaperSavedCodec.decodeAll(c.payload).filter{it.hash==hash}.forEach{v->
                    paperSurfaces.addAll(v.walls)
                    if(v.spec.gluePackKg.signum()==0)out.add(AccessorySuggestion(AccessoryKind.PAPER_GLUE,bd(v.walls.sumOf{TileSurface.wall(plan,it).area/1e12}),Measure.M2))
                }
                "painting"->PaintSavedCodec.decode(c.payload).let{v->if(v.hash==hash){
                    excludeCeiling=v.excludeCeilingObstacles
                    for(a in v.coatings)if(a.kind==ProductKind.PRIMER)primerSurfaces.addAll(a.surfaces)else paintSurfaces.addAll(a.surfaces)
                }}
            }}catch(e:InterruptedException){throw e}catch(_:Exception){}
        }
        if(tileAreas.isNotEmpty()){
            for((brand,areas) in tileAreas.groupBy{it.second?.let{choice->GroutCatalogue.family(choice).brand}}){
                val product=brand?.let{WetCatalogue.family(it).products.singleOrNull{p->p.role==WetRole.ADHESIVE}?.name}.orEmpty()
                out.add(AccessorySuggestion(AccessoryKind.TILE_ADHESIVE,areas.fold(BigDecimal.ZERO){a,b->a+b.first},Measure.M2,product))
            }
            for((choice,areas) in tileAreas.groupBy{it.second}){
                val labels=choice?.let(GroutCatalogue::labels).orEmpty()
                out.add(AccessorySuggestion(AccessoryKind.GROUT,areas.fold(BigDecimal.ZERO){a,b->a+b.first},Measure.M2,labels.getOrElse(0){""}))
                out.add(AccessorySuggestion(AccessoryKind.SILICONE,null,Measure.M,labels.getOrElse(1){""}))
            }
        }
        val needing=(paintSurfaces+paperSurfaces)-primerSurfaces
        if(needing.isNotEmpty()){
            val area=needing.sumOf{if(it==-1)RoomGeometry.metrics(plan).let{m->if(excludeCeiling)m.netFloorM2 else m.grossFloorM2.toDouble()}else TileSurface.wall(plan,it).area/1e12}
            out.add(AccessorySuggestion(AccessoryKind.PRIMER,bd(area),Measure.M2))
        }
        if(paintSurfaces.isNotEmpty()){
            out.add(AccessorySuggestion(AccessoryKind.MASKING_TAPE,null,Measure.M))
            out.add(AccessorySuggestion(AccessoryKind.PROTECTIVE_FILM,bd(RoomGeometry.metrics(plan).grossFloorM2.toDouble()),Measure.M2))
        }
        return out.filter{it.basis==null||it.basis.signum()>0}.groupBy{Triple(it.kind,it.unit,it.product)}.values.map{items->
            items.first().copy(basis=if(items.any{it.basis==null})null else items.fold(BigDecimal.ZERO){a,b->a+requireNotNull(b.basis)})
        }
    }
    fun packages(basis:BigDecimal,rate:BigDecimal,pack:BigDecimal,reserve:BigDecimal,coverage:Boolean=false):Long{
        require(basis.signum()>0&&rate.signum()>0&&pack.signum()>0&&reserve in BigDecimal.ZERO..BigDecimal("100"))
        return if(coverage)Procurement.packs(basis,rate*pack,reserve)else Procurement.packs(basis*rate,pack,reserve)
    }
}
