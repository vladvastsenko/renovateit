package fi.vladi.renovateit.settings
import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore("renovateit_settings")
enum class UnitSystem { METRIC, IMPERIAL }
data class UserSettings(val language: String = "en", val chosen: Boolean = false, val units: UnitSystem = UnitSystem.METRIC)
class SettingsRepository(context: Context) {
    private val store = context.applicationContext.settingsStore
    companion object {
        val languages = linkedMapOf("en" to "English", "fi" to "Suomi", "ru" to "Русский",
            "et" to "Eesti", "sv" to "Svenska", "nb" to "Norsk", "da" to "Dansk",
            "de" to "Deutsch", "fr" to "Français", "es" to "Español", "it" to "Italiano",
            "pl" to "Polski", "lt" to "Lietuvių", "lv" to "Latviešu")
        private val LANG = stringPreferencesKey("language")
        private val CHOSEN = booleanPreferencesKey("chosen")
        private val UNITS = stringPreferencesKey("units")
    }
    val settings = store.data.map { p ->
        UserSettings(p[LANG]?.takeIf { it in languages } ?: "en", p[CHOSEN] ?: false,
            UnitSystem.entries.firstOrNull { it.name == p[UNITS] } ?: UnitSystem.METRIC)
    }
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
