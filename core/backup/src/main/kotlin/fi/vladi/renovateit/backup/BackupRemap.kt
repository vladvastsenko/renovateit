package fi.vladi.renovateit.backup
import fi.vladi.renovateit.shopping.*
import java.util.UUID

object BackupRemap {
    private fun source(p:BackupProject)=DemandEngine.collect(p.rooms.map{r->SourceRoom(r.id,r.name,r.plan,r.calculations.map{
        SavedCalculation(r.id,r.name,it.kind,it.surface,it.payload)
    })})
    // Remap opaque shopping row hashes by matching their complete source membership.
    // No old ID is ever used as a new database primary key.
    fun copy(p:BackupProject,id:()->String={UUID.randomUUID().toString()}):BackupProject{
        val mapping=p.rooms.associate{it.id to id()}
        val copied=p.copy(id=id(),rooms=p.rooms.map{it.copy(id=mapping.getValue(it.id))},shopping=null)
        val raw=p.shopping?:return copied
        val old=ShoppingCodec.decode(raw)
        fun remap(key:String):String? {
            val prefix=key.substringBefore('/')
            val next=mapping[prefix]?:return null
            return next+key.substring(prefix.length)
        }
        val edits=old.edits.mapNotNull{(k,v)->remap(k)?.let{it to v}}.toMap()
        if(old.rows.isEmpty()&&old.extras.isEmpty())return copied.copy(shopping=ShoppingCodec.encode(ShoppingState(edits,emptyMap(),old.extras,old.market)))
        val oldSource=source(p);val newSource=source(copied)
        // Current confirmed extras follow the copied room. Stale/manual extras stay intact;
        // never turn a stale purchase into a newly verified one on restore.
        val extras=old.extras.map{extra->
            val previous=oldSource.accessories.orEmpty().singleOrNull{it.key==extra.id}
            val next=previous?.let{v->newSource.accessories.orEmpty().singleOrNull{it.roomId==mapping[v.roomId]&&it.suggestion==v.suggestion}}
            if(next==null)extra else extra.copy(id=next.key)
        }
        if(old.rows.isEmpty())return copied.copy(shopping=ShoppingCodec.encode(ShoppingState(edits,emptyMap(),extras,old.market)))
        val oldRows=ShoppingEngine.calculate(oldSource,old).rows
        val newState=ShoppingState(edits,emptyMap(),extras,old.market)
        val newRows=ShoppingEngine.calculate(newSource,newState).rows
        val newByMembers=newRows.filter{it.sourceIds.isNotEmpty()}.associateBy{it.sourceIds.sorted()}
        val mapped=mutableMapOf<String,RowEdit>()
        for(row in oldRows){
            val edit=old.rows[row.id]?:continue
            val members=row.sourceIds.map{requireNotNull(remap(it))}.sorted()
            val next=requireNotNull(newByMembers[members]){"Cannot remap shopping row"}
            mapped[next.id]=edit
        }
        return copied.copy(shopping=ShoppingCodec.encode(newState.copy(rows=mapped)))
    }
}
