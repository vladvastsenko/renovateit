package fi.vladi.renovateit

internal const val RENOVATE_PREMIUM_PRODUCT="renovateit_premium"
internal const val RENOVATE_PREMIUM_PLAN="monthly"

/** Never select an introductory offer or an unrelated plan. Some clients represent the base
 * plan offer ID as an empty string, as well as null. */
internal fun isRenovateMonthlyBasePlan(basePlanId:String,offerId:String?):Boolean=
    basePlanId==RENOVATE_PREMIUM_PLAN&&offerId.isNullOrEmpty()

internal enum class ReceiptState { OTHER, PENDING, PURCHASED }
internal data class PlayReceipt(val products:List<String>,val state:ReceiptState,
    val suspended:Boolean,val acknowledged:Boolean,val token:String)
internal sealed interface PlayPremiumDecision {
    data object Free:PlayPremiumDecision
    data object Pending:PlayPremiumDecision
    data object Active:PlayPremiumDecision
    data class Acknowledge(val token:String):PlayPremiumDecision
}

/** Only an owned, paid, unsuspended receipt for the configured product can grant access. */
internal fun decidePlayPremium(receipts:List<PlayReceipt>):PlayPremiumDecision {
    val eligible=receipts.filter{RENOVATE_PREMIUM_PRODUCT in it.products}
    val paid=eligible.filter{it.state==ReceiptState.PURCHASED&&!it.suspended&&it.token.isNotBlank()}
    return when {
        paid.any{it.acknowledged}->PlayPremiumDecision.Active
        paid.isNotEmpty()->PlayPremiumDecision.Acknowledge(paid.first().token)
        eligible.any{it.state==ReceiptState.PENDING&&!it.suspended}->PlayPremiumDecision.Pending
        else->PlayPremiumDecision.Free
    }
}
