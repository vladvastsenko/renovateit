package fi.vladi.renovateit

import android.content.Intent
import android.content.res.Configuration
import fi.vladi.renovateit.math.SharedProductLink
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fi.vladi.renovateit.database.ProjectRepository
import fi.vladi.renovateit.geometry.RoomKind
import fi.vladi.renovateit.math.ProjectMarket
import fi.vladi.renovateit.shopping.ShoppingCodec
import fi.vladi.renovateit.settings.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import fi.vladi.renovateit.math.StartupWelcome
import java.util.Locale

class MainActivity : ComponentActivity() {
    private var sharedUrl by mutableStateOf<String?>(null)
    private val storeShareReceiver=StoreShareReceiver()
    private fun receiveShare(value:Intent?){
        if(value?.action==Intent.ACTION_SEND&&value.type=="text/plain"){
            val url=SharedProductLink.fromText(value.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty())?:return
            val receiver=storeShareReceiver.receive
            if(receiver!=null)receiver(url)else sharedUrl=url
        }
    }
    override fun onNewIntent(intent:Intent){super.onNewIntent(intent);setIntent(intent);receiveShare(intent)}
    override fun onSaveInstanceState(outState:Bundle){super.onSaveInstanceState(outState);outState.putString("sharedProductUrl",sharedUrl)}
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if(savedInstanceState!=null)sharedUrl=savedInstanceState.getString("sharedProductUrl")else receiveShare(intent)
        enableEdgeToEdge()
        val app = application as RenovateApplication
        setContent {
            val settings by app.settings.settings.collectAsStateWithLifecycle(initialValue = null)
            var welcomeDone by rememberSaveable{mutableStateOf(false)}
            var guideContinued by rememberSaveable { mutableStateOf(false) }
            val guideScope = rememberCoroutineScope()
            LaunchedEffect(sharedUrl) { if (sharedUrl != null) guideContinued = true }
            var welcomeDeadline by rememberSaveable{mutableLongStateOf(0L)}
            LaunchedEffect(settings?.chosen,welcomeDone){
                if(settings?.chosen==true&&!welcomeDone){
                    if(welcomeDeadline==0L)welcomeDeadline=SystemClock.elapsedRealtime()+StartupWelcome.DURATION_MS
                    delay(StartupWelcome.remaining(welcomeDeadline,SystemClock.elapsedRealtime()))
                    welcomeDone=true
                }
            }
            val host = LocalContext.current
            val configuration = LocalConfiguration.current
            val language = settings?.language ?: "en"
            val localized = remember(host, configuration, language) {
                host.createConfigurationContext(Configuration(configuration).apply { setLocale(Locale.forLanguageTag(language)) })
            }
            // Localized configuration contexts are not Activity owners. Keep the actual host
            // for camera, document pickers and every editor's result launchers.
            CompositionLocalProvider(LocalStoreShareReceiver provides storeShareReceiver,LocalActivityResultRegistryOwner provides this@MainActivity,
                LocalActivity provides this@MainActivity,
                LocalContext provides localized,
                LocalConfiguration provides localized.resources.configuration,
                LocalResources provides localized.resources) {
                MaterialTheme(colorScheme = RenovateBlue) {
                    val current = settings
                    // One first-run screen: artwork and language selector together.
                    if(current==null || !current.chosen){
                        val scope=rememberCoroutineScope()
                        var saving by remember{mutableStateOf(false)}
                        var failed by remember{mutableStateOf(false)}
                        WelcomeArtwork(current?.language ?: "en",current!=null&&!saving,failed){tag->
                            saving=true;failed=false
                            scope.launch{
                                try{app.settings.chooseLanguage(tag);welcomeDone=true}
                                catch(e:CancellationException){throw e}
                                catch(_:Exception){failed=true}
                                finally{saving=false}
                            }
                        }
                    }else if(!welcomeDone){
                        LaunchGreeting(localGreeting(current.preferredName))
                    }else if (!guideContinued && !current.guideDismissed && sharedUrl == null) {
                        Surface(Modifier.fillMaxSize()) {}
                        GuideReminder(current.language) { neverShowAgain ->
                            guideContinued = true
                            if (neverShowAgain) guideScope.launch {
                                try {
                                    app.settings.dismissGuide()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: java.io.IOException) {
                                    // The current launch can continue even if the preference cannot be saved.
                                }
                            }
                        }
                    }else Surface(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize()) {
                            Image(painter = painterResource(R.drawable.background), contentDescription = null,
                                modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop, alpha = 0.24f)
                            RenovateScreen(requireNotNull(current), app.settings, app.projects)
                            sharedUrl?.let{url->key(url){SharedMaterialImport(url,app.settings){sharedUrl=null}}}
                        }
                    }
                }
            }
        }
    }
}

