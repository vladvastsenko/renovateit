package fi.vladi.renovateit.shopping

import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.tiles.*
import fi.vladi.renovateit.flooring.*
import fi.vladi.renovateit.wallpaper.*
import fi.vladi.renovateit.painting.*

/** Saved calculations store inputs, not cached quantities. Validate with the real
 * engines before refreshing the fingerprint; preserve all selected materials. */
object SavedMaterialRefresh {
    fun onlyOpeningsChanged(old:RoomPlan,next:RoomPlan)=old.openings!=next.openings&&old.copy(openings=next.openings)==next

    /** oldHash=null is an explicit user-requested recalculation of stale inputs.
     * Invalid or previously stale automatic inputs remain unchanged. */
    fun refresh(kind:String,surface:Int,payload:String,oldHash:String?,next:RoomPlan):String{
        val hash=TileSavedCodec.fingerprint(next)
        fun eligible(savedHash:String)=savedHash!=hash&&(oldHash==null||oldHash==savedHash)
        fun attempt(original:String,run:()->String):String{
            if(Thread.currentThread().isInterrupted)throw InterruptedException()
            return try{run()}catch(e:InterruptedException){throw e}catch(e:java.util.concurrent.CancellationException){throw e}catch(_:Exception){original}
        }
        return attempt(payload){
            when(kind){
                "tiles"->{
                    val s=TileSavedCodec.decode(payload)
                    if(!eligible(s.planHash))payload else {
                        val geometry=if(surface==-1)TileSurface.floor(next)else TileSurface.wall(next,surface)
                        val placement=if(s.placement.floorAnchor!=null)s.placement.copy(floorAnchor=next.wallHeight)else s.placement
                        TileEngine.layout(geometry,s.spec,placement)
                        s.wet?.let{WetEngine.validateSurface(it,surface==-1);WetAudit.validatePurchase(it,s.spec.joint);WetEngine.calculate(it,WetEngine.areaM2(geometry.area),s.spec.reserve)}
                        TileSavedCodec.encode(s.copy(planHash=hash,placement=placement))
                    }
                }
                "flooring"->{
                    val s=FloorSavedCodec.decode(payload)
                    if(!eligible(s.planHash))payload else {FloorEngine.layout(next,s.spec);FloorSavedCodec.encode(s.copy(planHash=hash))}
                }
                "wallpaper"->{
                    val groups=PaperSavedCodec.decodeAll(payload)
                    val changed=groups.map{s->
                        if(!eligible(s.hash))s else PaperSavedCodec.decode(attempt(PaperSavedCodec.encode(s)){
                            WallpaperEngine.calculate(next,s.spec,s.walls)
                            PaperSavedCodec.encode(s.copy(hash=hash))
                        })
                    }
                    if(changed==groups)payload else PaperSavedCodec.encodeAll(changed)
                }
                "painting"->{
                    val s=PaintSavedCodec.decode(payload)
                    if(!eligible(s.hash))payload else {PaintEngine.calculate(next,s.coatings,s.excludeCeilingObstacles);PaintSavedCodec.encode(s.copy(hash=hash))}
                }
                "waterproofing"->{
                    val s=WaterproofCodec.decode(payload)
                    if(!eligible(s.hash))payload else {
                        val fresh=s.copy(hash=hash);WaterproofEngine.calculate(next,fresh);WaterproofCodec.encode(fresh)
                    }
                }
                else->payload
            }
        }
    }
}
