package fi.vladi.renovateit

import org.junit.Assert.*
import org.junit.Test

class RenovateTrialPolicyTest {
    private val t=1_800_000_000_000L
    private val row=RenovateTrialRecord(t,t,3000,71)
    @Test fun sevenDaysExpireAtExactBoundaryEvenAfterWallRollback(){
        assertEquals(RENOVATE_TRIAL_DURATION_MS-1,row.age(TrialClock(t-500,3000+RENOVATE_TRIAL_DURATION_MS-1,71)))
        assertEquals(RENOVATE_TRIAL_DURATION_MS,row.age(TrialClock(t-500,3000+RENOVATE_TRIAL_DURATION_MS,71)))
    }
    @Test fun checkpointAndBootProtectRemainingTime(){
        val saved=row.copy(checkpoint=t+2*TRIAL_DAY_MS,elapsed=4000)
        assertEquals(2*TRIAL_DAY_MS+1000,saved.age(TrialClock(t-1,5000,71)))
        assertEquals(RENOVATE_TRIAL_DURATION_MS,saved.age(TrialClock(t,5,72)))
        assertEquals(3*TRIAL_DAY_MS,saved.age(TrialClock(t+3*TRIAL_DAY_MS,5,72)))
        assertEquals(RENOVATE_TRIAL_DURATION_MS,saved.copy(expired=true).age(TrialClock(t+3*TRIAL_DAY_MS,5,72)))
    }
    @Test fun trialCannotOverridePaidOrDeveloperEntitlement(){
        val expired=RenovateTrialStatus(started=true)
        assertTrue(renovatePremiumAccess(true,false,expired))
        assertTrue(renovatePremiumAccess(false,true,expired))
        assertFalse(renovatePremiumAccess(false,false,expired))
        assertTrue(renovatePremiumAccess(false,false,RenovateTrialStatus(true,7)))
    }
}
