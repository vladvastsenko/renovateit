package fi.vladi.renovateit

import android.content.Context
import android.graphics.pdf.PdfDocument
import fi.vladi.renovateit.database.ProjectSnapshot
import fi.vladi.renovateit.geometry.PlanCodec
import fi.vladi.renovateit.settings.UnitSystem

/** Compact project PDF: the overview already renders the actual saved floor
 * and wall layouts, including cuts, openings and finishes. Never append a
 * second set of per-material pages. Procurement quantities and warnings are
 * provided once by the project shopping summary. Individual editor exports
 * remain available for detailed working drawings and cut lists. */
internal fun appendProjectLayouts(doc:PdfDocument,context:Context,project:ProjectSnapshot,units:UnitSystem){
    appendCombinedPlan(doc,context,project)
    for(room in project.rooms){
        if(Thread.currentThread().isInterrupted)throw InterruptedException()
        val plan=try{room.plan?.let(PlanCodec::decode)}
            catch(e:InterruptedException){throw e}
            catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(_:Exception){null}
        if(plan==null)continue
        appendRoomOverview(doc,context,project.project.name+" · "+room.room.name,room,plan,units)
    }
}
