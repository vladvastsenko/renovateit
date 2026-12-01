package fi.vladi.renovateit

import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import fi.vladi.renovateit.database.ProjectSnapshot
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.settings.UnitSystem
import fi.vladi.renovateit.tiles.*
import fi.vladi.renovateit.flooring.*
import fi.vladi.renovateit.wallpaper.*
import fi.vladi.renovateit.painting.*
import java.math.BigDecimal
import java.math.RoundingMode

/** Regenerate only active saved calculations. History and unselected comparison
 * alternatives are not purchase commitments. Stale/invalid inputs are explicit. */
internal fun appendProjectLayouts(doc:PdfDocument,context:Context,project:ProjectSnapshot,units:UnitSystem){
    val w=842;val h=595
    fun label(id:Int)=context.getString(id)
    fun wall(i:Int)=context.getString(R.string.tile_wall,i+1)
    fun surface(i:Int)=if(i<0)label(R.string.tile_floor)else wall(i)
    val unit=if(units==UnitSystem.METRIC)"mm" else "in"
    fun dim(v:Long)=BigDecimal.valueOf(v).divide(BigDecimal.valueOf(if(units==UnitSystem.METRIC)1000L else 25400L),3,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
    fun n(v:Number)=java.text.NumberFormat.getNumberInstance(context.resources.configuration.locales[0]).apply{maximumFractionDigits=3}.format(v)
    fun area(v:Double)=n(v*(if(units==UnitSystem.METRIC)1.0 else 10.7639104167))+" "+if(units==UnitSystem.METRIC)"m²" else "ft²"
    fun page(draw:(android.graphics.Canvas)->Unit){
        val p=doc.startPage(PdfDocument.PageInfo.Builder(w,h,doc.pages.size+1).create())
        try{draw(p.canvas)}finally{doc.finishPage(p)}
    }
    fun textPages(title:String,lines:List<String>){
        val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.BLACK;textSize=11f}
        val wrapped=lines.flatMap{line->
            var remaining=line;val parts=mutableListOf<String>()
            while(remaining.isNotEmpty()){val count=paint.breakText(remaining,true,w-48f,null).coerceIn(1,remaining.length);parts.add(remaining.take(count));remaining=remaining.drop(count)}
            parts.ifEmpty{listOf("")}
        }
        for(group in wrapped.chunked((h-80)/16)){
            page{c->paint.textSize=14f;c.drawText(title,24f,29f,paint);paint.textSize=11f
                group.forEachIndexed{i,line->c.drawText(line,24f,52f+i*16f,paint)}}
        }
    }
    fun wetRows(brand:String,needs:List<WetNeed>,tileCost:BigDecimal?=null):List<String>{
        val total=needs.fold(BigDecimal.ZERO){sum,v->sum+v.cost}
        return listOf(brand+" · "+WetCatalogue.family(brand).name,label(R.string.wet_note))+
            needs.filter{it.count>0}.flatMap{v->listOf(v.name,n(v.required)+" "+wetUnit(v.product.unit)+" · "+v.count+" × "+n(v.pack)+" "+wetUnit(v.product.unit)+" · "+n(v.cost))}+
            listOf(label(R.string.wet_total)+": "+n(total))+(tileCost?.let{listOf(label(R.string.tile_total)+": "+n(it+total))}?:emptyList())
    }
    fun productRows(v:fi.vladi.renovateit.math.CatalogIdentity?)=v?.let{listOf(it.name)+(if(it.barcode.isNotBlank())listOf(label(R.string.catalog_barcode)+": "+it.barcode)else emptyList())}?:emptyList()
    fun warning(title:String,stale:Boolean){textPages(title,listOf(label(if(stale)R.string.shop_stale else R.string.shop_invalid)))}
    fun <T> decode(title:String,load:()->T):T?=try{load()}catch(e:InterruptedException){throw e}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){warning(title,false);null}
    for(room in project.rooms){
        if(Thread.currentThread().isInterrupted)throw InterruptedException()
        val name=project.project.name+" · "+room.room.name
        val plan=decode(name){PlanCodec.decode(requireNotNull(room.plan))}
        if(plan==null)continue
        val hash=TileSavedCodec.fingerprint(plan)
        appendRoomOverview(doc,context,name,room,plan,units)
        // Match procurement policy: do not publish competing wet-system purchase quantities.
        val standalone=room.calculations.filter{it.kind=="waterproofing"}
        val tileWet=room.tiles.mapNotNull{entry->runCatching{TileSavedCodec.decode(entry.payload)}.getOrNull()?.takeIf{it.planHash==hash}?.wet}
        val standaloneWet=standalone.mapNotNull{entry->runCatching{WaterproofCodec.decode(entry.payload)}.getOrNull()?.takeIf{it.hash==hash}}
        val mixedWet=(tileWet.map{it.brand}+standaloneWet.map{it.brand}).distinct().size>1
        val duplicateWet=standalone.isNotEmpty()&&tileWet.isNotEmpty()
        if(mixedWet||duplicateWet)textPages(name+" · "+label(R.string.wet_title),listOf(label(if(mixedWet)R.string.wet_mix else R.string.wet_purchase_review)))
        for(entry in room.tiles){
            val title=name+" · "+label(R.string.tiles)+" · "+surface(entry.surface)
            val s=decode(title){TileSavedCodec.decode(entry.payload)}?:continue
            if(s.planHash!=hash){warning(title,true);continue}
            val r=decode(title){TileEngine.layout(if(entry.surface<0)TileSurface.floor(plan)else TileSurface.wall(plan,entry.surface),s.spec,s.placement)}?:continue
            val rows=productRows(s.product)+listOf(label(R.string.tile_width)+" × "+label(R.string.tile_height)+": "+dim(r.spec.width)+" × "+dim(r.spec.height)+" "+unit,
                label(R.string.tile_joint)+": "+dim(r.spec.joint)+" "+unit,label(R.string.tile_angle)+": "+n(r.placement.angle)+"°",
                label(R.string.tile_full)+": "+r.full,label(R.string.tile_cut)+": "+r.trimmed,label(R.string.tile_stock)+": "+r.stock,
                label(R.string.tile_packs)+": "+r.packs,label(R.string.tile_total)+": "+n(r.price))+
                (if(r.belowHalf>0)listOf(label(R.string.tile_half_warning)+": "+r.belowHalf)else emptyList())+
                (s.grout?.let(GroutCatalogue::labels)?:emptyList())+(s.wet?.let{listOf(WetCatalogue.family(it.brand).name)}?:emptyList())
            page{renderTilePage(it,r,title,rows,units,w,h,plan.tileOpeningMarks(entry.surface))}
            if(!mixedWet&&!duplicateWet)s.wet?.let{wet->
                val heading=title+" · "+label(R.string.wet_title)
                val needs=decode(heading){
                    WetEngine.validateSurface(wet,entry.surface==-1)
                    WetAudit.validatePurchase(wet,s.spec.joint)
                    val geometry=if(entry.surface==-1)TileSurface.floor(plan)else TileSurface.wall(plan,entry.surface)
                    WetEngine.calculate(wet,WetEngine.areaM2(geometry.area),s.spec.reserve)
                }
                if(needs!=null)textPages(heading,wetRows(wet.brand,needs,r.price))
            }
        }
        for(entry in room.calculations){
            when(entry.kind){
                "waterproofing"->{
                    val title=name+" · "+label(R.string.room_waterproof)
                    val s=decode(title){WaterproofCodec.decode(entry.payload)}?:continue
                    if(s.hash!=hash){warning(title,true);continue}
                    if(mixedWet||duplicateWet)continue
                    val needs=decode(title){WaterproofEngine.calculate(plan,s)}?:continue
                    textPages(title,listOf(s.surfaces.joinToString(" · "){surface(it)},area(WaterproofEngine.area(plan,s.surfaces).toDouble()))+wetRows(s.brand,needs))
                }
                "flooring"->{
                    val title=name+" · "+label(R.string.flooring)
                    val s=decode(title){FloorSavedCodec.decode(entry.payload)}?:continue
                    if(s.planHash!=hash){warning(title,true);continue}
                    val r=decode(title){FloorEngine.layout(plan,s.spec)}?:continue
                    val material=label(when(s.spec.material){FloorMaterial.PARQUET->R.string.floor_parquet;FloorMaterial.LAMINATE->R.string.floor_laminate;FloorMaterial.VINYL->R.string.floor_vinyl})
                    val heading=name+" · "+material
                    val rows=productRows(s.product)+listOf(label(R.string.floor_board_length)+" × "+label(R.string.tile_width)+": "+dim(r.spec.length)+" × "+dim(r.spec.width)+" "+unit,
                        label(R.string.floor_gap)+": "+dim(r.spec.gap)+" "+unit,label(R.string.tile_angle)+": "+n(r.spec.angle)+"°",label(R.string.floor_area)+": "+area(r.netM2),
                        label(R.string.floor_stock)+": "+r.stock,label(R.string.tile_packs)+": "+r.packs,label(R.string.floor_underlay)+": "+area(r.underlayM2),
                        label(R.string.tile_total)+": "+n(r.total),label(R.string.tile_review)+": "+r.review)
                    page{drawFloorPage(it,r,heading,rows,w,h,plan.floorOpeningMarks())}
                }
                "wallpaper"->{
                    val title=name+" · "+label(R.string.wallpaper)
                    val groups=decode(title){PaperSavedCodec.decodeAll(entry.payload)}?:continue
                    for(s in groups){
                    if(s.hash!=hash){warning(title,true);continue}
                    val r=decode(title){WallpaperEngine.calculate(plan,s.spec,s.walls)}?:continue
                    val rows=productRows(s.product)+listOf(label(R.string.paper_roll_width)+" × "+label(R.string.paper_roll_length)+": "+dim(r.spec.width)+" × "+dim(r.spec.rollLength)+" "+unit,
                        label(R.string.paper_repeat)+": "+dim(r.spec.repeat),label(R.string.paper_drop)+": "+dim(r.spec.offset),label(R.string.wall_area)+": "+area(r.netM2),
                        label(R.string.paper_pieces)+": "+r.pieces.size,label(R.string.paper_rolls_buy)+": "+r.purchasedRolls,
                        label(R.string.paper_glue)+": "+n(r.glueKg)+" kg",label(R.string.tile_total)+": "+n(r.total))
                    val wallLabel=wall(0).substringBeforeLast('1').trim()
                    val legend=label(R.string.paper_legend)+" · "+label(R.string.paper_phase_marks)
                    for(v in r.walls)page{drawPaperPage(it,r,v,title,wallLabel,rows,legend,w,h,plan.wallOpeningMarks(v.index))}
                    }
                }
                "painting"->{
                    val title=name+" · "+label(R.string.paint)
                    val s=decode(title){PaintSavedCodec.decode(entry.payload)}?:continue
                    if(s.hash!=hash){warning(title,true);continue}
                    val r=decode(title){PaintEngine.calculate(plan,s.coatings,s.excludeCeilingObstacles)}?:continue
                    for(m in r.materials){
                        val rows=productRows(m.coating.product)+listOf(label(if(m.coating.kind==ProductKind.PAINT)R.string.paint_finish else R.string.paint_primer)+" · "+m.coating.displayName+" · #"+String.format(java.util.Locale.ROOT,"%06X",m.coating.rgb),
                            label(R.string.paint_coats)+": "+m.coating.coats,label(R.string.paint_required)+": "+n(m.requiredL)+" L",
                            label(R.string.paint_bought)+": "+n(m.purchase.purchasedL)+" L",
                            m.purchase.counts.joinToString(" + "){n(BigDecimal.valueOf(it.can.ml,3))+" L × "+it.count},
                            label(R.string.tile_total)+": "+n(m.purchase.cost))
                        for(v in r.surfaces.filter{it.id in m.coating.surfaces}){
                            val face=if(v.id<0)label(R.string.paint_ceiling)else wall(v.id)
                            page{drawPaintPage(it,v,m.coating.rgb,title,face,rows+listOf(label(R.string.paint_surface_area)+": "+area(v.areaM2.toDouble())),w,h,plan.wallOpeningMarks(v.id))}
                        }
                    }
                }
            }
        }
    }
}
