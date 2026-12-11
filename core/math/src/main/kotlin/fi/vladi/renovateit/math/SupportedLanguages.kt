package fi.vladi.renovateit.math

/** Single source of truth for supported user-selected and archived locales. */
object SupportedLanguages {
    val names: Map<String,String> = linkedMapOf(
        "en" to "English",
        "fi" to "Suomi",
        "ru" to "Русский",
        "et" to "Eesti",
        "sv" to "Svenska",
        "nb" to "Norsk",
        "da" to "Dansk",
        "de" to "Deutsch",
        "fr" to "Français",
        "es" to "Español",
        "it" to "Italiano",
        "pl" to "Polski",
        "lt" to "Lietuvių",
        "lv" to "Latviešu",
        "nl" to "Nederlands",
        "pt" to "Português",
        "cs" to "Čeština",
        "sk" to "Slovenčina",
        "hu" to "Magyar",
        "ro" to "Română",
        "bg" to "Български",
        "hr" to "Hrvatski",
        "sl" to "Slovenščina",
        "el" to "Ελληνικά",
        "uk" to "Українська"
    )
    val tags: Set<String> get() = names.keys
}
