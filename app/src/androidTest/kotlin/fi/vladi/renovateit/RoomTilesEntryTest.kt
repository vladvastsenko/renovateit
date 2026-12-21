package fi.vladi.renovateit

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.renovateit.database.ProjectDatabase
import fi.vladi.renovateit.database.ProjectRepository
import fi.vladi.renovateit.geometry.RoomPlan
import fi.vladi.renovateit.settings.UnitSystem
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomTilesEntryTest {
    @get:Rule val compose = createComposeRule()

    @Test fun tilesOpenFromAnExistingRoomEditor() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val db = ProjectDatabase.open(ctx)
        val repo = ProjectRepository(db.projects())
        val (projectId, roomId) = runBlocking {
            repo.createWithPlan("Tile entry regression", "Bathroom", RoomPlan.rectangle(3500, 2500, 2500))
        }
        try {
            compose.setContent {
                var inTiles by remember { mutableStateOf(false) }
                MaterialTheme {
                    Box(Modifier.fillMaxSize()) {
                        if (inTiles) TileEditor(repo, roomId, UnitSystem.METRIC)
                        else RoomEditor(repo, roomId, "Bathroom", UnitSystem.METRIC, {}, { inTiles = true }, {}, {}, {})
                    }
                }
            }
            fun label(id: Int) = ctx.getString(id)
            compose.waitUntil(20_000) {
                compose.onAllNodesWithText(label(R.string.repair_finishes)).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText(label(R.string.repair_finishes)).performClick()
            compose.onNodeWithText(label(R.string.tiles)).performScrollTo().performClick()
            compose.waitUntil(20_000) { compose.onAllNodesWithTag("tileWidth").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(ctx.getString(R.string.tile_wall, 1)).performScrollTo().performClick()
            compose.onNodeWithTag("tileStartWall").performScrollTo().performClick().assertIsOn()
            compose.onNodeWithTag("tileStartWallRight").performClick().assertIsSelected()
        } finally {
            runBlocking { repo.delete(projectId) }
            db.close()
        }
    }
}