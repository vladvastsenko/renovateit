# Expansion to 25 languages

Target additions: nl, pt (European Portuguese), cs, sk, hu, ro, bg, hr, sl, el, uk.
The existing 14 languages remain active. Draft resources in pending/ are not
packaged in the app until complete. This first batch covers strings.xml and
personal_greeting.xml (43 keys per locale, 473 translated entries). Technical
terminology and translations require review before release.

Next: translate the remaining default resource files; validate all names,
format arguments, XML escaping and Android compilation. Then move completed
resources into app/src/main/res, update SettingsRepository.languages,
LanguageDropdown/flags, locales_config.xml, tools/check_translations.py,
backup language validation and tests. Verify onboarding, Settings, PDFs,
manual and long strings on phone/tablet. Never activate an incomplete locale.

Second batch: 935 translated entries across 10 resource files in all 11 target locales (equipment, combined plan, partition, technical printing, paneling, overview PDF, room geometry, gestures, shape dimensions and opening manager). Total staged: 1408 entries. Still not active; technical review and remaining resources required.

Third batch: 836 translated entries across 9 resource files for tile layouts and floor coverings. Total staged: 2244 entries, 21 of 82 resource files per target language. Pending locales remain disabled.

Fourth batch: 682 translated entries across 7 resource files for wallpaper and painting calculators. Total staged: 2926 entries, 28 of 82 resource files per target language. Pending locales remain disabled.

Fifth batch: 440 translated entries across 9 resource files for wet-room waterproofing, grout, material estimates and room types. Source manufacturer names and numerical limits retained (translated, not independently revalidated). Total staged: 3366 entries, 37 of 82 resource files per target language. Pending locales remain disabled.

Sixth batch: 671 translated entries across 17 resource files for personal materials, manufacturer catalogs, barcode and label capture, online product import, palettes and retail search. Total staged: 4037 entries, 54 of 82 resource files per target language. Pending locales remain disabled.

Seventh batch: 957 translated entries across 14 resource files for shopping, retail capture, backups, Premium checkout/account, privacy and project currency. Existing payment and backup behavior unchanged; translations mirror the source text. Total staged: 4994 entries, 68 of 82 resource files per target language. Pending locales remain disabled.

Eighth batch: 946 translated entries across the last 14 resource files for guides, photo plan, room helpers and auxiliary actions. Total staged: 5940 entries, 82 of 82 resource files per target language. Activation requires key/format parity checks and Android build validation.

Activation: all eleven completed resource directories are now included in the application, with native language names, vector flag icons, Android locale configuration and a shared 25-language registry for settings and backup validation. Flag emblems are simplified at small icon scale. Translation parity and Android CI are required before release. Older app versions may reject backups made with the new language identifiers. The pending copy is retained until validation completes.