/** Returning launch only: greeting below the intact artwork, like MyNest.
 * The existing first-run language selector remains independent. */
@Composable private fun LaunchGreeting(greeting:String){
    Surface(Modifier.fillMaxSize(),color=Color.White){
        Column(Modifier.fillMaxSize().safeDrawingPadding()){
            Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){
                Image(painterResource(R.drawable.renovateitwelcome),contentDescription=null,
                    modifier=Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
            }
            Text(greeting,modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=12.dp),
                color=MaterialTheme.colorScheme.onSurface,style=MaterialTheme.typography.headlineMedium,
                textAlign=TextAlign.Center,maxLines=2,overflow=TextOverflow.Ellipsis)
        }
    }
}

/** The supplied portrait artwork is kept intact; fit it without cropping on
 * phones, folded displays, tablets or landscape. Controls stay in safe areas. */
@Composable private fun WelcomeArtwork(initialLanguage:String,ready:Boolean,failed:Boolean,onContinue:(String)->Unit){
    var language by rememberSaveable{mutableStateOf(initialLanguage)}
    val host=LocalContext.current
    val configuration=LocalConfiguration.current
    val labels=remember(host,configuration,language){
        host.createConfigurationContext(Configuration(configuration).apply{setLocale(Locale.forLanguageTag(language))}).resources
    }
    Surface(Modifier.fillMaxSize(),color=Color.White){
        Box(Modifier.fillMaxSize()){
            Image(painterResource(R.drawable.renovateitwelcome),contentDescription=null,
                modifier=Modifier.matchParentSize(),contentScale=ContentScale.Fit)
            Box(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=24.dp,vertical=20.dp),
                contentAlignment=Alignment.BottomCenter){
                Surface(modifier=Modifier.widthIn(max=360.dp).fillMaxWidth(),
                    shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surface.copy(alpha=.94f)){
                    Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        Text(labels.getString(R.string.choose_language),style=MaterialTheme.typography.titleMedium)
                        LanguageDropdown(language){language=it}
                        if(failed)Text(labels.getString(R.string.operation_failed),color=MaterialTheme.colorScheme.error)
                        Button(enabled=ready,onClick={onContinue(language)},modifier=Modifier.fillMaxWidth()){
                            Text(labels.getString(R.string.continue_label))
                        }
                    }
                }
            }
        }
    }
}

// Explicit Material palette; do not inherit the default purple accents.
private val RenovateBlue = lightColorScheme(
    primary=Color(0xFF155DA1), onPrimary=Color.White,
    primaryContainer=Color(0xFFD5E7FA), onPrimaryContainer=Color(0xFF073666),
    secondary=Color(0xFF385F81), onSecondary=Color.White,
    secondaryContainer=Color(0xFFDCEBF8), onSecondaryContainer=Color(0xFF173650),
    tertiary=Color(0xFF326C88), onTertiary=Color.White,
    tertiaryContainer=Color(0xFFD7EEF9), onTertiaryContainer=Color(0xFF153C50),
    background=Color(0xFFF9FCFF), onBackground=Color(0xFF182A3A),
    surface=Color(0xFFF9FCFF), onSurface=Color(0xFF182A3A),
    surfaceVariant=Color(0xFFE0EAF3), onSurfaceVariant=Color(0xFF42586C),
    surfaceTint=Color(0xFF155DA1), outline=Color(0xFF6D8599),
    outlineVariant=Color(0xFFBECEDD), inverseSurface=Color(0xFF263747),
    inverseOnSurface=Color(0xFFF0F7FF), inversePrimary=Color(0xFFA8CFFF)
)

