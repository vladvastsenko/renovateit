package fi.vladi.renovateit

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayPremiumPolicyTest {
    @Test fun onlyMonthlyBasePlanIsOffered(){
        assertEquals(true,isRenovateMonthlyBasePlan("monthly",null))
        assertEquals(true,isRenovateMonthlyBasePlan("monthly",""))
        assertEquals(false,isRenovateMonthlyBasePlan("monthly","intro"))
        assertEquals(false,isRenovateMonthlyBasePlan("annual",null))
    }
    private val paid=PlayReceipt(listOf(RENOVATE_PREMIUM_PRODUCT),ReceiptState.PURCHASED,false,true,"owned")
    @Test fun noReceiptOrAnotherProductIsFree(){
        assertEquals(PlayPremiumDecision.Free,decidePlayPremium(emptyList()))
        assertEquals(PlayPremiumDecision.Free,decidePlayPremium(listOf(paid.copy(products=listOf("another_product")))))
    }
    @Test fun pendingNeverGrantsOrAcknowledges(){
        assertEquals(PlayPremiumDecision.Pending,decidePlayPremium(listOf(paid.copy(state=ReceiptState.PENDING,acknowledged=false))))
    }
    @Test fun aSuspendedSubscriptionNeverGrants(){
        assertEquals(PlayPremiumDecision.Free,decidePlayPremium(listOf(paid.copy(suspended=true))))
    }
    @Test fun paidReceiptRequiresAcknowledgment(){
        assertEquals(PlayPremiumDecision.Acknowledge("owned"),decidePlayPremium(listOf(paid.copy(acknowledged=false))))
        assertEquals(PlayPremiumDecision.Active,decidePlayPremium(listOf(paid)))
    }
    @Test fun noTokenNeverGrantsAndOwnedTakesPrecedenceOverPending(){
        assertEquals(PlayPremiumDecision.Free,decidePlayPremium(listOf(paid.copy(token=""))))
        assertEquals(PlayPremiumDecision.Active,decidePlayPremium(listOf(paid.copy(state=ReceiptState.PENDING),paid)))
    }
}
