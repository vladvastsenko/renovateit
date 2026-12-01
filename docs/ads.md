# Advertising and Premium

The default Android build has no real AdMob identifiers and will not request ads or start checkout. SDKs are compiled in; the manifest uses Google's sample application ID with delayed measurement initialization. All renovation features are free and available locally.

## Ad configuration
Set Gradle properties `renovateAds=true`, `renovateAdAppId`, `renovateBannerId`, `renovateInterstitialId` to the actual app and ad-unit IDs. The build rejects missing/malformed IDs or identical banner/interstitial IDs. No IDs from Tarkastus are reused. Only enable production ads after configuring UMP messages and reviewing data disclosures, and verify on a real device.

UMP refreshes the current session before requesting ads. If consent is unavailable, the app requests no ads. Privacy options are available when UMP requires them. The banner is in the bottom bar on home/menu/project-list screens only; never in a calculation, material editor, room editor, export, backup or Premium dialog. Interstitial debt is earned after five successful user-requested calculations or PDF exports across all editors, including standalone waterproofing and both project PDF paths. The counter persists across restarts. An owed ad may show only after navigation to a safe screen, within an eight-second window and no more frequently than every five minutes; failed, unavailable or offline ads do not consume debt. Startup, editing, privacy choices and Premium suppress ads. No ad is required for a feature.

## Private developer build
`gradle -PdeveloperTest=true :app:assembleDebug` builds an explicitly opted-in debug variant with independent package `fi.vladi.renovateit.dev`; only this APK has Free/Premium test controls. Do not distribute it as a production APK. It uses Google's test ad-unit IDs, not production impressions. The default debug and all release variants have no developer override. The test switch is not an entitlement and never touches Firebase. UMP still gates SDK requests; availability of real consent messages/test ads must be checked on a device.

## Paid registration
See premium-server/README.md. Real checkout is disabled unless explicitly enabled with its separate Firebase and Play configuration. The prototype uses a monthly subscription SKU pending product/price approval. The production flag must remain off until end-to-end testing, account deletion, subscription reconciliation and purchase recovery have been verified end to end. A paid purchase being checked or registered suppresses ads even before the golden crown is granted. No anonymous account is created.

Privacy: https://vladi.fi/renovateit/privacy/
Terms: https://vladi.fi/renovateit/terms/
