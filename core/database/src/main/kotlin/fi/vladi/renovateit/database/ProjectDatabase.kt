package fi.vladi.renovateit.database

import android.content.Context
import androidx.room.*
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

@Dao interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC, id") fun observe(): Flow<List<ProjectEntity>>
    @Insert suspend fun insert(project: ProjectEntity)
    @Query("UPDATE projects SET name = :name, updatedAt = :now WHERE id = :id")
    suspend fun rename(id: String, name: String, now: Long): Int
    @Query("DELETE FROM projects WHERE id = :id") suspend fun delete(id: String): Int
    @Query("SELECT * FROM rooms WHERE projectId = :projectId ORDER BY name, id")
    fun observeRooms(projectId: String): Flow<List<RoomEntity>>
    @Insert suspend fun insertRoom(room: RoomEntity)
    @Query("DELETE FROM rooms WHERE id = :id") suspend fun deleteRoom(id: String): Int
}
@Database(entities = [ProjectEntity::class, RoomEntity::class], version = 1, exportSchema = true)
abstract class ProjectDatabase : RoomDatabase() {
    abstract fun projects(): ProjectDao
    companion object {
        fun open(context: Context): ProjectDatabase =
            Room.databaseBuilder(context.applicationContext, ProjectDatabase::class.java, "renovateit.db").build()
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
    suspend fun deleteRoom(id: String) { check(dao.deleteRoom(id) == 1) }
}
