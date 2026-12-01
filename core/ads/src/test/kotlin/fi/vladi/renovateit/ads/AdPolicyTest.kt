package fi.vladi.renovateit.ads
import org.junit.Assert.*
import org.junit.Test
class AdPolicyTest {
    // Construct format-only dummy data within tests, never a production identifier.
    private val config=AdConfiguration("ca-app-pub-"+"0".repeat(16)+"~"+"0".repeat(10),"ca-app-pub-"+"0".repeat(16)+"/"+"0".repeat(10))
    private val ready=AdState(config,Consent.ALLOWED,true,true,true,false,false,true)
    @Test fun premiumNeverRequestsAndDeveloperIsExplicit(){
        for(p in Placement.entries)assertFalse(AdPolicy.mayRequest(ready.copy(premium=true),p))
        assertFalse(AdPolicy.mayInitialize(ready.copy(premium=true)))
        for(debug in listOf(false,true))for(test in listOf(false,true))for(checkout in listOf(false,true))assertEquals(debug&&test&&!checkout,PremiumPolicy.developerAllowed(debug,test,checkout))
        assertFalse(PremiumPolicy.adFree(PremiumStatus.PENDING,false,true));assertTrue(PremiumPolicy.adFree(PremiumStatus.VERIFIED,false,false))
    }
    @Test fun fifthSuccessPersistsDebtAndCooldown(){
        var p=InterstitialProgress();repeat(4){p=p.complete(false)};assertFalse(p.owed);p=p.complete(false);assertTrue(p.owed)
        assertFalse(p.mayShow(ready,Placement.EDITOR,100));assertFalse(p.mayShow(ready.copy(premium=true),Placement.HOME,100))
        assertTrue(p.mayShow(ready,Placement.HOME,100));p=p.shown(100);assertFalse(p.owed)
        repeat(5){p=p.complete(false)};assertFalse(p.mayShow(ready,Placement.HOME,299999));assertTrue(p.mayShow(ready,Placement.HOME,300100))
        assertFalse(p.complete(true).owed);assertEquals(0,p.complete(true).completed)
    }
    @Test fun switchingToPremiumCancelsDebtAndFreeStartsAgain(){
        var p=InterstitialProgress();repeat(5){p=p.complete(false)}
        assertTrue(p.owed);assertTrue(p.mayShow(ready,Placement.HOME,100))
        p=p.withoutDebt();repeat(10){p=p.complete(true)}
        assertFalse(p.owed);assertEquals(0,p.completed)
        assertFalse(AdPolicy.mayRequest(ready.copy(premium=true),Placement.HOME))
        repeat(4){p=p.complete(false)};assertFalse(p.owed)
        p=p.complete(false);assertTrue(p.mayShow(ready,Placement.PROJECT_LIST,100))
        assertTrue(AdPolicy.mayRequest(ready,Placement.HOME))
    }
    @Test fun offlineDefaultNeverRequests(){for(p in Placement.entries)assertFalse(AdPolicy.mayRequest(AdState(),p))}
    @Test fun protectedScreensNeverRequest(){for(p in Placement.entries.filter{it!=Placement.HOME&&it!=Placement.PROJECT_LIST})assertFalse(AdPolicy.mayRequest(ready,p))}
    @Test fun noConsentOrOfflineOrBusy(){
        for(s in listOf(ready.copy(consent=Consent.UPDATING),ready.copy(consent=Consent.DENIED_OR_UNAVAILABLE),
            ready.copy(online=false),ready.copy(foreground=false),ready.copy(busy=true),ready.copy(privacyOptionsOpen=true),
            ready.copy(sessionConsentUpdated=false),ready.copy(configuration=AdConfiguration.Disabled),ready.copy(sdkReady=false))){
            assertFalse(AdPolicy.mayRequest(s,Placement.HOME))
        }
    }
    @Test fun validPlacement(){assertTrue(AdPolicy.mayRequest(ready,Placement.HOME));assertTrue(AdPolicy.mayRequest(ready,Placement.PROJECT_LIST))}
    @Test fun bannerRemovedOnEditorAndNoDuplicateRequests(){
        val calls=mutableListOf<String>()
        val fake=object:AdGateway{
            override fun requestConsentUpdate()=Unit;override fun openPrivacyOptions()=Unit
            override fun initialize(){calls.add("init")}
            override fun requestBanner(placement:Placement){calls.add(placement.name)}
            override fun removeBanner(){calls.add("remove")}
        }
        val c=AdCoordinator(fake)
        c.update(ready.copy(sdkReady=false),Placement.HOME);c.update(ready.copy(sdkReady=false),Placement.HOME)
        c.update(ready,Placement.HOME);c.update(ready,Placement.HOME)
        c.update(ready,Placement.EDITOR);c.update(ready,Placement.PROJECT_LIST)
        c.update(ready.copy(online=false),Placement.PROJECT_LIST)
        assertEquals(listOf("init","HOME","remove","PROJECT_LIST","remove"),calls)
    }
}