private enum class Screen(val title: Int) {
    HOME(R.string.app_name), MATERIALS(R.string.catalog_title), ADVANCED(R.string.repair_advanced), NEW_REPAIR(R.string.repair_title), FINISH_ROOM(R.string.repair_finishes), QUICK(R.string.quick), PROJECTS(R.string.projects), DESIGN_PROJECTS(R.string.room_design),
    LAYOUTS(R.string.layouts), CALCULATORS(R.string.calculators), SHOPPING(R.string.shopping),
    SETTINGS(R.string.settings), MANUAL(R.string.manual), TILES(R.string.tiles),
    FLOORING(R.string.flooring), WALLPAPER(R.string.wallpaper), PANELING(R.string.panel_title), PAINT(R.string.paint), ROOMS(R.string.rooms), ROOM_EDITOR(R.string.room_editor), PROJECT_SHOPPING(R.string.shopping), BACKUP(R.string.backup_title)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun RenovateScreen(settings: UserSettings, preferences: SettingsRepository, repository: ProjectRepository) {
    var screen by rememberSaveable { mutableStateOf(Screen.HOME.name) }
    var designMode by rememberSaveable { mutableStateOf(false) }
    var newRepairKind by rememberSaveable{mutableStateOf(RoomKind.OTHER.name)}
    var selectedProject by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedRoom by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedRoomName by rememberSaveable { mutableStateOf("") }
    var tileRoom by rememberSaveable { mutableStateOf<String?>(null) }
    var editorBusy by remember { mutableStateOf(false) }
    var editorReturn by rememberSaveable { mutableStateOf(Screen.ROOM_EDITOR.name) }
    var roomEditReturn by rememberSaveable { mutableStateOf(Screen.ROOMS.name) }
    var guidedSurface by rememberSaveable { mutableIntStateOf(-1) }
    var guidedWalls by rememberSaveable { mutableStateOf<List<Int>>(arrayListOf()) }
    var guidedFloor by rememberSaveable { mutableStateOf("LAMINATE") }
    var selectedName by rememberSaveable { mutableStateOf("") }
    var origin by rememberSaveable { mutableStateOf(Screen.QUICK.name) }
    var shoppingOrigin by rememberSaveable { mutableStateOf(Screen.ROOMS.name) }
    val page = Screen.valueOf(screen)
    val projectPage=page in setOf(Screen.ROOMS,Screen.FINISH_ROOM,Screen.ROOM_EDITOR,Screen.PROJECT_SHOPPING)||(tileRoom!=null&&page in setOf(Screen.TILES,Screen.FLOORING,Screen.WALLPAPER,Screen.PAINT))
    var loadedMarket by remember(selectedProject){mutableStateOf<ProjectMarket?>(null)}
    var marketFailed by remember(selectedProject){mutableStateOf(false)}
    var marketOpen by rememberSaveable{mutableStateOf(false)}
    var marketBusy by remember{mutableStateOf(false)}
    LaunchedEffect(selectedProject){selectedProject?.let{id->try{loadedMarket=repository.snapshot(id).shopping?.let(ShoppingCodec::decode)?.market?:ProjectMarket()}catch(e:CancellationException){throw e}catch(_:Exception){marketFailed=true}}}
    val activeMarket=if(projectPage)loadedMarket?:ProjectMarket() else ProjectMarket()
    val monetization=rememberMonetization()
    var premiumOpen by rememberSaveable{mutableStateOf(false)}
    val catalogBack=remember{arrayOfNulls<()->Boolean>(1)}
    var guideReturn by rememberSaveable{mutableStateOf(Screen.ADVANCED.name)}
    val scope = rememberCoroutineScope()
    var error by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val failure = stringResource(R.string.operation_failed)
    val pdfReady=stringResource(R.string.project_pdf_saved)
    val context=LocalContext.current
    var pdfBusy by remember{mutableStateOf(false)}
    var exportProject by rememberSaveable{mutableStateOf<String?>(null)}
    val pdfLauncher=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")){uri->
        val id=exportProject;exportProject=null
        if(uri!=null&&id!=null&&!pdfBusy){
            pdfBusy=true
            scope.launch{try{
                exportSavedProjectPdf(repository,id,context,uri,settings.units)
                (context.applicationContext as RenovateApplication).completedAdEvent()
                pdfBusy=false;snackbar.showSnackbar(pdfReady)
            }catch(e:CancellationException){throw e}catch(_:Exception){error=true}finally{pdfBusy=false}}
        }
    }
    LaunchedEffect(error, failure) {
        if (error) { snackbar.showSnackbar(failure); error = false }
    }
    fun perform(action: suspend () -> Unit) {
        scope.launch { try { action() } catch (e: CancellationException) { throw e } catch (_: Exception) { error = true } }
    }
    fun open(target: Screen) { screen = target.name }
    fun back() {
        if(pdfBusy||marketBusy)return
        if(page==Screen.MATERIALS&&catalogBack[0]?.invoke()==true)return
        if ((page == Screen.ROOM_EDITOR || page == Screen.BACKUP || page == Screen.NEW_REPAIR || page == Screen.FINISH_ROOM) && editorBusy) return
        when (page) {
            Screen.QUICK, Screen.LAYOUTS, Screen.CALCULATORS, Screen.SHOPPING, Screen.BACKUP, Screen.SETTINGS -> open(Screen.ADVANCED)
            Screen.MANUAL -> open(Screen.valueOf(guideReturn))
            Screen.ROOM_EDITOR -> open(Screen.valueOf(roomEditReturn))
            Screen.FINISH_ROOM -> open(Screen.ROOMS)
            Screen.ROOMS -> open(if(designMode) Screen.DESIGN_PROJECTS else Screen.PROJECTS)
            Screen.PROJECT_SHOPPING -> open(Screen.valueOf(shoppingOrigin))
            Screen.TILES -> if(tileRoom != null) { tileRoom=null; open(Screen.valueOf(editorReturn)) } else open(Screen.valueOf(origin))
            Screen.FLOORING -> if(tileRoom != null) { tileRoom=null; open(Screen.valueOf(editorReturn)) } else open(Screen.valueOf(origin))
            Screen.PANELING -> open(Screen.QUICK)
            Screen.WALLPAPER -> if(tileRoom != null) { tileRoom=null; open(Screen.valueOf(editorReturn)) } else open(Screen.valueOf(origin))
            Screen.PAINT -> if(tileRoom != null) { tileRoom=null; open(Screen.valueOf(editorReturn)) } else open(Screen.valueOf(origin))
            else -> open(Screen.HOME)
        }
    }
    val adPlacement=when(page){Screen.HOME,Screen.ADVANCED,Screen.QUICK,Screen.CALCULATORS,Screen.LAYOUTS->fi.vladi.renovateit.ads.Placement.HOME;Screen.PROJECTS,Screen.DESIGN_PROJECTS,Screen.ROOMS,Screen.SHOPPING->fi.vladi.renovateit.ads.Placement.PROJECT_LIST;else->fi.vladi.renovateit.ads.Placement.EDITOR}
    MonetizationLifecycle(monetization,adPlacement,page.name,settings.chosen&&!premiumOpen&&!editorBusy&&!pdfBusy)
    if(premiumOpen)PremiumDialog(monetization){premiumOpen=false}
    val showBack=settings.chosen && page!=Screen.HOME
    val backBlocked=pdfBusy || marketBusy || (editorBusy && page in setOf(Screen.ROOM_EDITOR,Screen.BACKUP,Screen.NEW_REPAIR,Screen.FINISH_ROOM))
    val showProjectPdf=settings.chosen && selectedProject!=null && page in setOf(Screen.ROOMS,Screen.FINISH_ROOM)
    if(marketOpen&&selectedProject!=null&&loadedMarket!=null)ProjectMarketDialog(loadedMarket!!,close={marketOpen=false}){value->
        marketOpen=false;marketBusy=true
        val id=requireNotNull(selectedProject)
        scope.launch{try{repository.setMarket(id,value);loadedMarket=value}catch(e:CancellationException){throw e}catch(_:Exception){snackbar.showSnackbar(context.getString(R.string.project_currency_locked))}finally{marketBusy=false}}
    }
    BackHandler(enabled = showBack) { back() }
    Scaffold(
        containerColor=Color.Transparent,
        contentWindowInsets=WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if(showBack||monetization.bannerAllowed) Surface(color=MaterialTheme.colorScheme.surface.copy(alpha=.9f),tonalElevation=2.dp) {
                Column(Modifier.fillMaxWidth().windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                ).padding(horizontal=16.dp,vertical=4.dp)){
                    if(pdfBusy)LinearProgressIndicator(Modifier.fillMaxWidth())
                    if(monetization.bannerAllowed&&!monetization.checkout.adsBlocked&&adPlacement in setOf(fi.vladi.renovateit.ads.Placement.HOME,fi.vladi.renovateit.ads.Placement.PROJECT_LIST)&&!premiumOpen&&!editorBusy&&!pdfBusy)AdBanner(monetization)
                    if(showBack)Row(Modifier.fillMaxWidth(),horizontalArrangement=if(showProjectPdf)Arrangement.spacedBy(12.dp)else Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
                        RenovateBackButton(enabled=!backBlocked,onClick=::back,modifier=Modifier.widthIn(min=88.dp))
                        if(showProjectPdf)Button(enabled=!pdfBusy&&!editorBusy&&!marketBusy&&exportProject==null,onClick={
                            exportProject=selectedProject
                            pdfLauncher.launch("renovateit-project.pdf")
                        },modifier=Modifier.weight(1f)){Text(stringResource(if(pdfBusy)R.string.project_pdf_creating else R.string.create_project_pdf))}
                    }
                }
            }
        },
        topBar = {
            TopAppBar(title = { Text(stringResource(if (!settings.chosen) R.string.choose_language else page.title),
                    maxLines=2,overflow=TextOverflow.Ellipsis) },
                windowInsets=WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.surface.copy(alpha=0.88f)),
                actions={if(settings.chosen){CrownButton(monetization.paidOrDeveloperPremium,!backBlocked,monetization.trialStatus.days){premiumOpen=true}}},
                navigationIcon = {
                    if (showBack) RenovateBackButton(enabled=!backBlocked,onClick=::back)
                })
        }
    ) { padding ->
        CompositionLocalProvider(LocalProjectMarket provides activeMarket,LocalStoreCountry provides settings.storeCountry){
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            if(projectPage&&(loadedMarket==null||marketBusy)){if(marketFailed)Text(stringResource(R.string.operation_failed))else LinearProgressIndicator(Modifier.fillMaxWidth())}
            else {
            if(projectPage){
                if(page in setOf(Screen.ROOMS,Screen.FINISH_ROOM))TextButton(enabled=!editorBusy&&!pdfBusy,onClick={marketOpen=true}){Text(stringResource(R.string.project_market)+" · "+marketDisplay(activeMarket))}
                else Text(stringResource(R.string.project_currency)+" · "+activeMarket.currency,modifier=Modifier.padding(horizontal=12.dp))
            }
            Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.TopCenter){
            when (page) {
                Screen.HOME -> RepairHome({kind->designMode=false;newRepairKind=kind.name;open(Screen.NEW_REPAIR)}, {designMode=false;open(Screen.PROJECTS)}, {open(Screen.ADVANCED)}, {open(Screen.MATERIALS)}, {designMode=true;open(Screen.DESIGN_PROJECTS)})
                Screen.MATERIALS -> MaterialCatalogScreen(preferences){catalogBack[0]=it}
                Screen.ADVANCED -> Menu(listOf(Screen.QUICK, Screen.SHOPPING, Screen.BACKUP, Screen.SETTINGS)) { open(it) }
                Screen.NEW_REPAIR -> NewRepair(repository,settings.units,RoomKind.valueOf(newRepairKind),{editorBusy=it}) { projectId,roomId,projectName,roomName ->
                    selectedProject=projectId;selectedRoom=roomId;selectedName=projectName;selectedRoomName=roomName
                    open(Screen.FINISH_ROOM)
                }
                Screen.FINISH_ROOM -> selectedRoom?.let { id ->
                    FinishRoom(repository,id,selectedRoomName,settings.units,
                        editPlan={roomEditReturn=Screen.FINISH_ROOM.name;open(Screen.ROOM_EDITOR)},
                        onFinish={kind,surface,material,walls->
                            tileRoom=id;editorReturn=Screen.FINISH_ROOM.name;guidedSurface=surface;guidedFloor=material;guidedWalls=ArrayList(walls)
                            open(when(kind){"tiles"->Screen.TILES;"flooring"->Screen.FLOORING;"wallpaper"->Screen.WALLPAPER;else->Screen.PAINT})
                        },onShopping={shoppingOrigin=Screen.FINISH_ROOM.name;open(Screen.PROJECT_SHOPPING)},onBusy={editorBusy=it})
                }
                Screen.QUICK, Screen.CALCULATORS, Screen.LAYOUTS -> Menu(
                    listOf(Screen.TILES, Screen.FLOORING, Screen.WALLPAPER, Screen.PANELING, Screen.PAINT)
                ) { origin = page.name; tileRoom=null;guidedSurface=-1;guidedFloor="LAMINATE"; open(it) }
                Screen.BACKUP -> BackupScreen(repository,preferences,settings) { editorBusy=it }
                Screen.SETTINGS -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp).testTag("settingsList"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Text(stringResource(R.string.units), style = MaterialTheme.typography.titleLarge) }
                    items(UnitSystem.entries) { unit ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = settings.units == unit, onClick = { perform { preferences.setUnits(unit) } })
                            Text(stringResource(if (unit == UnitSystem.METRIC) R.string.metric else R.string.imperial))
                        }
                    }
                    item { HorizontalDivider(); Text(stringResource(R.string.choose_language)); LanguageDropdown(settings.language){tag->perform{preferences.chooseLanguage(tag)}} }
                    item { Text(stringResource(R.string.catalog_search_country)); StoreCountryChoice(settings.storeCountry){country->perform{preferences.setStoreCountry(country)}} }
                    item { PreferredNameSetting(settings.preferredName){name->perform{preferences.setPreferredName(name)}} }
                    item {
                        HorizontalDivider()
                        Button(onClick={premiumOpen=true},modifier=Modifier.fillMaxWidth()){
                            Text(if(monetization.trialStatus.active&&!monetization.paidOrDeveloperPremium)
                                stringResource(R.string.premium_trial_days,monetization.trialStatus.days)
                            else stringResource(if(monetization.paidOrDeveloperPremium)R.string.premium_active else R.string.premium_buy))
                        }
                        val uri = androidx.compose.ui.platform.LocalUriHandler.current
                        if(BuildConfig.PREMIUM_CHECKOUT_ENABLED) OutlinedButton(
                            onClick={runCatching{uri.openUri("https://play.google.com/store/account/subscriptions")}.onFailure{error=true}},
                            modifier=Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.premium_manage_subscription)) }
                        OutlinedButton(
                            onClick = {
                                runCatching { uri.openUri(RenovateLegal.PRIVACY_POLICY) }
                                    .onFailure { error = true }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.privacy_policy_link)) }
                        if(monetization.privacyRequired)OutlinedButton(onClick={monetization.privacyOptions()},modifier=Modifier.fillMaxWidth()){
                            Text(stringResource(R.string.ad_privacy))
                        }
                        OutlinedButton(onClick={guideReturn=Screen.SETTINGS.name;open(Screen.MANUAL)},modifier=Modifier.fillMaxWidth()){
                            Text(stringResource(R.string.guide_read))
                        }
                        HorizontalDivider(Modifier.padding(top = 8.dp))
                        TextButton(
                            onClick = {
                                runCatching { uri.openUri("https://vladi.fi/") }
                                    .onFailure { error = true }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("settingsBrandWebsite")
                        ) {
                            Text(
                                "VLADI Mobile Tools & Vision · vladi.fi",
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
                Screen.PROJECTS, Screen.DESIGN_PROJECTS -> Projects(repository, onOpen = { id, name ->
                    selectedProject = id; selectedName = name; open(Screen.ROOMS)
                }, onError = { error = true })
                Screen.SHOPPING -> ShoppingProjects(repository) { id,name -> selectedProject=id;selectedName=name;shoppingOrigin=Screen.SHOPPING.name;open(Screen.PROJECT_SHOPPING) }
                Screen.PROJECT_SHOPPING -> selectedProject?.let { ProjectShopping(repository,it,settings.units) }
                Screen.ROOMS -> {
                    val id = selectedProject
                    if (id != null) Rooms(repository, id, selectedName, settings.units, onOpen = { roomId, name -> selectedRoom = roomId; selectedRoomName = name; if(designMode){roomEditReturn=Screen.ROOMS.name;open(Screen.ROOM_EDITOR)}else open(Screen.FINISH_ROOM) }, onError = { error = true }, onShopping = { shoppingOrigin=Screen.ROOMS.name;open(Screen.PROJECT_SHOPPING) })
                    else Text(stringResource(R.string.operation_failed))
                }
                Screen.ROOM_EDITOR -> {
                    val id = selectedRoom
                    if (id != null) RoomEditor(repository, id, selectedRoomName, settings.units, { editorBusy = it }, { tileRoom=id;editorReturn=Screen.ROOM_EDITOR.name;guidedSurface=-1;open(Screen.TILES) }, { tileRoom=id;editorReturn=Screen.ROOM_EDITOR.name;guidedFloor="LAMINATE";open(Screen.FLOORING) }, { tileRoom=id;editorReturn=Screen.ROOM_EDITOR.name;guidedSurface=-1;open(Screen.WALLPAPER) }, { tileRoom=id;editorReturn=Screen.ROOM_EDITOR.name;guidedSurface=-1;open(Screen.PAINT) })
                    else Text(stringResource(R.string.operation_failed))
                }
                Screen.TILES -> TileEditor(repository,tileRoom,settings.units,if(editorReturn==Screen.FINISH_ROOM.name)guidedSurface else -1,if(editorReturn==Screen.FINISH_ROOM.name)guidedWalls else emptyList())
                Screen.FLOORING -> FlooringEditor(repository,tileRoom,settings.units,guidedFloor)
                Screen.WALLPAPER -> WallpaperEditor(repository,tileRoom,settings.units,if(tileRoom!=null&&editorReturn==Screen.FINISH_ROOM.name)guidedSurface else -1,if(editorReturn==Screen.FINISH_ROOM.name)guidedWalls else emptyList())
                Screen.PANELING -> QuickPanelCalculator(settings.units)
                Screen.PAINT -> PaintingEditor(repository,tileRoom,settings.units,if(tileRoom!=null&&editorReturn==Screen.FINISH_ROOM.name)guidedSurface else null,if(editorReturn==Screen.FINISH_ROOM.name)guidedWalls else emptyList())
                Screen.MANUAL -> UserGuide(settings.language)
                else -> Text(stringResource(R.string.coming_soon), Modifier.padding(24.dp))
            }
            }
            }
        }
        }
    }
}

