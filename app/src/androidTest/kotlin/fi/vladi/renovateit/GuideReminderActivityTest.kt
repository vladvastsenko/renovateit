package fi.vladi.renovateit

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.content.res.Configuration
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class GuideReminderActivityTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun startReminderAndSettingsUseTheSameLocalizedGuide() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as RenovateApplication
        val originalSettings = runBlocking {
            app.settings.settings.first().also { app.settings.chooseLanguage("ru") }
        }
        val destination = AtomicReference<String?>(null)
        val monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                if (intent.action != Intent.ACTION_VIEW || intent.data?.host != "vladi.fi") return null
                destination.set(intent.dataString)
                return Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
            }
        }
        instrumentation.addMonitor(monitor)
        try {
            val resources = app.createConfigurationContext(Configuration(app.resources.configuration).apply {
                setLocale(Locale.forLanguageTag("ru"))
            }).resources
            fun waitForTag(tag: String) = compose.waitUntil(20_000) {
                compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
            }
            fun sibling(id: Int) = compose.onNode(hasText(resources.getString(id)) and hasClickAction())
            fun clickWhenVisible(id: Int) {
                compose.waitUntil(20_000) {
                    compose.onAllNodes(hasText(resources.getString(id)) and hasClickAction())
                        .fetchSemanticsNodes().isNotEmpty()
                }
                sibling(id).performScrollTo().performClick()
            }
            fun checkLink() {
                destination.set(null)
                compose.onNodeWithTag("fullGuideLink").performClick()
                compose.waitUntil(5_000) { destination.get() != null }
                assertEquals("https://vladi.fi/renovateit/manual/?lang=ru", destination.get())
            }
            ActivityScenario.launch(MainActivity::class.java).use { activity ->
                waitForTag("guideContinue")
                compose.onNodeWithText(resources.getString(R.string.guide_reminder_title)).assertIsDisplayed()
                checkLink()
                compose.onNodeWithTag("guideContinue").performClick()
                activity.recreate()
                clickWhenVisible(R.string.repair_advanced)
                compose.onNodeWithTag("guideContinue").assertDoesNotExist()
                waitForTag("toolMenu")
                compose.onNodeWithTag("toolMenu").performScrollToNode(hasTestTag("toolMenu_SETTINGS"))
                compose.onNodeWithTag("toolMenu_SETTINGS").performClick()
                waitForTag("settingsList")
                destination.set(null)
                compose.onNodeWithTag("settingsList").performScrollToNode(hasTestTag("settingsBrandWebsite"))
                val brand = compose.onNodeWithTag("settingsBrandWebsite")
                brand.assertIsDisplayed().assertTextContains("VLADI Mobile Tools & Vision · vladi.fi")
                assertEquals(null, destination.get())
                brand.performClick()
                compose.waitUntil(5_000) { destination.get() != null }
                assertEquals("https://vladi.fi/", destination.get())
                compose.onNodeWithTag("settingsList").performScrollToNode(hasText(resources.getString(R.string.guide_read)))
                sibling(R.string.guide_read).performClick()
                waitForTag("fullGuideLink")
                checkLink()
            }
            ActivityScenario.launch(MainActivity::class.java).use {
                waitForTag("guideContinue")
                compose.onNodeWithTag("guideDontShowAgain").performClick()
                compose.onNodeWithTag("guideContinue").performClick()
                compose.waitUntil(10_000) { runBlocking { app.settings.settings.first().guideDismissed } }
            }
            ActivityScenario.launch(MainActivity::class.java).use {
                clickWhenVisible(R.string.repair_advanced)
                compose.onNodeWithTag("guideContinue").assertDoesNotExist()
            }
        } finally {
            instrumentation.removeMonitor(monitor)
            runBlocking { app.settings.restore(originalSettings) }
        }
    }
}
