package fi.vladi.renovateit.ads
import org.junit.Assert.*
import org.junit.Test
class AdPolicyTest {
    // Construct format-only dummy data within tests, never a production identifier.
    private val config=AdConfiguration("ca-app-pub-"+"0".repeat(16)+"~"+"0".repeat(10),"ca-app-pub-"+"0".repeat(16)+"/"+"0".repeat(10))
    private val ready=AdState(config,Consent.ALLOWED,true,true,true,false,false,true)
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
