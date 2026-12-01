package fi.vladi.renovateit

import fi.vladi.renovateit.database.ProjectRepository
import fi.vladi.renovateit.geometry.RoomPlan
import fi.vladi.renovateit.shopping.SavedMaterialRefresh
import fi.vladi.renovateit.tiles.TileSavedCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

/** Only opening edits are automatically rebased. Topology changes keep the existing
 * stale-input safeguard. Recalculation is not a user ad-count event. */
internal suspend fun ProjectRepository.savePlanRefreshingOpenings(roomId:String,old:RoomPlan?,next:RoomPlan){
    if(old==null||!SavedMaterialRefresh.onlyOpeningsChanged(old,next)){savePlan(roomId,next);return}
    refreshRoomMaterials(roomId,old,next,TileSavedCodec.fingerprint(old))
}
internal suspend fun ProjectRepository.refreshRoomMaterials(roomId:String,old:RoomPlan,next:RoomPlan=old,oldHash:String?=null){
    val recorded=currentCalculations(roomId)
    val updates=runInterruptible(Dispatchers.Default){
        recorded.mapNotNull{r->
            val payload=SavedMaterialRefresh.refresh(r.kind,r.surface,r.payload,oldHash,next)
            if(payload==r.payload)null else r.copy(payload=payload)
        }
    }
    replacePlanAndCalculations(roomId,old,recorded,next,updates)
}
