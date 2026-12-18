package fi.vladi.renovateit

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RenovateTrialAndroidTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val app=instrumentation.targetContext.applicationContext as RenovateApplication

    @Test fun localTrialPersistsAndCannotBeRestartedAfterClockRollback(){
        val key="renovate_trial_instrumentation_fixture"
        val prefs=app.getSharedPreferences(key,Context.MODE_PRIVATE)
        assertTrue(prefs.edit().clear().commit())
        val initial=TrialClock(1_800_000_000_000L,10_000L,13)
        var now=initial
        try {
            fun reopen()=RenovateTrial(app,{now},key)
            assertFalse(reopen().start(online=false))
            assertTrue(reopen().start(online=true))
            now=initial.copy(wall=initial.wall-100,elapsed=initial.elapsed+TRIAL_DAY_MS)
            assertEquals(6,reopen().refresh().days)
            assertFalse(reopen().start(online=true))
            now=initial.copy(wall=initial.wall,elapsed=initial.elapsed+RENOVATE_TRIAL_DURATION_MS)
            assertEquals(RenovateTrialStatus(started=true),reopen().refresh())
            now=initial.copy(boot=14)
            assertEquals(RenovateTrialStatus(started=true),reopen().refresh())
            assertFalse(reopen().start(online=true))
        }finally{prefs.edit().clear().commit()}
    }

    private fun find(label:String,waitMs:Long=18_000L): AccessibilityNodeInfo {
        val deadline=SystemClock.elapsedRealtime()+waitMs
        while(SystemClock.elapsedRealtime()<deadline){
            val node=instrumentation.uiAutomation.rootInActiveWindow
                ?.findAccessibilityNodeInfosByText(label).orEmpty().firstOrNull {
                    it.isVisibleToUser && (it.text?.toString()==label || it.contentDescription?.toString()==label)
                }
            if(node!=null)return node
            SystemClock.sleep(120)
        }
        error("No visible control: "+label)
    }

    private fun click(label:String){
        var node:AccessibilityNodeInfo?=find(label)
        while(node!=null){
            if(node.isClickable){assertTrue("Disabled "+label,node.isEnabled);assertTrue(node.performAction(AccessibilityNodeInfo.ACTION_CLICK));return}
            node=node.parent
        }
        error("No clickable control: "+label)
    }

    @Test fun actualPremiumButtonStartsTrialWithoutPlayCheckoutAndSuppressesAds(){
        assertFalse(BuildConfig.PREMIUM_CHECKOUT_ENABLED)
        assertFalse(BuildConfig.DEVELOPER_TEST)
        runBlocking{app.settings.chooseLanguage("en")}
        val host=instrumentation.startActivitySync(Intent(app,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            find("What are we renovating today?")
            click("All features are free. Premium removes advertising.")
            find("RenovateIt Premium")
            assertFalse(app.adFree)
            val button="Start 7-day Premium trial"
            val deadline=SystemClock.elapsedRealtime()+15_000L
            while(!find(button).isEnabled && SystemClock.elapsedRealtime()<deadline) SystemClock.sleep(200)
            click(button)
            find("Premium trial: days left 7")
            assertTrue(app.adFree)
            assertTrue(app.installationTrial.refresh().active)
        }finally{instrumentation.runOnMainSync{host.finish()}}
    }
}
