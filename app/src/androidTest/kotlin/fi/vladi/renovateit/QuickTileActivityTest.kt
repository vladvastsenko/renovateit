package fi.vladi.renovateit

import android.content.ComponentName
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import com.journeyapps.barcodescanner.CaptureActivity
import org.junit.Assert.assertEquals
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.vladi.renovateit.settings.UnitSystem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class QuickTileActivityTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Suppress("DEPRECATION")
    @Test fun mergedManifestDoesNotLockScannerOrientation() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val scanner = ctx.packageManager.getActivityInfo(ComponentName(ctx, CaptureActivity::class.java), 0)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, scanner.screenOrientation)
    }

    @Test fun quickTilesOpenInRussianAndSurviveActivityRecreation() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val app = ctx.applicationContext as RenovateApplication
        val previous = runBlocking {
            val current = app.settings.settings.first()
            app.settings.chooseLanguage("ru")
            app.settings.setUnits(UnitSystem.METRIC)
            current
        }
        try {
            val ru = ctx.createConfigurationContext(Configuration(ctx.resources.configuration).apply {
                setLocale(Locale.forLanguageTag("ru"))
            })
            fun click(id: Int) = compose.onNodeWithText(ru.getString(id)).performScrollTo().performClick()
            fun await(id: Int) = compose.waitUntil(20_000) {
                compose.onAllNodesWithText(ru.getString(id)).fetchSemanticsNodes().isNotEmpty()
            }
            ActivityScenario.launch(MainActivity::class.java).use { activity ->
                compose.waitUntil(20_000) {
                    compose.onAllNodesWithTag("guideContinue").fetchSemanticsNodes().isNotEmpty() ||
                        compose.onAllNodesWithText(ru.getString(R.string.repair_advanced)).fetchSemanticsNodes().isNotEmpty()
                }
                if (compose.onAllNodesWithTag("guideContinue").fetchSemanticsNodes().isNotEmpty()) {
                    compose.onNodeWithTag("guideContinue").performClick()
                }
                await(R.string.repair_advanced)
                click(R.string.repair_advanced)
                val quick = compose.onNode(hasText(ru.getString(R.string.quick)) and hasClickAction())
                quick.performClick()
                compose.onNode(hasText(ru.getString(R.string.tiles)) and hasClickAction()).performClick()
                compose.waitUntil(20_000) { compose.onAllNodesWithTag("tileWidth").fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithTag("tileWidth").performScrollTo().performTextInput("420")
                compose.onNodeWithTag("tileWidth").assertTextContains("420")
                activity.recreate()
                compose.waitUntil(20_000) { compose.onAllNodesWithTag("tileWidth").fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithTag("tileWidth").assertTextContains("420")
            }
        } finally {
            runBlocking { app.settings.restore(previous) }
        }
    }
}
