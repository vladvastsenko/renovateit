package fi.vladi.renovateit

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.*
import com.android.billingclient.api.*
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.functions.FirebaseFunctions
import java.security.SecureRandom
import java.security.MessageDigest
import android.os.SystemClock

private const val PRODUCT="renovateit_premium"
private const val PLAN="monthly"
internal enum class PurchaseStage { UNAVAILABLE, FREE, PENDING, REGISTER, CHECKING, ACTIVE, ERROR }
private fun sha(value:String)=MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(it.toInt() and 255)}

/** No Firebase user is created on startup, for Free, or when checkout is pending.
 * Only the backend can grant an entitlement or create a new paid account. */
internal class PremiumCheckout(private val activity:Activity,private val onActive:(Boolean)->Unit){
    var stage by mutableStateOf(PurchaseStage.UNAVAILABLE);private set
    var price by mutableStateOf("");private set
    var account by mutableStateOf("");private set
    var emailVerified by mutableStateOf(false);private set
    // Ads remain suppressed while checking a paid purchase or registration. No gold crown until verified account entitlement.
    var adsBlocked by mutableStateOf(BuildConfig.PREMIUM_CHECKOUT_ENABLED);private set
    var busy by mutableStateOf(false);private set
    private var firebase:FirebaseApp?=null
    private var auth:FirebaseAuth?=null
    private var functions:FirebaseFunctions?=null
    private var billing:BillingClient?=null
    private var product:ProductDetails?=null
    private var offer:ProductDetails.SubscriptionOfferDetails?=null
    private var purchase:Purchase?=null
    private var permit:String?=null
    private var deadline=0L
    private var lastRefresh=0L
    private var reconnecting=false
    private var generation=0
    private var closed=false
    private val session by lazy{
        val prefs=activity.getSharedPreferences("renovate_paid_registration",Context.MODE_PRIVATE)
        prefs.getString("session",null)?.takeIf{it.matches(Regex("[a-f0-9]{64}"))}?:ByteArray(32).also{SecureRandom().nextBytes(it)}.joinToString(""){"%02x".format(it.toInt() and 255)}.also{check(prefs.edit().putString("session",it).commit())}
    }
    private fun setActive(active:Boolean){if(!active)deadline=0L;onActive(active)}
    private fun error(){busy=false;stage=PurchaseStage.ERROR}
    private fun call(name:String,data:Map<String,Any>,done:(Map<*,*>?)->Unit){
        val f=functions?:run{done(null);return}
        f.getHttpsCallable(name).call(data).addOnCompleteListener{task->
            if(!closed)done(if(task.isSuccessful)task.result.data as? Map<*,*> else null)
        }
    }
    fun open(){
        if(!BuildConfig.PREMIUM_CHECKOUT_ENABLED||closed||billing!=null)return
        try{
            val app=FirebaseApp.getApps(activity).firstOrNull{it.name=="renovateit-premium"}?:FirebaseApp.initializeApp(activity,FirebaseOptions.Builder().setApplicationId(BuildConfig.FIREBASE_APP_ID).setProjectId(BuildConfig.FIREBASE_PROJECT).setApiKey(BuildConfig.FIREBASE_API_KEY).build(),"renovateit-premium")
            firebase=app
            FirebaseAppCheck.getInstance(app).installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
            auth=FirebaseAuth.getInstance(app);functions=FirebaseFunctions.getInstance(app,"europe-west1")
            syncAccount()
            val client=BillingClient.newBuilder(activity.applicationContext).setListener{result,_->
                if(result.responseCode==BillingClient.BillingResponseCode.OK)refresh()else if(result.responseCode!=BillingClient.BillingResponseCode.USER_CANCELED)error()
            }.enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()).enableAutoServiceReconnection().build()
            billing=client;stage=PurchaseStage.CHECKING
            client.startConnection(object:BillingClientStateListener{
                override fun onBillingSetupFinished(result:BillingResult){
                    if(closed)return
                    if(result.responseCode!=BillingClient.BillingResponseCode.OK){error();return}
                    loadOffer();refresh()
                }
                override fun onBillingServiceDisconnected(){if(!closed)stage=PurchaseStage.ERROR}
            })
        }catch(_:Exception){error()}
    }
    private fun syncAccount(){val user=auth?.currentUser;account=user?.email.orEmpty();emailVerified=user?.isEmailVerified==true}
    private fun loadOffer(){
        val client=billing?:return
        val query=QueryProductDetailsParams.Product.newBuilder().setProductId(PRODUCT).setProductType(BillingClient.ProductType.SUBS).build()
        client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(listOf(query)).build()){result,response->
            if(!closed&&result.responseCode==BillingClient.BillingResponseCode.OK){
                product=response.productDetailsList.firstOrNull{it.productId==PRODUCT}
                offer=product?.subscriptionOfferDetails?.firstOrNull{it.basePlanId==PLAN&&it.offerId==null}
                price=offer?.pricingPhases?.pricingPhaseList?.lastOrNull()?.formattedPrice.orEmpty()
            }
        }
    }
    fun buy(){
        val client=billing?:return;val d=product?:return;val o=offer?:return
        if(closed||busy||stage!=PurchaseStage.FREE)return
        val param=BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).setOfferToken(o.offerToken).build()
        if(client.launchBillingFlow(activity,BillingFlowParams.newBuilder().setObfuscatedAccountId(sha(session)).setProductDetailsParamsList(listOf(param)).build()).responseCode!=BillingClient.BillingResponseCode.OK)error()
    }
    fun refresh(){
        val client=billing?:return
        if(closed)return
        if(!client.isReady){
            if(reconnecting)return
            reconnecting=true;busy=true;stage=PurchaseStage.CHECKING
            client.startConnection(object:BillingClientStateListener{
                override fun onBillingSetupFinished(result:BillingResult){reconnecting=false;if(closed)return;if(result.responseCode==BillingClient.BillingResponseCode.OK){loadOffer();refresh()}else error()}
                override fun onBillingServiceDisconnected(){reconnecting=false;if(!closed)error()}
            });return
        }
        val token=++generation;busy=true;lastRefresh=SystemClock.elapsedRealtime();stage=PurchaseStage.CHECKING;permit=null
        client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).includeSuspendedSubscriptions(true).build()){result,items->
            if(closed||token!=generation)return@queryPurchasesAsync
            if(result.responseCode!=BillingClient.BillingResponseCode.OK){error();return@queryPurchasesAsync}
            val eligible=items.filter{PRODUCT in it.products}
            val paid=eligible.filter{it.purchaseState==Purchase.PurchaseState.PURCHASED&&!it.isSuspended}
            val user=auth?.currentUser
            adsBlocked=paid.isNotEmpty()
            purchase=if(user!=null)paid.singleOrNull() else paid.firstOrNull{it.accountIdentifiers?.obfuscatedAccountId==sha(session)}?:paid.singleOrNull()
            val p=purchase
            if(p==null){setActive(false);busy=false;stage=when{eligible.any{it.purchaseState==Purchase.PurchaseState.PENDING}->PurchaseStage.PENDING;paid.isNotEmpty()->PurchaseStage.ERROR;eligible.any{it.isSuspended}->PurchaseStage.ERROR;else->PurchaseStage.FREE};return@queryPurchasesAsync}
            if(user!=null){
                user.reload().addOnCompleteListener{reload->
                    if(closed||token!=generation)return@addOnCompleteListener
                    syncAccount()
                    if(!reload.isSuccessful){error();return@addOnCompleteListener}
                    if(!emailVerified){setActive(false);busy=false;stage=PurchaseStage.REGISTER;return@addOnCompleteListener}
                    user.getIdToken(true).addOnCompleteListener{fresh->
                        if(closed||token!=generation)return@addOnCompleteListener
                        if(!fresh.isSuccessful){error();return@addOnCompleteListener}
                        call("verifyPremium",mapOf("purchaseToken" to p.purchaseToken)){data->
                            if(closed||token!=generation)return@call
                            val remaining=(data?.get("expiresAt") as? Number)?.toLong()?.minus(System.currentTimeMillis())?:0
                            val active=data?.get("eligible")==true&&data["uid"]==user.uid&&auth?.currentUser?.uid==user.uid&&remaining>0
                            if(active){deadline=SystemClock.elapsedRealtime()+remaining.coerceAtMost(300_000);setActive(true);stage=PurchaseStage.ACTIVE;busy=false}
                            else if(p.accountIdentifiers?.obfuscatedAccountId==sha(session)){
                                call("attachPremiumPurchase",mapOf("purchaseToken" to p.purchaseToken,"session" to session)){attached->
                                    if(closed||token!=generation)return@call
                                    val duration=(attached?.get("expiresAt") as? Number)?.toLong()?.minus(System.currentTimeMillis())?:0
                                    if(attached?.get("attached")==true&&duration>0&&auth?.currentUser?.uid==user.uid){deadline=SystemClock.elapsedRealtime()+duration.coerceAtMost(300_000);setActive(true);stage=PurchaseStage.ACTIVE;busy=false}else{setActive(false);error()}
                                }
                            }else{setActive(false);error()}
                        }
                    }
                }
            }else{
                call(if(p.accountIdentifiers?.obfuscatedAccountId==sha(session))"preparePremiumRegistration" else "recoverPremiumRegistration",mapOf("purchaseToken" to p.purchaseToken,"session" to session)){data->
                    if(closed||token!=generation)return@call
                    permit=(data?.get("permit") as? String)?.takeIf{it.matches(Regex("[a-f0-9]{64}"))}
                    busy=false;stage=if(permit!=null)PurchaseStage.REGISTER else PurchaseStage.ERROR
                }
            }
        }
    }
    fun tick(){
        if(deadline>0&&SystemClock.elapsedRealtime()>=deadline){setActive(false);stage=PurchaseStage.CHECKING}
        if(!closed&&billing?.isReady==true&&!busy&&SystemClock.elapsedRealtime()-lastRefresh>=240_000)refresh()
    }
    fun registerEmail(address:String,password:String){
        val p=purchase?:return;val code=permit?:return
        if(busy||stage!=PurchaseStage.REGISTER||auth?.currentUser!=null||password.length !in 8..128||address.isBlank())return
        busy=true
        call("completePremiumEmailRegistration",mapOf("purchaseToken" to p.purchaseToken,"session" to session,"permit" to code,"email" to address.trim(),"password" to password)){data->
            busy=false;if(data?.get("created")==true)signInEmail(address,password,true)else error()
        }
    }
    fun signInEmail(address:String,password:String,sendVerification:Boolean=false){
        val a=auth?:return;if(busy||address.isBlank()||password.isBlank())return
        busy=true
        a.signInWithEmailAndPassword(address.trim(),password).addOnCompleteListener{task->
            if(closed)return@addOnCompleteListener
            busy=false
            if(task.isSuccessful){syncAccount();if(sendVerification)a.currentUser?.sendEmailVerification();refresh()}else error()
        }
    }
    fun resendVerification(){auth?.currentUser?.takeIf{!it.isEmailVerified}?.sendEmailVerification()}
    fun resetPassword(address:String){if(address.isNotBlank())auth?.sendPasswordResetEmail(address.trim())}
    fun google(idToken:String){
        if(busy||idToken.isBlank()||auth==null)return
        busy=true
        val p=purchase;val code=permit
        val registration=stage==PurchaseStage.REGISTER&&p!=null&&code!=null&&auth?.currentUser==null
        val data=if(registration)mapOf("idToken" to idToken,"purchaseToken" to p!!.purchaseToken,"session" to session,"permit" to code!!) else mapOf("idToken" to idToken)
        call(if(registration)"completePremiumGoogleRegistration" else "signInExistingGoogle",data){result->
            val custom=result?.get("customToken") as? String
            if(custom==null){error();return@call}
            auth?.signInWithCustomToken(custom)?.addOnCompleteListener{task->
                if(closed)return@addOnCompleteListener
                busy=false;if(task.isSuccessful){syncAccount();refresh()}else error()
            }
        }
    }
    fun deleteAccount(){
        val user=auth?.currentUser?:return
        if(busy)return
        busy=true
        user.getIdToken(true).addOnCompleteListener{fresh->
            if(closed)return@addOnCompleteListener
            if(!fresh.isSuccessful){error();return@addOnCompleteListener}
            call("deletePremiumAccount",emptyMap()){data->
                busy=false;if(data?.get("deleted")==true)signOut()else error()
            }
        }
    }
    fun signOut(){generation++;auth?.signOut();syncAccount();setActive(false);busy=false;refresh()}
    fun close(){closed=true;generation++;billing?.endConnection();billing=null;setActive(false)}
}
