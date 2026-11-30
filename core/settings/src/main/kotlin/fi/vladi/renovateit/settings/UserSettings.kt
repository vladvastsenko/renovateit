package fi.vladi.renovateit.settings
import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import fi.vladi.renovateit.math.CatalogMaterial
import fi.vladi.renovateit.math.CatalogCodec

private val Context.settingsStore by preferencesDataStore("renovateit_settings")
enum class UnitSystem { METRIC, IMPERIAL }
data class UserSettings(val language: String = "en", val chosen: Boolean = false, val units: UnitSystem = UnitSystem.METRIC, val guideDismissed:Boolean=false)
class SettingsRepository internal constructor(private val store:androidx.datastore.core.DataStore<Preferences>) {
    constructor(context:Context):this(context.applicationContext.settingsStore)
    companion object {
        val languages = linkedMapOf("en" to "English", "fi" to "Suomi", "ru" to "Русский",
            "et" to "Eesti", "sv" to "Svenska", "nb" to "Norsk", "da" to "Dansk",
            "de" to "Deutsch", "fr" to "Français", "es" to "Español", "it" to "Italiano",
            "pl" to "Polski", "lt" to "Lietuvių", "lv" to "Latviešu")
        private val LANG = stringPreferencesKey("language")
        private val CHOSEN = booleanPreferencesKey("chosen")
        private val UNITS = stringPreferencesKey("units")
        private val GUIDE = booleanPreferencesKey("guide_dismissed")
        private val CATALOG = stringPreferencesKey("material_catalog")
    }
    val settings = store.data.map { p ->
        UserSettings(p[LANG]?.takeIf { it in languages } ?: "en", p[CHOSEN] ?: false,
            UnitSystem.entries.firstOrNull { it.name == p[UNITS] } ?: UnitSystem.METRIC, p[GUIDE] ?: false)
    }
    val materials=store.data.map{CatalogCodec.decode(it[CATALOG].orEmpty())}
    suspend fun catalogSnapshot()=materials.first()
    suspend fun saveMaterial(value:CatalogMaterial){
        store.edit{p->val old=CatalogCodec.decode(p[CATALOG].orEmpty());p[CATALOG]=CatalogCodec.encode(old.filter{it.id!=value.id}+value)}
    }
    suspend fun deleteMaterial(id:String){
        store.edit{p->p[CATALOG]=CatalogCodec.encode(CatalogCodec.decode(p[CATALOG].orEmpty()).filter{it.id!=id})}
    }
    suspend fun mergeMaterials(values:List<CatalogMaterial>){
        store.edit{p->p[CATALOG]=CatalogCodec.encode(CatalogCodec.merge(CatalogCodec.decode(p[CATALOG].orEmpty()),values))}
    }
    suspend fun dismissGuide(){store.edit{it[GUIDE]=true}}
    suspend fun chooseLanguage(tag: String) {
        require(tag in languages)
        store.edit { it[LANG] = tag; it[CHOSEN] = true }
    }
    suspend fun restore(value:UserSettings){
        require(value.language in languages)
        store.edit{it[LANG]=value.language;it[CHOSEN]=value.chosen;it[UNITS]=value.units.name}
    }
    suspend fun setUnits(units: UnitSystem) { store.edit { it[UNITS] = units.name } }
}
