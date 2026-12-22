package fi.vladi.renovateit

import android.app.Activity
import android.os.SystemClock
import androidx.compose.runtime.*
import com.android.billingclient.api.*

internal enum class PurchaseStage { UNAVAILABLE, FREE, PENDING, CHECKING, ACTIVE, ERROR }

/** Google Play is the sole source of Premium entitlement. No separate account or backend. */
internal class PremiumCheckout(private val activity:Activity,private val onActive:(Boolean)->Unit) {
    var stage by mutableStateOf(PurchaseStage.UNAVAILABLE);private set
    var price by mutableStateOf("");private set
    var busy by mutableStateOf(false);private set
    var offerLoading by mutableStateOf(false);private set
    var offerDiagnostic by mutableStateOf("PBL:—");private set
    var restoreReported by mutableStateOf(false);private set
    private var offerGeneration=0L
    private var offerRequestAt=0L
    // Avoid showing ads for a few seconds while restoring an existing purchase on startup.
    var adsBlocked by mutableStateOf(BuildConfig.PREMIUM_CHECKOUT_ENABLED);private set
    private var billing:BillingClient?=null
    private var product:ProductDetails?=null
    private var offer:ProductDetails.SubscriptionOfferDetails?=null
    private var closed=false
    private var connecting=false
    private var purchaseUi=false
    private var generation=0L
    private var requestAt=0L
    private var lastAttempt=0L
    private var paidUntil=0L
    private val adStartupUntil=SystemClock.elapsedRealtime()+10_000L

