package fi.vladi.renovateit

import android.app.Application
import fi.vladi.renovateit.database.ProjectDatabase
import fi.vladi.renovateit.database.ProjectRepository
import fi.vladi.renovateit.settings.SettingsRepository

class RenovateApplication : Application() {
    private val db by lazy { ProjectDatabase.open(this) }
    val projects by lazy { ProjectRepository(db.projects()) }
    val settings by lazy { SettingsRepository(this) }
    internal val installationTrial by lazy { RenovateTrial(this) }
    internal val adProgress by lazy{BalancedInterstitial(this)}
    @Volatile internal var adFree=false
    internal fun completedAdEvent(){if(!adFree) adProgress.completed()}
}
