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
    @Test fun preservesPlansFromVersionTwo() {
        val name = "renovateit-migration-2-3"
        helper.createDatabase(name, 2).apply {
            execSQL("INSERT INTO projects (id,name,createdAt,updatedAt) VALUES ('p','Home',1,1)")
            execSQL("INSERT INTO rooms (id,projectId,name) VALUES ('r','p','Kitchen')")
            execSQL("INSERT INTO room_plans (roomId,payload) VALUES ('r','oldplan')")
            close()
        }
        helper.runMigrationsAndValidate(name, 3, true, ProjectDatabase.MIGRATION_2_3).apply {
            query("SELECT payload FROM room_plans WHERE roomId='r'").use {
                assertTrue(it.moveToFirst()); assertEquals("oldplan",it.getString(0))
            }
            execSQL("INSERT INTO tile_calculations (roomId,surface,payload) VALUES ('r',-1,'test')")
            execSQL("DELETE FROM projects WHERE id='p'")
            query("SELECT COUNT(*) FROM tile_calculations").use { assertTrue(it.moveToFirst()); assertEquals(0,it.getInt(0)) }
            close()
        }
    }
    @Test fun preservesTileCalculationsFromVersionThree() {
        val name = "renovateit-migration-3-4"
        helper.createDatabase(name,3).apply {
            execSQL("INSERT INTO projects (id,name,createdAt,updatedAt) VALUES ('p','Home',1,1)")
            execSQL("INSERT INTO rooms (id,projectId,name) VALUES ('r','p','Kitchen')")
            execSQL("INSERT INTO tile_calculations (roomId,surface,payload) VALUES ('r',-1,'oldtile')")
            close()
        }
        helper.runMigrationsAndValidate(name,4,true,ProjectDatabase.MIGRATION_3_4).apply {
            query("SELECT payload FROM tile_calculations WHERE roomId='r'").use {
                assertTrue(it.moveToFirst()); assertEquals("oldtile",it.getString(0))
            }
            execSQL("INSERT INTO room_calculations (roomId,kind,payload) VALUES ('r','flooring','test')")
            execSQL("DELETE FROM projects WHERE id='p'")
            query("SELECT COUNT(*) FROM room_calculations").use { assertTrue(it.moveToFirst()); assertEquals(0,it.getInt(0)) }
            close()
        }
    }
}
