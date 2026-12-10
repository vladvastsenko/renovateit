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

    // MigrationTestHelper opens raw SQLite connections; Room enables this on app connections.
    private fun androidx.sqlite.db.SupportSQLiteDatabase.enableCascadeChecks(){
        setForeignKeyConstraintsEnabled(true)
        query("PRAGMA foreign_keys").use { assertTrue(it.moveToFirst()); assertEquals(1,it.getInt(0)) }
    }

    @Test fun preservesProjectsAndRooms() {
        val name = "renovateit-migration-test"
        helper.createDatabase(name, 1).apply {
            execSQL("INSERT INTO projects (id,name,createdAt,updatedAt) VALUES ('p','Home',1,1)")
            execSQL("INSERT INTO rooms (id,projectId,name) VALUES ('r','p','Kitchen')")
            close()
        }
        helper.runMigrationsAndValidate(name, 2, true, ProjectDatabase.MIGRATION_1_2).apply {
            enableCascadeChecks()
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
            enableCascadeChecks()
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
            enableCascadeChecks()
            query("SELECT payload FROM tile_calculations WHERE roomId='r'").use {
                assertTrue(it.moveToFirst()); assertEquals("oldtile",it.getString(0))
            }
            execSQL("INSERT INTO room_calculations (roomId,kind,payload) VALUES ('r','flooring','test')")
            execSQL("DELETE FROM projects WHERE id='p'")
            query("SELECT COUNT(*) FROM room_calculations").use { assertTrue(it.moveToFirst()); assertEquals(0,it.getInt(0)) }
            close()
        }
    }
    @Test fun preservesVersionFour(){
        val name="renovateit-migration-4-5"
        helper.createDatabase(name,4).apply{
            execSQL("INSERT INTO projects (id,name,createdAt,updatedAt) VALUES ('p','Home',1,1)")
            execSQL("INSERT INTO rooms (id,projectId,name) VALUES ('r','p','Kitchen')")
            execSQL("INSERT INTO room_calculations (roomId,kind,payload) VALUES ('r','painting','old')")
            close()
        }
        helper.runMigrationsAndValidate(name,5,true,ProjectDatabase.MIGRATION_4_5).apply{
            enableCascadeChecks()
            query("SELECT template FROM projects").use{assertTrue(it.moveToFirst());assertEquals(0,it.getInt(0))}
            query("SELECT payload FROM room_calculations").use{assertTrue(it.moveToFirst());assertEquals("old",it.getString(0))}
            execSQL("INSERT INTO project_shopping (projectId,payload) VALUES ('p','test')")
            execSQL("INSERT INTO calculation_history (id,roomId,kind,surface,payload,savedAt) VALUES ('h','r','painting',-1,'old',1)")
            execSQL("DELETE FROM projects WHERE id='p'")
            query("SELECT COUNT(*) FROM project_shopping").use{assertTrue(it.moveToFirst());assertEquals(0,it.getInt(0))}
            query("SELECT COUNT(*) FROM calculation_history").use{assertTrue(it.moveToFirst());assertEquals(0,it.getInt(0))}
            close()
        }
    }
}
