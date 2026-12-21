package fi.vladi.renovateit.database

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import fi.vladi.renovateit.geometry.PlanCodec
import fi.vladi.renovateit.geometry.RoomPlan
import fi.vladi.renovateit.geometry.RoomKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import fi.vladi.renovateit.math.ProjectMarket
import fi.vladi.renovateit.shopping.ShoppingCodec
import fi.vladi.renovateit.shopping.ShoppingState

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    @ColumnInfo(defaultValue = "0") val template:Boolean=false
)
@Entity(tableName = "rooms", foreignKeys = [ForeignKey(entity = ProjectEntity::class,
    parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("projectId")])
data class RoomEntity(@PrimaryKey val id: String, val projectId: String, val name: String)

@Entity(tableName = "room_plans", foreignKeys = [ForeignKey(entity = RoomEntity::class,
    parentColumns = ["id"], childColumns = ["roomId"], onDelete = ForeignKey.CASCADE)])
data class RoomPlanEntity(@PrimaryKey val roomId: String, val payload: String)

@Entity(tableName = "tile_calculations", primaryKeys = ["roomId","surface"],
    foreignKeys = [ForeignKey(entity = RoomEntity::class, parentColumns = ["id"], childColumns = ["roomId"], onDelete = ForeignKey.CASCADE)])
data class TileCalculationEntity(val roomId:String,val surface:Int,val payload:String)

@Entity(tableName = "room_calculations", primaryKeys = ["roomId","kind"],
    foreignKeys = [ForeignKey(entity = RoomEntity::class, parentColumns = ["id"], childColumns = ["roomId"], onDelete = ForeignKey.CASCADE)])
data class RoomCalculationEntity(val roomId:String,val kind:String,val payload:String)

@Entity(tableName="project_shopping",foreignKeys=[ForeignKey(entity=ProjectEntity::class,parentColumns=["id"],childColumns=["projectId"],onDelete=ForeignKey.CASCADE)])
data class ProjectShoppingEntity(@PrimaryKey val projectId:String,val payload:String)
@Entity(tableName="calculation_history",foreignKeys=[ForeignKey(entity=RoomEntity::class,parentColumns=["id"],childColumns=["roomId"],onDelete=ForeignKey.CASCADE)],
    indices=[Index("roomId")])
data class CalculationHistoryEntity(@PrimaryKey val id:String,val roomId:String,val kind:String,val surface:Int,val payload:String,val savedAt:Long)
data class RoomSnapshot(val room:RoomEntity,val plan:String?,val tiles:List<TileCalculationEntity>,val calculations:List<RoomCalculationEntity>,val history:List<CalculationHistoryEntity> = emptyList())
data class ProjectSnapshot(val project:ProjectEntity,val rooms:List<RoomSnapshot>,val shopping:String?)

@Dao interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC, id") fun observe(): Flow<List<ProjectEntity>>
    @Insert suspend fun insert(project: ProjectEntity)
    @Query("UPDATE projects SET name = :name, updatedAt = :now WHERE id = :id")
    suspend fun rename(id: String, name: String, now: Long): Int
    @Query("SELECT * FROM projects WHERE id=:id") suspend fun project(id:String):ProjectEntity?
    @Query("SELECT * FROM rooms WHERE id=:id") suspend fun room(id:String):RoomEntity?
    @Query("SELECT * FROM rooms WHERE projectId=:id ORDER BY name,id") suspend fun roomList(id:String):List<RoomEntity>
    @Query("SELECT * FROM tile_calculations WHERE roomId=:id ORDER BY surface") suspend fun tileList(id:String):List<TileCalculationEntity>
    @Query("SELECT * FROM room_calculations WHERE roomId=:id ORDER BY kind") suspend fun calculationList(id:String):List<RoomCalculationEntity>
    @Query("SELECT payload FROM project_shopping WHERE projectId=:id") suspend fun shopping(id:String):String?
    @Upsert suspend fun upsertShopping(value:ProjectShoppingEntity)
    @Transaction suspend fun changeMarket(id:String,market:ProjectMarket){
        requireNotNull(project(id))
        val state=shopping(id)?.let(ShoppingCodec::decode)?:ShoppingState()
        if(state.market.currency!=market.currency){
            require(state.extras.isEmpty()&&roomList(id).all{r->tileList(r.id).isEmpty()&&calculationList(r.id).all{it.kind=="room_type"}&&history(r.id).isEmpty()})
        }
        upsertShopping(ProjectShoppingEntity(id,ShoppingCodec.encode(state.copy(market=market))))
    }
    @Transaction suspend fun recordShopping(id:String,payload:String){
        val previous=shopping(id)?.let(ShoppingCodec::decode)?:ShoppingState()
        require(ShoppingCodec.decode(payload).market==previous.market)
        upsertShopping(ProjectShoppingEntity(id,payload))
    }
    @Query("SELECT * FROM calculation_history WHERE roomId=:id ORDER BY savedAt DESC,id DESC") suspend fun history(id:String):List<CalculationHistoryEntity>
    @Insert suspend fun insertHistory(value:CalculationHistoryEntity)
    @Query("SELECT * FROM calculation_history WHERE id=:id") suspend fun historyEntry(id:String):CalculationHistoryEntity?
    @Query("DELETE FROM calculation_history WHERE roomId=:roomId AND kind=:kind AND surface=:surface AND id NOT IN (SELECT id FROM calculation_history WHERE roomId=:roomId AND kind=:kind AND surface=:surface ORDER BY savedAt DESC,id DESC LIMIT 20)")
    suspend fun pruneHistory(roomId:String,kind:String,surface:Int)
    @Transaction suspend fun recordCalculation(roomId:String,kind:String,surface:Int,payload:String,now:Long){
        val old=if(kind=="tiles")tileCalculation(roomId,surface)else roomCalculation(roomId,kind)
        if(old==payload)return
        if(old!=null)insertHistory(CalculationHistoryEntity(UUID.randomUUID().toString(),roomId,kind,surface,old,now))
        if(kind=="tiles")saveTileCalculation(TileCalculationEntity(roomId,surface,payload))
        else saveRoomCalculation(RoomCalculationEntity(roomId,kind,payload))
        pruneHistory(roomId,kind,surface)
    }
    @Query("DELETE FROM tile_calculations WHERE roomId=:roomId AND surface=:surface") suspend fun deleteTile(roomId:String,surface:Int):Int
    @Query("DELETE FROM room_calculations WHERE roomId=:roomId AND kind=:kind") suspend fun deleteCalculation(roomId:String,kind:String):Int
    @Transaction suspend fun recordWallTiles(roomId:String,values:Map<Int,String>,now:Long){
        require(values.isNotEmpty()&&values.keys.all{it in 0..127}&&values.values.all{it.length in 1..64000})
        for((surface,payload) in values)recordCalculation(roomId,"tiles",surface,payload,now)
    }
    @Transaction suspend fun archiveCalculation(roomId:String,kind:String,surface:Int,now:Long){
        val old=if(kind=="tiles")tileCalculation(roomId,surface)else roomCalculation(roomId,kind)
        if(old==null)return
        insertHistory(CalculationHistoryEntity(UUID.randomUUID().toString(),roomId,kind,surface,old,now))
        if(kind=="tiles")deleteTile(roomId,surface)else deleteCalculation(roomId,kind)
        pruneHistory(roomId,kind,surface)
    }
    @Transaction suspend fun currentCalculations(roomId:String):List<CalculationHistoryEntity>{
        return tileList(roomId).map{CalculationHistoryEntity("",roomId,"tiles",it.surface,it.payload,0)}+
            calculationList(roomId).filter{it.kind !in setOf("room_type","equipment","room_position")}.map{CalculationHistoryEntity("",roomId,it.kind,-1,it.payload,0)}
    }
    /** Compare active inputs before atomically updating plan and saved parameters. */
    @Transaction suspend fun replacePlanAndCalculations(roomId:String,expectedPlan:String,expected:List<CalculationHistoryEntity>,newPlan:String,updates:List<CalculationHistoryEntity>,now:Long){
        check(plan(roomId)==expectedPlan && currentCalculations(roomId)==expected){"Room changed during recalculation"}
        require(updates.all{v->v.roomId==roomId&&expected.any{it.kind==v.kind&&it.surface==v.surface}&&v.payload.length in 1..(if(v.kind=="tiles")4096 else 64000)})
        savePlan(RoomPlanEntity(roomId,newPlan))
        for(v in updates)recordCalculation(roomId,v.kind,v.surface,v.payload,now)
    }
    @Transaction suspend fun applyFinishAssignments(roomId:String,expectedPlan:String,expected:List<CalculationHistoryEntity>,updates:List<CalculationHistoryEntity>,removals:List<CalculationHistoryEntity>,now:Long){
        check(plan(roomId)==expectedPlan&&currentCalculations(roomId)==expected){"Room changed during comparison"}
        require((updates+removals).all{it.roomId==roomId&&it.kind in setOf("tiles","flooring","wallpaper","painting")&&(if(it.kind=="tiles")it.surface in -1..127 else it.surface==-1)})
        require((updates+removals).map{it.kind to it.surface}.distinct().size==updates.size+removals.size)
        require(updates.all{it.payload.length in 1..(if(it.kind=="tiles")4096 else 64000)})
        require(removals.all{it in expected})
        for(v in removals)archiveCalculation(roomId,v.kind,v.surface,now)
        for(v in updates)recordCalculation(roomId,v.kind,v.surface,v.payload,now)
    }
    @Transaction suspend fun restoreHistory(id:String){
        val entry=requireNotNull(historyEntry(id))
        recordCalculation(entry.roomId,entry.kind,entry.surface,entry.payload,System.currentTimeMillis())
    }
    @Transaction suspend fun snapshot(id:String):ProjectSnapshot{
        val project=requireNotNull(project(id))
        return ProjectSnapshot(project,roomList(id).map{RoomSnapshot(it,plan(it.id),tileList(it.id),calculationList(it.id),history(it.id))},shopping(id))
    }
    @Query("SELECT * FROM projects ORDER BY id") suspend fun projectList():List<ProjectEntity>
    @Transaction suspend fun backupSnapshots():List<ProjectSnapshot> = projectList().map{snapshot(it.id)}
    @Transaction suspend fun importSnapshots(values:List<ProjectSnapshot>){
        for(p in values){
            insert(p.project)
            for(r in p.rooms){
                require(r.room.projectId==p.project.id)
                insertRoom(r.room)
                r.plan?.let{savePlan(RoomPlanEntity(r.room.id,it))}
                for(v in r.tiles){require(v.roomId==r.room.id);saveTileCalculation(v)}
                for(v in r.calculations){require(v.roomId==r.room.id);saveRoomCalculation(v)}
                for(v in r.history){require(v.roomId==r.room.id);insertHistory(v)}
            }
            p.shopping?.let{upsertShopping(ProjectShoppingEntity(p.project.id,it))}
        }
    }
    @Transaction suspend fun insertTypedRoom(room:RoomEntity,kind:String){
        insertRoom(room);saveRoomCalculation(RoomCalculationEntity(room.id,"room_type",kind))
    }
    @Transaction suspend fun copyRoom(sourceId:String,destProject:String,newId:String,name:String,keepPosition:Boolean=false){
        val original=requireNotNull(room(sourceId))
        if(original.projectId!=destProject){
            val a=shopping(original.projectId)?.let(ShoppingCodec::decode)?.market?:ProjectMarket()
            val b=shopping(destProject)?.let(ShoppingCodec::decode)?.market?:ProjectMarket()
            require(a.currency==b.currency)
        }
        insertRoom(original.copy(id=newId,projectId=destProject,name=name))
        plan(sourceId)?.let{savePlan(RoomPlanEntity(newId,it))}
        for(v in tileList(sourceId))saveTileCalculation(v.copy(roomId=newId))
        for(v in calculationList(sourceId))if(keepPosition||v.kind!="room_position")saveRoomCalculation(v.copy(roomId=newId))
    }
    @Transaction suspend fun copyProject(sourceId:String,newId:String,name:String,template:Boolean,now:Long){
        requireNotNull(project(sourceId))
        insert(ProjectEntity(newId,name,now,now,template))
        val market=shopping(sourceId)?.let(ShoppingCodec::decode)?.market?:ProjectMarket()
        if(market!=ProjectMarket())upsertShopping(ProjectShoppingEntity(newId,ShoppingCodec.encode(ShoppingState(market=market))))
        for(r in roomList(sourceId))copyRoom(r.id,newId,UUID.randomUUID().toString(),r.name,true)
    }
    @Query("UPDATE rooms SET name=:name WHERE id=:id") suspend fun renameRoom(id:String,name:String):Int
    @Query("DELETE FROM projects WHERE id = :id") suspend fun delete(id: String): Int
    @Query("SELECT * FROM rooms WHERE projectId = :projectId ORDER BY name, id")
    fun observeRooms(projectId: String): Flow<List<RoomEntity>>
    @Query("SELECT payload FROM room_plans WHERE roomId = :roomId") suspend fun plan(roomId: String): String?
    @Upsert suspend fun savePlan(plan: RoomPlanEntity)
    @Query("SELECT payload FROM tile_calculations WHERE roomId=:roomId AND surface=:surface") suspend fun tileCalculation(roomId:String,surface:Int):String?
    @Upsert suspend fun saveTileCalculation(value:TileCalculationEntity)
    @Query("SELECT payload FROM room_calculations WHERE roomId=:roomId AND kind=:kind") suspend fun roomCalculation(roomId:String,kind:String):String?
    @Transaction suspend fun saveProjectPositions(projectId:String,positions:Map<String,String>){
        val valid=roomList(projectId).map{it.id}.toSet()
        require(positions.keys.all{it in valid})
        for((id,value) in positions)saveRoomCalculation(RoomCalculationEntity(id,"room_position",value))
    }
    @Upsert suspend fun saveRoomCalculation(value:RoomCalculationEntity)
    @Insert suspend fun insertRoom(room: RoomEntity)
    @Query("DELETE FROM rooms WHERE id = :id") suspend fun deleteRoom(id: String): Int
}
@Database(entities = [ProjectEntity::class, RoomEntity::class, RoomPlanEntity::class, TileCalculationEntity::class, RoomCalculationEntity::class, ProjectShoppingEntity::class, CalculationHistoryEntity::class], version = 5, exportSchema = true)
abstract class ProjectDatabase : RoomDatabase() {
    abstract fun projects(): ProjectDao
    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS room_plans (roomId TEXT NOT NULL PRIMARY KEY, payload TEXT NOT NULL, FOREIGN KEY(roomId) REFERENCES rooms(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
            }
        }
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS tile_calculations (roomId TEXT NOT NULL, surface INTEGER NOT NULL, payload TEXT NOT NULL, PRIMARY KEY(roomId,surface), FOREIGN KEY(roomId) REFERENCES rooms(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
            }
        }
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS room_calculations (roomId TEXT NOT NULL, kind TEXT NOT NULL, payload TEXT NOT NULL, PRIMARY KEY(roomId,kind), FOREIGN KEY(roomId) REFERENCES rooms(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
            }
        }
        val MIGRATION_4_5 = object : Migration(4,5){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("ALTER TABLE projects ADD COLUMN template INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS project_shopping (projectId TEXT NOT NULL PRIMARY KEY, payload TEXT NOT NULL, FOREIGN KEY(projectId) REFERENCES projects(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE TABLE IF NOT EXISTS calculation_history (id TEXT NOT NULL PRIMARY KEY, roomId TEXT NOT NULL, kind TEXT NOT NULL, surface INTEGER NOT NULL, payload TEXT NOT NULL, savedAt INTEGER NOT NULL, FOREIGN KEY(roomId) REFERENCES rooms(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_calculation_history_roomId ON calculation_history(roomId)")
            }
        }
        fun open(context: Context): ProjectDatabase =
            Room.databaseBuilder(context.applicationContext, ProjectDatabase::class.java, "renovateit.db").addMigrations(MIGRATION_1_2,MIGRATION_2_3,MIGRATION_3_4,MIGRATION_4_5).build()
    }
}
class ProjectRepository(private val dao: ProjectDao) {
    val projects = dao.observe()
    fun rooms(projectId: String) = dao.observeRooms(projectId)
    private fun clean(name: String): String = name.trim().also { require(it.isNotEmpty() && it.length <= 120) }
    suspend fun create(name: String): String {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        dao.insert(ProjectEntity(id, clean(name), now, now))
        return id
    }
    /** Create the first room and its validated geometry atomically, without empty draft projects. */
    suspend fun createWithPlan(projectName:String,roomName:String,plan:RoomPlan,kind:RoomKind=RoomKind.OTHER):Pair<String,String>{
        val pid=UUID.randomUUID().toString();val rid=UUID.randomUUID().toString()
        val now=System.currentTimeMillis()
        val payload=withContext(Dispatchers.Default){PlanCodec.encode(plan)}
        dao.importSnapshots(listOf(ProjectSnapshot(ProjectEntity(pid,clean(projectName),now,now),
            listOf(RoomSnapshot(RoomEntity(rid,pid,clean(roomName)),payload,emptyList(),listOf(RoomCalculationEntity(rid,"room_type",kind.name)))),null)))
        return pid to rid
    }
    suspend fun rename(id: String, name: String) { check(dao.rename(id, clean(name), System.currentTimeMillis()) == 1) }
    suspend fun delete(id: String) { check(dao.delete(id) == 1) }
    suspend fun addRoom(projectId: String, name: String,kind:RoomKind=RoomKind.OTHER) {
        dao.insertTypedRoom(RoomEntity(UUID.randomUUID().toString(), projectId, clean(name)),kind.name)
    }
    suspend fun roomKind(id:String):RoomKind=dao.roomCalculation(id,"room_type")?.let{RoomKind.valueOf(it)}?:RoomKind.OTHER
    suspend fun setRoomKind(id:String,kind:RoomKind){dao.saveRoomCalculation(RoomCalculationEntity(id,"room_type",kind.name))}
    suspend fun loadPlan(roomId: String): RoomPlan? {
        val raw=dao.plan(roomId)?:return null
        return withContext(Dispatchers.Default){PlanCodec.decode(raw)}
    }
    suspend fun savePlan(roomId: String, plan: RoomPlan) {
        val payload=withContext(Dispatchers.Default){PlanCodec.encode(plan)}
        dao.savePlan(RoomPlanEntity(roomId,payload))
    }
    suspend fun replacePlanAndCalculations(roomId:String,expectedPlan:RoomPlan,expected:List<CalculationHistoryEntity>,next:RoomPlan,updates:List<CalculationHistoryEntity>){
        val raw=requireNotNull(dao.plan(roomId))
        val encoded=withContext(Dispatchers.Default){check(PlanCodec.decode(raw)==expectedPlan){"Room changed during recalculation"};PlanCodec.encode(next)}
        dao.replacePlanAndCalculations(roomId,raw,expected,encoded,updates,System.currentTimeMillis())
    }
    suspend fun applyFinishAssignments(roomId:String,plan:RoomPlan,expected:List<CalculationHistoryEntity>,updates:List<CalculationHistoryEntity>,removals:List<CalculationHistoryEntity>){
        val raw=withContext(Dispatchers.Default){PlanCodec.encode(plan)}
        dao.applyFinishAssignments(roomId,raw,expected,updates,removals,System.currentTimeMillis())
    }
    suspend fun loadTileCalculation(roomId:String,surface:Int):String? {
        require(surface in -1..127)
        return dao.tileCalculation(roomId,surface)
    }
    suspend fun saveWallTiles(roomId:String,values:Map<Int,String>){
        dao.recordWallTiles(roomId,values,System.currentTimeMillis())
    }
    suspend fun saveTileCalculation(roomId:String,surface:Int,payload:String) {
        require(surface in -1..127 && payload.length in 1..4096)
        dao.recordCalculation(roomId,"tiles",surface,payload,System.currentTimeMillis())
    }
    suspend fun loadEquipment(roomId:String):List<fi.vladi.renovateit.geometry.RoomEquipment> =
        dao.roomCalculation(roomId,"equipment")?.let(fi.vladi.renovateit.geometry.EquipmentCodec::decode)?:emptyList()
    suspend fun saveEquipment(roomId:String,items:List<fi.vladi.renovateit.geometry.RoomEquipment>){
        val plan=requireNotNull(loadPlan(roomId))
        val old=loadEquipment(roomId)
        require(items.filter{it.footprint(plan)==null}.all{it in old})
        dao.saveRoomCalculation(RoomCalculationEntity(roomId,"equipment",fi.vladi.renovateit.geometry.EquipmentCodec.encode(items)))
    }
    suspend fun loadRoomCalculation(roomId:String,kind:String):String? {
        require(kind.matches(Regex("[a-z_]{1,32}")))
        return dao.roomCalculation(roomId,kind)
    }
    suspend fun saveRoomCalculation(roomId:String,kind:String,payload:String) {
        require(kind.matches(Regex("[a-z_]{1,32}")) && payload.length in 1..64000)
        dao.recordCalculation(roomId,kind,-1,payload,System.currentTimeMillis())
    }
    suspend fun saveProjectPositions(projectId:String,positions:Map<String,fi.vladi.renovateit.geometry.RoomPosition>){
        dao.saveProjectPositions(projectId,positions.mapValues{fi.vladi.renovateit.geometry.RoomPositionCodec.encode(it.value)})
    }
    suspend fun snapshot(id:String)=dao.snapshot(id)
    suspend fun backupSnapshots()=dao.backupSnapshots()
    suspend fun importSnapshots(values:List<ProjectSnapshot>)=dao.importSnapshots(values)
    suspend fun saveShopping(id:String,payload:String){
        require(payload.length in 1..1_000_000)
        dao.recordShopping(id,payload)
    }
    suspend fun setMarket(id:String,market:ProjectMarket)=dao.changeMarket(id,market)
    suspend fun currentCalculations(roomId:String)=dao.currentCalculations(roomId)
    suspend fun archiveCalculation(roomId:String,kind:String,surface:Int){
        require(kind in setOf("tiles","flooring","wallpaper","painting","waterproofing") && surface in -1..127 ||
            kind == "paneling" && surface == -1)
        dao.archiveCalculation(roomId,kind,surface,System.currentTimeMillis())
    }
    suspend fun history(roomId:String)=dao.history(roomId)
    suspend fun restoreHistory(id:String)=dao.restoreHistory(id)
    suspend fun duplicateProject(id:String,name:String,template:Boolean=false):String{
        val newId=UUID.randomUUID().toString()
        dao.copyProject(id,newId,clean(name),template,System.currentTimeMillis())
        return newId
    }
    suspend fun duplicateRoom(id:String,projectId:String,name:String):String{
        val newId=UUID.randomUUID().toString()
        dao.copyRoom(id,projectId,newId,clean(name))
        return newId
    }
    suspend fun renameRoom(id:String,name:String){check(dao.renameRoom(id,clean(name))==1)}
    suspend fun deleteRoom(id: String) { check(dao.deleteRoom(id) == 1) }
}