@Composable private fun LanguageFlag(tag:String){
    val flag=when(tag){"en"->R.drawable.flag_en;"fi"->R.drawable.flag_fi;"ru"->R.drawable.flag_ru;"et"->R.drawable.flag_et;"sv"->R.drawable.flag_sv;"nb"->R.drawable.flag_nb;"da"->R.drawable.flag_da;"de"->R.drawable.flag_de;"fr"->R.drawable.flag_fr;"es"->R.drawable.flag_es;"it"->R.drawable.flag_it;"pl"->R.drawable.flag_pl;"lt"->R.drawable.flag_lt;"lv"->R.drawable.flag_lv;"nl"->R.drawable.flag_nl;"pt"->R.drawable.flag_pt;"cs"->R.drawable.flag_cs;"sk"->R.drawable.flag_sk;"hu"->R.drawable.flag_hu;"ro"->R.drawable.flag_ro;"bg"->R.drawable.flag_bg;"hr"->R.drawable.flag_hr;"sl"->R.drawable.flag_sl;"el"->R.drawable.flag_el;"uk"->R.drawable.flag_uk;else->R.drawable.flag_en}
    Image(painterResource(flag),contentDescription=null,modifier=Modifier.size(30.dp,20.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun LanguageDropdown(selected:String,onSelect:(String)->Unit){
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded=expanded,onExpandedChange={expanded=it},modifier=Modifier.fillMaxWidth()){
        OutlinedTextField(
            value=SettingsRepository.languages[selected]?:SettingsRepository.languages.getValue("en"),
            onValueChange={},readOnly=true,singleLine=true,
            leadingIcon={LanguageFlag(selected)},
            trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(expanded=expanded)},
            modifier=Modifier.menuAnchor().fillMaxWidth()
        )
        ExposedDropdownMenu(expanded=expanded,onDismissRequest={expanded=false},modifier=Modifier.heightIn(max=320.dp)){
            for((tag,name) in SettingsRepository.languages){
                DropdownMenuItem(
                    text={Text(name)},
                    leadingIcon={LanguageFlag(tag)},
                    trailingIcon={if(tag==selected)Text("✓")},
                    onClick={expanded=false;onSelect(tag)}
                )
            }
        }
    }
}

@Composable private fun Menu(entries: List<Screen>, onSelect: (Screen) -> Unit) {
    LazyVerticalGrid(columns=GridCells.Adaptive(220.dp),modifier=Modifier.fillMaxSize().padding(16.dp).testTag("toolMenu"),verticalArrangement=Arrangement.spacedBy(12.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        items(entries, key = { it.name }) { item ->
            ElevatedCard(onClick = { onSelect(item) }, modifier = Modifier.fillMaxWidth().testTag("toolMenu_${item.name}")) {
                Text(stringResource(item.title), Modifier.padding(24.dp), style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}
@Composable private fun Projects(repository: ProjectRepository, onOpen: (String, String) -> Unit, onError: () -> Unit) {
    val projects by repository.projects.collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    var copying by rememberSaveable { mutableStateOf<String?>(null) }
    var asTemplate by rememberSaveable { mutableStateOf(false) }
    fun perform(action: suspend () -> Unit) {
        scope.launch { try { action() } catch (e: CancellationException) { throw e } catch (_: Exception) { onError() } }
    }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Button(onClick = { name = ""; editing = "" }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.new_project)) } }
        if (projects.isEmpty()) item { Text(stringResource(R.string.no_projects)) }
        items(projects, key = { it.id }) { project ->
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    TextButton(onClick = { onOpen(project.id, project.name) }) {
                        Text(project.name, style = MaterialTheme.typography.titleLarge)
                    }
                    if(project.template) Text(stringResource(R.string.shop_template))
                    Row {
                        TextButton(onClick = { name = project.name; editing = project.id }) { Text(stringResource(R.string.rename)) }
                        TextButton(onClick = { deleting = project.id }) { Text(stringResource(R.string.delete)) }
                    }
                    Row {
                        TextButton(onClick={name=project.name;copying=project.id;asTemplate=false}){Text(stringResource(R.string.shop_copy))}
                        if(!project.template)TextButton(onClick={name=project.name;copying=project.id;asTemplate=true}){Text(stringResource(R.string.shop_template))}
                    }
                }
            }
        }
    }
    copying?.let { id -> NameDialog(name,{name=it},{copying=null},{val n=name;copying=null;perform{repository.duplicateProject(id,n,asTemplate)}}) }
    editing?.let { id ->
        NameDialog(name, { name = it }, { editing = null }, {
            val value = name.trim()
            editing = null
            perform { if (id.isEmpty()) repository.create(value) else repository.rename(id, value) }
        })
    }
    deleting?.let { id ->
        DeleteDialog({ deleting = null }, { deleting = null; perform { repository.delete(id) } })
    }
}
@Composable private fun Rooms(repository: ProjectRepository, id: String, projectName: String, units: UnitSystem, onOpen: (String, String) -> Unit, onError: () -> Unit, onShopping:()->Unit) {
    var combined by remember(id){mutableStateOf(false)}
    val flow = remember(id) { repository.rooms(id) }
    val rooms by flow.collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    var adding by rememberSaveable { mutableStateOf(false) }
    var newKind by rememberSaveable { mutableStateOf(RoomKind.OTHER.name) }
    var name by rememberSaveable { mutableStateOf("") }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    var copying by rememberSaveable { mutableStateOf<String?>(null) }
    var asTemplate by rememberSaveable { mutableStateOf(false) }
    fun perform(action: suspend () -> Unit) {
        scope.launch { try { action() } catch (e: CancellationException) { throw e } catch (_: Exception) { onError() } }
    }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text(projectName, style = MaterialTheme.typography.titleLarge) }
        item { OutlinedButton(onClick={combined=true},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.combined_plan))} }
        item { Button(onClick=onShopping,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.shopping))} }
        item { Button(onClick = { name = ""; newKind=RoomKind.OTHER.name; adding = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.new_room)) } }
        if (rooms.isEmpty()) item { Text(stringResource(R.string.no_rooms)) }
        items(rooms, key = { it.id }) { room ->
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    TextButton(onClick = { onOpen(room.id, room.name) }) { Text(room.name) }
                    Row {
                        TextButton(onClick={name=room.name;copying=room.id;asTemplate=false}){Text(stringResource(R.string.shop_copy))}
                        TextButton(onClick={name=room.name;copying=room.id;asTemplate=true}){Text(stringResource(R.string.rename))}
                        TextButton(onClick={deleting=room.id}){Text(stringResource(R.string.delete))}
                    }
                    HistoryButton(repository,room.id,onError)
                }
            }
        }
    }
    if(combined)CombinedPlanDialog(repository,id,units,{combined=false})
    copying?.let { rid -> NameDialog(name,{name=it},{copying=null},{val n=name;copying=null;perform{if(asTemplate)repository.renameRoom(rid,n)else repository.duplicateRoom(rid,id,n)}}) }
    if(adding)AlertDialog(onDismissRequest={adding=false},title={Text(stringResource(R.string.new_room))},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            RoomKindDropdown(RoomKind.valueOf(newKind),true){kind,label->newKind=kind.name;name=if(kind==RoomKind.OTHER)"" else label}
            OutlinedTextField(name,{name=it},label={Text(stringResource(R.string.name))},singleLine=true)
        }
    },confirmButton={TextButton(enabled=name.isNotBlank()&&name.trim().length<=120,onClick={
        val value=name.trim();val kind=RoomKind.valueOf(newKind);adding=false;perform{repository.addRoom(id,value,kind)}
    }){Text(stringResource(R.string.save))}},dismissButton={TextButton(onClick={adding=false}){Text(stringResource(R.string.cancel))}})
    deleting?.let { roomId -> DeleteDialog({ deleting = null }, { deleting = null; perform { repository.deleteRoom(roomId) } }) }
}
@Composable private fun NameDialog(value: String, onChange: (String) -> Unit, onDismiss: () -> Unit, onSave: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.name)) },
        text = { OutlinedTextField(value, onChange, singleLine = true, label = { Text(stringResource(R.string.name)) }) },
        confirmButton = { TextButton(onClick = onSave, enabled = value.isNotBlank() && value.trim().length <= 120) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}
@Composable private fun DeleteDialog(onDismiss: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.delete)) },
        text = { Text(stringResource(R.string.delete_confirm)) },
        confirmButton = { TextButton(onClick = onDelete) { Text(stringResource(R.string.delete)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}
