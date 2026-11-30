package fi.vladi.renovateit.database
import androidx.room.Room
import fi.vladi.renovateit.geometry.RoomPlan
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ProjectDatabaseTest {
    @Test fun createRenameAndCascade() = runBlocking {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(ctx, ProjectDatabase::class.java).build()
        try {
            val repo = ProjectRepository(db.projects())
            val id = repo.create("Home")
            repo.rename(id, "Apartment")
            assertEquals("Apartment", repo.projects.first().single().name)
            repo.addRoom(id, "Kitchen")
            assertEquals(1, repo.rooms(id).first().size)
            val roomId = repo.rooms(id).first().single().id
            val plan = RoomPlan.rectangle(4_000_000, 3_000_000, 2_500_000)
            repo.savePlan(roomId, plan)
            assertEquals(plan, repo.loadPlan(roomId))
            repo.saveTileCalculation(roomId,-1,"floor")
            repo.saveTileCalculation(roomId,0,"wall")
            assertEquals("floor",repo.loadTileCalculation(roomId,-1))
            assertEquals("wall",repo.loadTileCalculation(roomId,0))
            repo.delete(id)
            assertTrue(repo.projects.first().isEmpty())
            assertTrue(repo.rooms(id).first().isEmpty())
            assertNull(repo.loadPlan(roomId))
            assertNull(repo.loadTileCalculation(roomId,-1))
        } finally { db.close() }
    }
}
