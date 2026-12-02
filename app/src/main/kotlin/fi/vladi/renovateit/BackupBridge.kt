package fi.vladi.renovateit
import fi.vladi.renovateit.backup.*
import fi.vladi.renovateit.database.*
import fi.vladi.renovateit.settings.*
import java.util.UUID

internal object BackupBridge{
    fun export(snapshots:List<ProjectSnapshot>,settings:UserSettings)=BackupData(
        BackupSettings(settings.language,settings.chosen,settings.units.name,settings.storeCountry,settings.preferredName),
        snapshots.map{p->BackupProject(p.project.id,p.project.name,p.project.createdAt,p.project.updatedAt,p.project.template,
            p.rooms.map{r->BackupRoom(r.room.id,r.room.name,r.plan,
                r.tiles.map{BackupCalculation("tiles",it.surface,it.payload)}+r.calculations.map{BackupCalculation(it.kind,-1,it.payload)},
                r.history.map{BackupHistory(BackupCalculation(it.kind,it.surface,it.payload),it.savedAt)})},p.shopping)})
    fun imports(data:BackupData,selected:Set<String>):List<ProjectSnapshot>{
        BackupArchive.validate(data)
        require(selected.all{id->data.projects.any{it.id==id}})
        return data.projects.filter{it.id in selected}.map{BackupRemap.copy(it)}.map{p->
            ProjectSnapshot(ProjectEntity(p.id,p.name,p.createdAt,p.updatedAt,p.template),p.rooms.map{r->
                RoomSnapshot(RoomEntity(r.id,p.id,r.name),r.plan,
                    r.calculations.filter{it.kind=="tiles"}.map{TileCalculationEntity(r.id,it.surface,it.payload)},
                    r.calculations.filter{it.kind!="tiles"}.map{RoomCalculationEntity(r.id,it.kind,it.payload)},
                    r.history.map{CalculationHistoryEntity(UUID.randomUUID().toString(),r.id,it.calculation.kind,it.calculation.surface,it.calculation.payload,it.savedAt)})
            },p.shopping)
        }
    }
}