    private fun dispatch(block:()->Unit){activity.runOnUiThread{if(!closed)block()}}
    private fun setPaid(active:Boolean) {
        paidUntil=if(active)SystemClock.elapsedRealtime()+10*60_000L else 0
        onActive(active)
    }
    private fun failed(){busy=false;purchaseUi=false;adsBlocked=false;stage=PurchaseStage.ERROR}
    fun open(){
        if(!BuildConfig.PREMIUM_CHECKOUT_ENABLED||closed||billing!=null)return
        lastAttempt=SystemClock.elapsedRealtime()
        val client=try { BillingClient.newBuilder(activity.applicationContext).setListener{result,_->
            dispatch {
                purchaseUi=false
                when(result.responseCode){
                    BillingClient.BillingResponseCode.OK,BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED,
                    BillingClient.BillingResponseCode.USER_CANCELED->refresh()
                    else->failed()
                }
            }
        }.enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .enableAutoServiceReconnection().build() } catch (_:Exception) { failed();return }
        billing=client
        connect(client)
    }
    private fun connect(client:BillingClient) {
        if(connecting||closed)return
        connecting=true;busy=true;stage=PurchaseStage.CHECKING
        requestAt=SystemClock.elapsedRealtime();lastAttempt=requestAt
        val call=++generation
        client.startConnection(object:BillingClientStateListener{
            override fun onBillingSetupFinished(result:BillingResult){dispatch {
                if(call!=generation)return@dispatch
                connecting=false;busy=false
                if(result.responseCode==BillingClient.BillingResponseCode.OK)refresh()else failed()
            }}
            override fun onBillingServiceDisconnected(){dispatch {
                if(connecting && call==generation){connecting=false;failed()}
            }}
        })
    }
    private fun loadOffer(client:BillingClient){
        if(offerLoading)return
        val call=++offerGeneration
        offerLoading=true;offerRequestAt=SystemClock.elapsedRealtime()
        product=null;offer=null;price=""
        val q=QueryProductDetailsParams.Product.newBuilder().setProductId(RENOVATE_PREMIUM_PRODUCT)
            .setProductType(BillingClient.ProductType.SUBS).build()
        client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(listOf(q)).build()){result,response->
            dispatch {
                if(client!==billing||call!=offerGeneration)return@dispatch
                offerLoading=false
                if(result.responseCode==BillingClient.BillingResponseCode.OK){
                    product=response.productDetailsList.firstOrNull{it.productId==RENOVATE_PREMIUM_PRODUCT}
                    offer=product?.subscriptionOfferDetails?.firstOrNull{isRenovateMonthlyBasePlan(it.basePlanId,it.offerId)}
                    price=offer?.pricingPhases?.pricingPhaseList?.lastOrNull()?.formattedPrice.orEmpty()
                    // Only numeric service codes and non-sensitive result categories: no account, token or receipt data.
                    val unfetched=response.unfetchedProductList.firstOrNull{it.productId==RENOVATE_PREMIUM_PRODUCT}
                    offerDiagnostic=when{
                        price.isNotBlank()->"PBL:0"
                        unfetched!=null->"PBL:0/${unfetched.statusCode}"
                        product==null->"PBL:0/EMPTY"
                        offer==null->"PBL:0/PLAN"
                        else->"PBL:0/PRICE"
                    }
                }else{offerDiagnostic="PBL:${result.responseCode}"}
            }
        }
    }
    fun retryOffer(){refresh(forceOffer=true)}
    fun restore(){restoreReported=true;refresh(forceOffer=true)}
    fun buy(){
        val client=billing?:return;val d=product?:return;val o=offer?:return
        if(closed||busy||purchaseUi||stage!=PurchaseStage.FREE||!client.isReady)return
        val params=BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).setOfferToken(o.offerToken).build()
        purchaseUi=true;busy=true;requestAt=SystemClock.elapsedRealtime();++generation
        when(client.launchBillingFlow(activity,BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(params)).build()).responseCode){
            BillingClient.BillingResponseCode.OK->Unit
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED->{purchaseUi=false;refresh()}
            else->failed()
        }
    }
    fun refresh(forceOffer:Boolean=false){
        if(closed||!BuildConfig.PREMIUM_CHECKOUT_ENABLED||purchaseUi)return
        val client=billing?:run{open();return}
        if(!client.isReady){connect(client);return}
        val call=++generation;busy=true;stage=PurchaseStage.CHECKING
        requestAt=SystemClock.elapsedRealtime();lastAttempt=requestAt
        if(forceOffer||price.isEmpty())loadOffer(client)
        val q=QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).includeSuspendedSubscriptions(true).build()
        client.queryPurchasesAsync(q){result,items->dispatch {
            if(call!=generation)return@dispatch
            if(result.responseCode!=BillingClient.BillingResponseCode.OK){failed();return@dispatch}
            val receipts=items.map{p->PlayReceipt(p.products,when(p.purchaseState){
                Purchase.PurchaseState.PURCHASED->ReceiptState.PURCHASED
                Purchase.PurchaseState.PENDING->ReceiptState.PENDING
                else->ReceiptState.OTHER
            },p.isSuspended,p.isAcknowledged,p.purchaseToken)}
            when(val decision=decidePlayPremium(receipts)){
                PlayPremiumDecision.Active->finish(PurchaseStage.ACTIVE,true)
                PlayPremiumDecision.Free->finish(PurchaseStage.FREE,false)
                PlayPremiumDecision.Pending->finish(PurchaseStage.PENDING,false)
                is PlayPremiumDecision.Acknowledge->{
                    // A distinct unacknowledged purchase does not extend an old entitlement.
                    setPaid(false)
                    val params=AcknowledgePurchaseParams.newBuilder().setPurchaseToken(decision.token).build()
                    client.acknowledgePurchase(params){ack->dispatch acknowledged@{
                        if(call!=generation)return@acknowledged
                        if(ack.responseCode==BillingClient.BillingResponseCode.OK)finish(PurchaseStage.ACTIVE,true)else failed()
                    }}
                }
            }
        }}
    }
    private fun finish(result:PurchaseStage,active:Boolean){setPaid(active);stage=result;busy=false;adsBlocked=false}
    fun tick(){
        if(!BuildConfig.PREMIUM_CHECKOUT_ENABLED||closed)return
        val now=SystemClock.elapsedRealtime()
        if(now>=adStartupUntil)adsBlocked=false
        if(paidUntil!=0L&&now>=paidUntil){setPaid(false);stage=PurchaseStage.ERROR}
        val timeout=if(purchaseUi)5*60_000L else 20_000L
        if(busy&&now-requestAt>=timeout){
            ++generation
            if(connecting){connecting=false;billing?.endConnection();billing=null;++offerGeneration;offerLoading=false}
            failed()
        }
        if(offerLoading&&now-offerRequestAt>=20_000L){
            ++offerGeneration;offerLoading=false;offerDiagnostic="PBL:TIMEOUT"
        }
        if(!busy&&!purchaseUi&&now-lastAttempt>=120_000L)refresh()
    }
    fun close(){closed=true;generation++;offerGeneration++;billing?.endConnection();billing=null}
}
