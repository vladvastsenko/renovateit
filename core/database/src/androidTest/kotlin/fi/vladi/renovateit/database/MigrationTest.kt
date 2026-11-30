package fi.vladi.renovateit.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class MigrationTest {
    @get:Rule val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        ProjectDatabase::class.java
    )

    @Test fun preservesProjectsAndRooms() {
        val name = "renovateit-migration-test"
        helper.createDatabase(name, 1).apply {
            execSQL("INSERT INTO projects (id,name,createdAt,updatedAt) VALUES ('p','Home',1,1)")
            execSQL("INSERT INTO rooms (id,projectId,name) VALUES ('r','p','Kitchen')")
            close()
        }
        helper.runMigrationsAndValidate(name, 2, true, ProjectDatabase.MIGRATION_1_2).apply {
            query("SELECT name FROM rooms WHERE id='r'").use {
                assertTrue(it.moveToFirst()); assertEquals("Kitchen",it.getString(0))
            }
            execSQL("INSERT INTO room_plans (roomId,payload) VALUES ('r','test')")
            execSQL("DELETE FROM projects WHERE id='p'")
            query("SELECT COUNT(*) FROM room_plans").use { assertTrue(it.moveToFirst()); assertEquals(0,it.getInt(0)) }
            close()
        }
    }
}
