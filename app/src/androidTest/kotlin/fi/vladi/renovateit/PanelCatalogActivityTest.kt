package fi.vladi.renovateit

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.renovateit.database.ProjectDatabase
import fi.vladi.renovateit.database.ProjectRepository
import fi.vladi.renovateit.geometry.PanelCodec
import fi.vladi.renovateit.geometry.RoomPlan
import fi.vladi.renovateit.math.CatalogKind
import fi.vladi.renovateit.settings.UnitSystem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PanelCatalogActivityTest {
    @get:Rule val compose=createComposeRule()

    @Test fun boardSavedFromMaterialsPrefillsRoomFinishingAndSavesTheLayout() {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val settings=(ctx.applicationContext as RenovateApplication).settings
        val db=ProjectDatabase.open(ctx)
        val repo=ProjectRepository(db.projects())
        val plan=RoomPlan.rectangle(3000,3500,2500)
        val (project,room)=runBlocking { repo.createWithPlan("Panel test","Room",plan) }
        val name="Panel test 96 × 2700"
        val stage=mutableStateOf(0)
        fun label(id:Int)=ctx.getString(id)
        fun text(value:String)=compose.onNode(hasText(value) and hasClickAction())
        fun replace(label:Int,value:String){
            compose.onNode(hasSetTextAction() and hasText(ctx.getString(label),substring=true))
                .performScrollTo().performTextReplacement(value)
        }
        try {
            compose.setContent {
                MaterialTheme {
                    when(stage.value){
                        0->MaterialCatalogScreen(settings){}
                        1->PanelDialog(repo,room,plan,UnitSystem.METRIC,{}){stage.value=2}
                    }
                }
            }
            compose.onNodeWithTag("catalogCategories").performScrollToNode(hasText(label(R.string.panel_title)))
            text(label(R.string.panel_title)).performClick()
            text(label(R.string.catalog_add)).performClick()
            replace(R.string.name,name)
            replace(R.string.panel_coverage,"96")
            replace(R.string.panel_stock_length,"2700")
            text(label(R.string.save)).performClick()
            compose.waitUntil(20_000){runBlocking{settings.catalogSnapshot().any{it.name==name}}}
            val board=runBlocking{settings.catalogSnapshot().single{it.name==name}}
            assertEquals(CatalogKind.PANELING,board.kind)
            assertEquals(96_000L to 2_700_000L,board.panelDimensionsMicrometres())
            compose.runOnIdle{stage.value=1}
            compose.waitUntil(20_000){compose.onAllNodesWithTag("panelChooseCatalog").fetchSemanticsNodes().isNotEmpty()}
            compose.onNodeWithTag("panelChooseCatalog").performScrollTo().performClick()
            text(name).performClick()
            compose.onNodeWithTag("panelWorkingWidth").performScrollTo().assertTextContains("9.6")
            compose.onNodeWithTag("panelBoardLength").performScrollTo().assertTextContains("270")
            compose.waitUntil(20_000){
                compose.onAllNodes(hasText(label(R.string.save)) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
            }
            text(label(R.string.save)).performClick()
            compose.waitUntil(20_000){stage.value==2}
            val saved=runBlocking{PanelCodec.decode(requireNotNull(repo.loadRoomCalculation(room,PanelCodec.KIND)))}
            assertEquals(96_000L,saved.spec.coverage)
            assertEquals(2_700_000L,saved.spec.stockLength)
            assertEquals(listOf(0),saved.surfaces)
        }finally{
            runBlocking{settings.catalogSnapshot().filter{it.name==name}.forEach{settings.deleteMaterial(it.id)}}
            runBlocking{repo.delete(project)}
            db.close()
        }
    }
}
