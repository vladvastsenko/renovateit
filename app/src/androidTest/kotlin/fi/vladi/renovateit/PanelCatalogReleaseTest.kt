package fi.vladi.renovateit

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.renovateit.database.ProjectDatabase
import fi.vladi.renovateit.database.ProjectRepository
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.math.CatalogKind
import fi.vladi.renovateit.math.CatalogMaterial
import fi.vladi.renovateit.settings.SettingsRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Runs against the actual signed release, which does not ship the Compose debug test activity. */
@RunWith(AndroidJUnit4::class)
class PanelCatalogReleaseTest {
    @Test fun releaseCatalogDimensionsDriveAndPersistThePanelCalculation() = runBlocking {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val settings = SettingsRepository(ctx)
        val card = CatalogMaterial("panel-release-qa", CatalogKind.PANELING, "Release QA pine",
            width = "96", length = "2700")
        val plan = RoomPlan.rectangle(3000,3500,2500)
        val db = ProjectDatabase.open(ctx)
        val repo = ProjectRepository(db.projects())
        val (project,room) = repo.createWithPlan("Release QA","Room",plan)
        try {
            settings.saveMaterial(card)
            val actual = SettingsRepository(ctx).catalogSnapshot().single { it.id == card.id }
            val (coverage,length) = actual.panelDimensionsMicrometres()
            assertEquals(96_000L,coverage)
            assertEquals(2_700_000L,length)
            val spec = PanelSpec(coverage,length,PanelDirection.VERTICAL,10)
            val result = PanelEngine.layout(plan,spec,listOf(0))
            assertTrue(result.purchaseBoards > 0)
            val saved = PanelSaved(PanelCodec.fingerprint(plan),spec,listOf(0))
            repo.saveRoomCalculation(room,PanelCodec.KIND,PanelCodec.encode(saved))
            val restored = PanelCodec.decode(requireNotNull(repo.loadRoomCalculation(room,PanelCodec.KIND)))
            assertEquals(saved,restored)
        } finally {
            settings.deleteMaterial(card.id)
            repo.delete(project)
            db.close()
        }
    }
}
