package fi.vladi.renovateit

import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.ads.*
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.ump.*
import fi.vladi.renovateit.ads.*
import kotlinx.coroutines.delay

internal class AdProgressStore(context:Context){
    private val prefs=context.applicationContext.getSharedPreferences("ad_progress",Context.MODE_PRIVATE)
    @Synchronized fun read()=InterstitialProgress(prefs.getInt("count",0).coerceIn(0,4),prefs.getBoolean("owed",false),prefs.getLong("shown",0).coerceAtLeast(0))
    @Synchronized private fun write(p:InterstitialProgress){prefs.edit().putInt("count",p.completed).putBoolean("owed",p.owed).putLong("shown",p.lastShownMillis).commit()}
    @Synchronized fun complete(premium:Boolean){write(read().complete(premium))}
    @Synchronized fun clear(){write(read().withoutDebt())}
    @Synchronized fun shown(){write(read().shown(System.currentTimeMillis()))}
}
internal class Monetization(private val activity:Activity){
    val developer=PremiumPolicy.developerAllowed(BuildConfig.DEBUG,BuildConfig.DEVELOPER_TEST,BuildConfig.PREMIUM_CHECKOUT_ENABLED)
    val checkout=PremiumCheckout(activity,::applyPremium)
    private val configured=BuildConfig.PRODUCTION_ADS||developer
    private val app=activity.application as RenovateApplication
    private val progress=app.adProgress
    private val trial=app.installationTrial
    private val consent by lazy{UserMessagingPlatform.getConsentInformation(activity)}
    private val developerPrefs by lazy{activity.applicationContext.getSharedPreferences("private_ad_test",Context.MODE_PRIVATE)}
    private var paidPremium by mutableStateOf(false)
    var developerPremium by mutableStateOf(developer && developerPrefs.getBoolean("premium",false)); private set
    var trialStatus by mutableStateOf(trial.refresh()); private set
    var trialOnline by mutableStateOf(online()); private set
    val paidOrDeveloperPremium: Boolean get() = paidPremium || developerPremium
    val premium: Boolean get() = renovatePremiumAccess(paidPremium, developerPremium, trialStatus)
    init{app.adFree=premium||checkout.adsBlocked;if(premium)progress.clear()}
    var privacyRequired by mutableStateOf(false);private set
    var bannerAllowed by mutableStateOf(false);private set
    private var requested=false
    private var consentAttemptAt=0L
    private var loadAttemptAt=0L
    private var consentReady=false
    private var sdkReady=false
    private var initializing=false
    private var privacyOpen=false
    private var loading=false
    private var showing=false
    private var disposed=false
    private var interstitial:InterstitialAd?=null
    private var epoch=0
    private var placement=Placement.EDITOR
    private var safe=false
    private var foreground=false
    private var lastScreen:String?=null
    private var showUntil=0L
    private fun syncPremium(wasPremium:Boolean){
        app.adFree=premium||checkout.adsBlocked
        if(premium && !wasPremium){progress.clear();invalidateAds()}
    }
    private fun applyPremium(value:Boolean){
        if(paidPremium==value)return
        val was=premium
        paidPremium=value
        syncPremium(was)
    }
    fun selectDeveloper(value:Boolean){
        if(!developer)return
        val was=premium
        developerPrefs.edit().putBoolean("premium",value).apply()
        developerPremium=value
        syncPremium(was)
    }
    fun startTrial(){
        if(disposed||developer||paidOrDeveloperPremium||trialStatus.started)return
        trialOnline=online()
        val was=premium
        trial.start(trialOnline)
        trialStatus=trial.refresh()
        syncPremium(was)
    }
    private fun online():Boolean=runCatching{
        val cm=activity.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)==true
    }.getOrDefault(false)
    private fun state()=AdState(AdConfiguration(BuildConfig.AD_APP_ID,BuildConfig.BANNER_ID),
        if(consentReady)Consent.ALLOWED else Consent.DENIED_OR_UNAVAILABLE,
        foreground,online(),sdkReady,!safe||showing,privacyOpen,consentReady,premium||checkout.adsBlocked)
    private fun invalidateAds(){epoch++;interstitial=null;loading=false;loadAttemptAt=0L;showUntil=0L;bannerAllowed=false}
    fun privacyOptions(){
        if(!configured||!privacyRequired||privacyOpen||disposed)return
        privacyOpen=true;consentReady=false;invalidateAds()
        UserMessagingPlatform.showPrivacyOptionsForm(activity){error->
            if(disposed)return@showPrivacyOptionsForm
            privacyOpen=false;consentReady=error==null&&consent.canRequestAds()
            privacyRequired=consent.privacyOptionsRequirementStatus==ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
        }
    }
    private fun updateConsent(){
        requested=true;privacyOpen=true;consentAttemptAt=android.os.SystemClock.elapsedRealtime()
        consent.requestConsentInfoUpdate(activity,ConsentRequestParameters.Builder().build(),{
            if(!disposed&&safe&&foreground&&!premium&&!checkout.adsBlocked)UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity){error->
                if(!disposed){privacyOpen=false;consentReady=error==null&&consent.canRequestAds()
                    privacyRequired=consent.privacyOptionsRequirementStatus==ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED}
            }else if(!disposed){privacyOpen=false;requested=false}
        },{if(!disposed){privacyOpen=false;consentReady=false;requested=false}})
    }
    fun tick(p:Placement,screen:String,allowed:Boolean,resumed:Boolean){
        placement=p;safe=allowed&&p in setOf(Placement.HOME,Placement.PROJECT_LIST);foreground=resumed
        val elapsed=android.os.SystemClock.elapsedRealtime()
        if(lastScreen!=screen){
            // Never interrupt startup or wait indefinitely on a screen to surprise a user.
            showUntil=if(lastScreen!=null&&safe&&resumed&&progress.read().owed)elapsed+8_000 else 0L
            lastScreen=screen
        }
        if(!safe||!resumed)showUntil=0L
        if(resumed){
            val was=premium
            trialOnline=online()
            trialStatus=trial.refresh()
            syncPremium(was)
            checkout.tick()
        }
        app.adFree=premium||checkout.adsBlocked
        if(!configured||disposed||premium||checkout.adsBlocked){bannerAllowed=false;return}
        if(!safe||!foreground||!online()){bannerAllowed=false;return}
        if(!requested&&!privacyOpen&&(consentAttemptAt==0L||elapsed-consentAttemptAt>=60_000)){updateConsent();return}
        val s=state()
        if(AdPolicy.mayInitialize(s)&&!sdkReady&&!initializing){
            initializing=true;MobileAds.initialize(activity){activity.runOnUiThread{if(!disposed){sdkReady=true;initializing=false}}}
        }
        bannerAllowed=AdPolicy.mayRequest(state(),placement)
        if(!bannerAllowed)return
        // Preload on a permitted free screen, before the fifth successful event.
        // Preloading alone never authorizes an impression.
        if(interstitial==null&&!loading&&(loadAttemptAt==0L||elapsed-loadAttemptAt>=60_000)){
            loading=true;loadAttemptAt=elapsed;val token=epoch
            InterstitialAd.load(activity,BuildConfig.INTERSTITIAL_ID,AdRequest.Builder().build(),object:InterstitialAdLoadCallback(){
                override fun onAdLoaded(ad:InterstitialAd){if(token==epoch&&!disposed){loading=false;interstitial=ad}}
                override fun onAdFailedToLoad(error:LoadAdError){if(token==epoch){loading=false}}
            })
            return
        }
        if(!progress.read().mayShow(state(),placement,System.currentTimeMillis()))return
        if(showUntil==0L||elapsed>showUntil)return
        val ad=interstitial?:return
        showUntil=0L;interstitial=null;showing=true;bannerAllowed=false
        ad.fullScreenContentCallback=object:FullScreenContentCallback(){
            override fun onAdShowedFullScreenContent(){progress.shown()}
            override fun onAdDismissedFullScreenContent(){showing=false}
            override fun onAdFailedToShowFullScreenContent(error:AdError){showing=false}
        }
        ad.show(activity)
    }
    fun close(){disposed=true;checkout.close();invalidateAds();app.adFree=developerPremium||trial.refresh().active}
}
@Composable internal fun rememberMonetization():Monetization{
    val host=requireNotNull(LocalActivity.current)
    val value=remember(host){Monetization(host)}
    DisposableEffect(value){onDispose{value.close()}}
    // Existing paid users are checked on startup; no anonymous account is created.
    LaunchedEffect(value){if(BuildConfig.PREMIUM_CHECKOUT_ENABLED)value.checkout.open()}
    return value
}
@Composable internal fun MonetizationLifecycle(controller:Monetization,placement:Placement,screen:String,safe:Boolean){
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var resumed by remember(lifecycle){mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))}
    DisposableEffect(lifecycle){val observer=LifecycleEventObserver{_,_->resumed=lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)};lifecycle.addObserver(observer);onDispose{lifecycle.removeObserver(observer)}}
    LaunchedEffect(controller,placement,screen,safe,resumed,controller.premium,controller.checkout.adsBlocked){
        while(true){controller.tick(placement,screen,safe,resumed);delay(1500)}
    }
}
@Composable internal fun AdBanner(controller:Monetization){
    if(!controller.bannerAllowed||controller.premium||controller.checkout.adsBlocked)return
    val host=requireNotNull(LocalActivity.current)
    val view=remember(host){AdView(host).apply{setAdSize(AdSize.BANNER);adUnitId=BuildConfig.BANNER_ID;loadAd(AdRequest.Builder().build())}}
    DisposableEffect(view){onDispose{view.destroy()}}
    Box(Modifier.fillMaxWidth(),contentAlignment=androidx.compose.ui.Alignment.Center){AndroidView(factory={view},modifier=Modifier.width(320.dp).height(50.dp))}
}
@Composable internal fun CrownButton(premium:Boolean,enabled:Boolean,trialDays:Int=0,onClick:()->Unit){
    val description=if(trialDays>0&&!premium)stringResource(R.string.premium_trial_days,trialDays)
        else stringResource(if(premium)R.string.premium_active else R.string.premium_features)
    IconButton(onClick=onClick,enabled=enabled,modifier=Modifier.semantics{contentDescription=description}){
        val color=if(premium)Color(0xFFD4A72C)else MaterialTheme.colorScheme.onSurfaceVariant
        Canvas(Modifier.size(28.dp)){
            val w=size.width;val h=size.height
            val p=Path().apply{moveTo(w*.08f,h*.23f);lineTo(w*.30f,h*.43f);lineTo(w*.50f,h*.09f);lineTo(w*.70f,h*.43f);lineTo(w*.92f,h*.23f);lineTo(w*.80f,h*.80f);lineTo(w*.20f,h*.80f);close()}
            if(premium)drawPath(p,color)else drawPath(p,color,style=Stroke(w*.065f))
            drawLine(color,androidx.compose.ui.geometry.Offset(w*.22f,h*.94f),androidx.compose.ui.geometry.Offset(w*.78f,h*.94f),strokeWidth=w*.07f)
        }
    }
}
@Composable internal fun PremiumDialog(controller:Monetization,close:()->Unit){
    val uri=androidx.compose.ui.platform.LocalUriHandler.current
    val host=requireNotNull(LocalActivity.current)
    val billing=controller.checkout
    var email by rememberSaveable{mutableStateOf("")}
    var password by remember{mutableStateOf("")}
    var form by rememberSaveable{mutableStateOf(false)}
    var confirmDelete by rememberSaveable{mutableStateOf(false)}
    val googleLauncher=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){result->
        runCatching{GoogleSignIn.getSignedInAccountFromIntent(result.data).getResult(com.google.android.gms.common.api.ApiException::class.java).idToken}.getOrNull()?.let(billing::google)
    }
    AlertDialog(onDismissRequest=close,title={Text("RenovateIt Premium")},text={
        Column(Modifier.heightIn(max=if(compactWindow())220.dp else 520.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            CrownButton(controller.paidOrDeveloperPremium,true,controller.trialStatus.days){}
            Text(stringResource(R.string.premium_slogan),style=MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.premium_features))
            if(controller.trialStatus.active && !controller.paidOrDeveloperPremium){
                Text(stringResource(R.string.premium_trial_days,controller.trialStatus.days))
            } else Text(stringResource(if(controller.paidOrDeveloperPremium)R.string.premium_active else when(billing.stage){PurchaseStage.FREE->R.string.premium_free;PurchaseStage.PENDING->R.string.premium_pending;PurchaseStage.REGISTER->R.string.premium_register;PurchaseStage.CHECKING->R.string.premium_checking;PurchaseStage.ACTIVE->R.string.premium_active;PurchaseStage.ERROR->R.string.premium_error;PurchaseStage.UNAVAILABLE->R.string.premium_unavailable}))
            if(!controller.developer&&!controller.paidOrDeveloperPremium){
                if(!controller.trialStatus.started){
                    Text(stringResource(R.string.premium_trial_terms))
                    Button(onClick=controller::startTrial,enabled=controller.trialOnline,modifier=Modifier.fillMaxWidth()){
                        Text(stringResource(R.string.premium_trial_start))
                    }
                    if(!controller.trialOnline)Text(stringResource(R.string.premium_trial_online))
                }else if(!controller.trialStatus.active)Text(stringResource(R.string.premium_trial_ended))
            }
            if(BuildConfig.PREMIUM_CHECKOUT_ENABLED){
                if(billing.busy)LinearProgressIndicator(Modifier.fillMaxWidth())
                if(billing.account.isNotBlank()){
                    Text(billing.account)
                    if(!billing.emailVerified)TextButton(onClick=billing::resendVerification){Text(stringResource(R.string.premium_verify_email))}
                    TextButton(onClick=billing::signOut,enabled=!billing.busy){Text(stringResource(R.string.premium_signout))}
                    TextButton(onClick={confirmDelete=true},enabled=!billing.busy){Text(stringResource(R.string.premium_delete_account),color=MaterialTheme.colorScheme.error)}
                }
                if(!controller.trialStatus.active&&billing.stage==PurchaseStage.FREE&&billing.price.isNotBlank())Button(onClick=billing::buy,enabled=!billing.busy,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.premium_buy)+" · "+billing.price+" / "+stringResource(R.string.premium_month))}
                OutlinedButton(onClick=billing::refresh,enabled=!billing.busy,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.premium_restore))}
                if(billing.account.isBlank()){
                    val registering=billing.stage==PurchaseStage.REGISTER
                    OutlinedButton(enabled=!billing.busy,onClick={
                        val options=GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN).requestEmail().requestIdToken(BuildConfig.GOOGLE_WEB_CLIENT_ID).build()
                        googleLauncher.launch(GoogleSignIn.getClient(host,options).signInIntent)
                    },modifier=Modifier.fillMaxWidth()){Text(stringResource(if(registering)R.string.premium_register_google else R.string.premium_signin_google))}
                    TextButton(onClick={form=!form}){Text(stringResource(if(registering)R.string.premium_register_email else R.string.premium_signin_email))}
                    if(form){
                        OutlinedTextField(email,{email=it.take(254)},label={Text(stringResource(R.string.premium_email))},singleLine=true,enabled=!billing.busy)
                        OutlinedTextField(password,{password=it.take(128)},label={Text(stringResource(R.string.premium_password))},singleLine=true,visualTransformation=PasswordVisualTransformation(),enabled=!billing.busy)
                        Button(onClick={if(registering)billing.registerEmail(email,password)else billing.signInEmail(email,password);password=""},enabled=!billing.busy&&email.isNotBlank()&&password.isNotBlank()){Text(stringResource(if(registering)R.string.premium_register_email else R.string.premium_signin_email))}
                        if(!registering)TextButton(onClick={billing.resetPassword(email)},enabled=email.isNotBlank()&&!billing.busy){Text(stringResource(R.string.premium_reset_password))}
                    }
                }
            }
            if(controller.developer){
                Text(stringResource(R.string.premium_developer))
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    FilterChip(selected=!controller.developerPremium,onClick={controller.selectDeveloper(false)},label={Text("Free")})
                    FilterChip(selected=controller.developerPremium,onClick={controller.selectDeveloper(true)},label={Text("Premium")})
                }
            }
            TextButton(onClick={uri.openUri(RenovateLegal.PRIVACY_POLICY)}){Text(stringResource(R.string.privacy_policy_link))}
            TextButton(onClick={uri.openUri("https://vladi.fi/renovateit/terms/")}){Text(stringResource(R.string.premium_terms))}
        }
    },confirmButton={TextButton(onClick=close){Text(stringResource(R.string.cancel))}})
    if(confirmDelete)AlertDialog(onDismissRequest={confirmDelete=false},title={Text(stringResource(R.string.premium_delete_account))},text={Text(stringResource(R.string.premium_delete_warning))},confirmButton={TextButton(onClick={confirmDelete=false;billing.deleteAccount()}){Text(stringResource(R.string.delete),color=MaterialTheme.colorScheme.error)}},dismissButton={TextButton(onClick={confirmDelete=false}){Text(stringResource(R.string.cancel))}})
}
