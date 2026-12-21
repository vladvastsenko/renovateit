package fi.vladi.renovateit

import android.content.res.Configuration
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.renovateit.database.ProjectDatabase
import fi.vladi.renovateit.database.ProjectRepository
import fi.vladi.renovateit.geometry.*
import fi.vladi.renovateit.settings.UnitSystem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class QuickPanelActivityTest {
    @get:Rule val compose=createEmptyComposeRule()

    @Test fun panelQuickEstimateAndProjectWallAssignment() {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val app=ctx.applicationContext as RenovateApplication
        val ru=ctx.createConfigurationContext(Configuration(ctx.resources.configuration).apply{
            setLocale(Locale.forLanguageTag("ru"))
        })
        val original=runBlocking {
            app.settings.settings.first().also{
                app.settings.chooseLanguage("ru")
                app.settings.setUnits(UnitSystem.METRIC)
            }
        }
        val db=ProjectDatabase.open(ctx)
        val repo=ProjectRepository(db.projects())
        val (project,room)=runBlocking{repo.createWithPlan("Panel QA project","Panel QA room",
            RoomPlan.rectangle(3_000_000,4_000_000,2_400_000),RoomKind.BATHROOM)}
        fun waitTag(tag:String)=compose.waitUntil(20_000){compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()}
        fun visible(label:String)=compose.onNode(hasText(label) and hasClickAction())
        fun click(label:String) {
            compose.waitUntil(20_000){compose.onAllNodes(hasText(label) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()}
            visible(label).performScrollTo().performClick()
        }
        fun start() {
            compose.waitUntil(20_000){
                compose.onAllNodesWithTag("guideContinue").fetchSemanticsNodes().isNotEmpty() ||
                    compose.onAllNodesWithText(ru.getString(R.string.repair_advanced)).fetchSemanticsNodes().isNotEmpty()
            }
            if(compose.onAllNodesWithTag("guideContinue").fetchSemanticsNodes().isNotEmpty())
                compose.onNodeWithTag("guideContinue").performClick()
        }
        try {
            ActivityScenario.launch(MainActivity::class.java).use { activity ->
                start()
                click(ru.getString(R.string.repair_advanced))
                waitTag("toolMenu_QUICK")
                compose.onNodeWithTag("toolMenu_LAYOUTS").assertDoesNotExist()
                compose.onNodeWithTag("toolMenu_CALCULATORS").assertDoesNotExist()
                compose.onNodeWithTag("toolMenu_QUICK").performClick()
                compose.onNodeWithTag("toolMenu").performScrollToIndex(3)
                compose.onNodeWithTag("toolMenu_PANELING").assertTextContains("Стеновые панели/вагонка").performClick()
                waitTag("quickPanelWallWidth")
                compose.onNodeWithTag("quickPanelWallWidth").performScrollTo().performTextReplacement("300")
                compose.onNodeWithTag("quickPanelWallHeight").performScrollTo().performTextReplacement("240")
                waitTag("quickPanelPurchase")
                compose.onNodeWithTag("quickPanelArea").assertTextContains(ru.getString(R.string.panel_net_area)+": 7,2 m²")
                // 36 vertical boards at 85 mm coverage; 10% reserve rounds up to 40.
                compose.onNodeWithTag("quickPanelPurchase").assertTextContains(
                    ru.getString(R.string.panel_purchase)+": 40")
                activity.recreate()
                waitTag("quickPanelPurchase")
                compose.onNodeWithTag("quickPanelPurchase").assertTextContains(
                    ru.getString(R.string.panel_purchase)+": 40")
            }
            ActivityScenario.launch(MainActivity::class.java).use {
                start()
                click(ru.getString(R.string.projects))
                click("Panel QA project")
                click("Panel QA room")
                click(ru.getString(R.string.tile_wall,2))
                waitTag("roomFinishPaneling")
                compose.onNodeWithTag("roomFinishPaneling").performScrollTo().performClick()
                waitTag("panelChooseCatalog")
                val save=visible(ru.getString(R.string.save))
                compose.waitUntil(20_000){compose.onAllNodes(hasText(ru.getString(R.string.save)) and isEnabled()).fetchSemanticsNodes().isNotEmpty()}
                save.performClick()
                compose.waitUntil(20_000){runBlocking{repo.loadRoomCalculation(room,PanelCodec.KIND)!=null}}
                assertEquals(listOf(1),runBlocking{PanelCodec.decode(requireNotNull(repo.loadRoomCalculation(room,PanelCodec.KIND))).surfaces})
            }
        } finally {
            runBlocking { repo.delete(project);app.settings.restore(original) }
            db.close()
        }
    }
}
