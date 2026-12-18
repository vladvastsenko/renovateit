package fi.vladi.renovateit

import android.content.Context
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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

    @Test fun activeTrialRetainsTheSameAdFreeEntitlementAsPaid(){
        val prefs=app.getSharedPreferences("renovateit_installation_trial",Context.MODE_PRIVATE)
        assertTrue(prefs.edit().clear().commit())
        val host=instrumentation.startActivitySync(Intent(app,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            instrumentation.runOnMainSync{
                val controller=Monetization(host)
                try {
                    assertFalse(controller.premium)
                    assertFalse(app.adFree)
                    // The launcher scenario separately verifies validated-network start and the real button.
                    assertTrue(app.installationTrial.start(online=true))
                    controller.tick(fi.vladi.renovateit.ads.Placement.HOME,"HOME",false,true)
                    assertTrue(controller.premium)
                    assertTrue(controller.trialStatus.active)
                    assertTrue(app.adFree)
                    assertFalse(controller.bannerAllowed)
                    assertFalse(controller.paidOrDeveloperPremium)
                }finally{controller.close()}
            }
        }finally{instrumentation.runOnMainSync{host.finish()}}
    }
}
