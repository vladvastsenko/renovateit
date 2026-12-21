package fi.vladi.renovateit

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.renovateit.database.ProjectDatabase
import fi.vladi.renovateit.database.ProjectRepository
import fi.vladi.renovateit.settings.UnitSystem
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WallTileEditorTest {
    @get:Rule val compose=createComposeRule()

    @Test fun wholeTileFromFloorStaysAvailableBelowCenteringForWalls() {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val db=ProjectDatabase.open(ctx)
        try {
            val repo=ProjectRepository(db.projects())
            compose.setContent { MaterialTheme { TileEditor(repo,null,UnitSystem.METRIC) } }
            val floorStart=compose.onNodeWithTag("tileStartFloor")
            floorStart.assertDoesNotExist()
            compose.onNodeWithText(ctx.getString(R.string.catalog_tile_walls)).performClick()
            floorStart.performScrollTo().assertIsOff()
            val centered=compose.onNodeWithText(ctx.getString(R.string.tile_centered))
            centered.assertExists()
            check(centered.fetchSemanticsNode().boundsInRoot.top < floorStart.fetchSemanticsNode().boundsInRoot.top)
            floorStart.performClick().assertIsOn()
            centered.assertExists()
            floorStart.performScrollTo().performClick().assertIsOff()
        } finally { db.close() }
    }

    @Test fun standaloneWallHalfOffsetMarksCutsAndCompareCanAvoidThem() {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val db=ProjectDatabase.open(ctx)
        try {
            val repo=ProjectRepository(db.projects())
            compose.setContent { MaterialTheme { TileEditor(repo,null,UnitSystem.METRIC) } }
            fun label(id:Int)=ctx.getString(id)
            fun replace(tag:String,value:String) {
                compose.onNodeWithTag(tag).performScrollTo().performTextReplacement(value)
            }
            fun waitForCount(n:Int) {
                val matcher=hasText(label(R.string.tile_narrow_count)+": "+n,substring=true)
                compose.waitUntil(20_000){compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()}
            }
            compose.onNodeWithText(label(R.string.catalog_tile_walls)).performClick()
            replace("tileSurfaceWidth","104")
            replace("tileSurfaceHeight","40.3")
            replace("tileWidth","400")
            replace("tileHeight","200")
            replace("tileNarrowThreshold","50")
            compose.onNodeWithText(label(R.string.tile_half)).performScrollTo().performClick()
            compose.onNodeWithTag("tileStartWall").performScrollTo().performClick().assertIsOn()
            compose.onNodeWithTag("tileStartWallLeft").assertIsSelected()
            compose.onNodeWithTag("tileStartWallRight").performClick().assertIsSelected()
            compose.onNodeWithText(label(R.string.tile_calculate)).performClick()
            waitForCount(1)
            compose.onNodeWithText(label(R.string.tile_from_wall)+" · "+label(R.string.tile_wall_side_right)).assertExists()
            compose.onNodeWithText(label(R.string.edit_plan)).performClick()
            compose.onNodeWithText(label(R.string.tile_compare)).performClick()
            waitForCount(0)
        } finally { db.close() }
    }
}
