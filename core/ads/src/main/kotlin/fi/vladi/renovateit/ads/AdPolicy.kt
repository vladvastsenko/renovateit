package fi.vladi.renovateit.ads

/** No SDK, network or identifiers are embedded in the offline build. */
enum class Placement { HOME, PROJECT_LIST, EDITOR, CALCULATOR, SHOPPING, BACKUP, EXPORT, MANUAL, SETTINGS }
enum class Consent { NOT_REQUESTED, UPDATING, DENIED_OR_UNAVAILABLE, ALLOWED }
data class AdConfiguration(val appId:String?,val bannerUnitId:String?) {
    val configured get()=appId?.matches(Regex("ca-app-pub-[0-9]{16}~[0-9]{10}"))==true &&
        bannerUnitId?.matches(Regex("ca-app-pub-[0-9]{16}/[0-9]{10}"))==true
    companion object { val Disabled=AdConfiguration(null,null) }
}
data class AdState(val configuration:AdConfiguration=AdConfiguration.Disabled,val consent:Consent=Consent.NOT_REQUESTED,
    val foreground:Boolean=false,val online:Boolean=false,val sdkReady:Boolean=false,val busy:Boolean=false,
    val privacyOptionsOpen:Boolean=false,val sessionConsentUpdated:Boolean=false)
object AdPolicy {
    fun mayInitialize(s:AdState)=s.configuration.configured && s.sessionConsentUpdated &&
        s.consent==Consent.ALLOWED && s.foreground && s.online && !s.busy && !s.privacyOptionsOpen
    fun mayRequest(s:AdState,p:Placement)=mayInitialize(s) && s.sdkReady &&
        p in setOf(Placement.HOME,Placement.PROJECT_LIST)
}
/** Future UMP/AdMob adapter. An implementation must refresh consent each launch,
 * honor canRequestAds and privacy-options requirements, and destroy a banner on exit. */
interface AdGateway {
    fun requestConsentUpdate()
    fun openPrivacyOptions()
    fun initialize()
    fun requestBanner(placement:Placement)
    fun removeBanner()
}
object OfflineAdGateway:AdGateway {
    override fun requestConsentUpdate()=Unit
    override fun openPrivacyOptions()=Unit
    override fun initialize()=Unit
    override fun requestBanner(placement:Placement)=Unit
    override fun removeBanner()=Unit
}
/** Evaluates state without starting network work on its own. */
class AdCoordinator(private val gateway:AdGateway=OfflineAdGateway){
    private var active:Placement?=null
    private var initializationRequested=false
    fun update(state:AdState,placement:Placement){
        if(!AdPolicy.mayInitialize(state))initializationRequested=false
        if(AdPolicy.mayInitialize(state)&&!state.sdkReady&&!initializationRequested){
            initializationRequested=true;gateway.initialize()
        }
        val allowed=AdPolicy.mayRequest(state,placement)
        if(active!=null&&(!allowed||active!=placement)){gateway.removeBanner();active=null}
        if(allowed&&active==null){gateway.requestBanner(placement);active=placement}
    }
    fun close(){if(active!=null){gateway.removeBanner();active=null}}
}
