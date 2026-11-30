package fi.vladi.renovateit.database

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import fi.vladi.renovateit.geometry.PlanCodec
import fi.vladi.renovateit.geometry.RoomPlan
import kotlinx.coroutines.flow.Flow
import java.util.UUID

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long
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

@Dao interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC, id") fun observe(): Flow<List<ProjectEntity>>
    @Insert suspend fun insert(project: ProjectEntity)
    @Query("UPDATE projects SET name = :name, updatedAt = :now WHERE id = :id")
    suspend fun rename(id: String, name: String, now: Long): Int
    @Query("DELETE FROM projects WHERE id = :id") suspend fun delete(id: String): Int
    @Query("SELECT * FROM rooms WHERE projectId = :projectId ORDER BY name, id")
    fun observeRooms(projectId: String): Flow<List<RoomEntity>>
    @Query("SELECT payload FROM room_plans WHERE roomId = :roomId") suspend fun plan(roomId: String): String?
    @Upsert suspend fun savePlan(plan: RoomPlanEntity)
    @Query("SELECT payload FROM tile_calculations WHERE roomId=:roomId AND surface=:surface") suspend fun tileCalculation(roomId:String,surface:Int):String?
    @Upsert suspend fun saveTileCalculation(value:TileCalculationEntity)
    @Query("SELECT payload FROM room_calculations WHERE roomId=:roomId AND kind=:kind") suspend fun roomCalculation(roomId:String,kind:String):String?
    @Upsert suspend fun saveRoomCalculation(value:RoomCalculationEntity)
    @Insert suspend fun insertRoom(room: RoomEntity)
    @Query("DELETE FROM rooms WHERE id = :id") suspend fun deleteRoom(id: String): Int
}
@Database(entities = [ProjectEntity::class, RoomEntity::class, RoomPlanEntity::class, TileCalculationEntity::class, RoomCalculationEntity::class], version = 4, exportSchema = true)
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
        fun open(context: Context): ProjectDatabase =
            Room.databaseBuilder(context.applicationContext, ProjectDatabase::class.java, "renovateit.db").addMigrations(MIGRATION_1_2,MIGRATION_2_3,MIGRATION_3_4).build()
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
    suspend fun rename(id: String, name: String) { check(dao.rename(id, clean(name), System.currentTimeMillis()) == 1) }
    suspend fun delete(id: String) { check(dao.delete(id) == 1) }
    suspend fun addRoom(projectId: String, name: String) {
        dao.insertRoom(RoomEntity(UUID.randomUUID().toString(), projectId, clean(name)))
    }
    suspend fun loadPlan(roomId: String): RoomPlan? = dao.plan(roomId)?.let(PlanCodec::decode)
    suspend fun savePlan(roomId: String, plan: RoomPlan) {
        dao.savePlan(RoomPlanEntity(roomId, PlanCodec.encode(plan)))
    }
    suspend fun loadTileCalculation(roomId:String,surface:Int):String? {
        require(surface in -1..127)
        return dao.tileCalculation(roomId,surface)
    }
    suspend fun saveTileCalculation(roomId:String,surface:Int,payload:String) {
        require(surface in -1..127 && payload.length in 1..4096)
        dao.saveTileCalculation(TileCalculationEntity(roomId,surface,payload))
    }
    suspend fun loadRoomCalculation(roomId:String,kind:String):String? {
        require(kind.matches(Regex("[a-z_]{1,32}")))
        return dao.roomCalculation(roomId,kind)
    }
    suspend fun saveRoomCalculation(roomId:String,kind:String,payload:String) {
        require(kind.matches(Regex("[a-z_]{1,32}")) && payload.length in 1..64000)
        dao.saveRoomCalculation(RoomCalculationEntity(roomId,kind,payload))
    }
    suspend fun deleteRoom(id: String) { check(dao.deleteRoom(id) == 1) }
}
