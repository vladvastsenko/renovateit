# Advertising and Premium

RenovateIt has its own AdMob app and two ad units configured. Release builds use the real ad units; ordinary debug builds use Google's test ad units with the actual app ID so the app-specific UMP message can be tested. The separate developer build uses Google's sample application ID and test units. Checkout remains disabled by default. All renovation features are free and available locally.

## Ad configuration
The supplied public identifiers are configured in `app/build.gradle.kts`:

| Placement | Identifier |
| --- | --- |
| App | `ca-app-pub-5274592019802045~4784373952` |
| RenovateIt_Banner | `ca-app-pub-5274592019802045/6825368883` |
| RenovateIt_Interstitial | `ca-app-pub-5274592019802045/3267278159` |

Use `-PrenovateAds=false` to disable advertising in a normal build. The optional Gradle properties `renovateAdAppId`, `renovateBannerId` and `renovateInterstitialId` can override the defaults. The build rejects malformed or duplicated units and mismatched publisher IDs. No IDs from Tarkastus are reused. Before distributing a release, publish the European regulations message for RenovateIt in AdMob Privacy & messaging, enter the privacy policy URL, review disclosures and test consent and both ad placements on a real device. Do not test by clicking real ads.

UMP refreshes the current session before requesting ads. If consent is unavailable, the app requests no ads. Privacy options are available when UMP requires them. The banner is in the bottom bar on home/menu/project-list screens only; never in a calculation, material editor, room editor, export, backup or Premium dialog. Interstitial debt is earned after five successful user-requested calculations or PDF exports across all editors, including standalone waterproofing and both project PDF paths. The counter persists across restarts. An owed ad may show only after navigation to a safe screen, within an eight-second window and no more frequently than every five minutes; failed, unavailable or offline ads do not consume debt. Startup, editing, privacy choices and Premium suppress ads. No ad is required for a feature.

## Private developer build
`gradle -PdeveloperTest=true :app:assembleDebug` builds an explicitly opted-in debug variant with independent package `fi.vladi.renovateit.dev`; only this APK has Free/Premium test controls. Do not distribute it as a production APK. It uses Google's test ad-unit IDs, not production impressions. Ordinary debug and all release variants have no developer override. Debug builds never use the live banner/interstitial ad units. The test switch is not an entitlement and never touches Firebase. UMP still gates SDK requests; availability of real consent messages/test ads must be checked on a device.

## Paid registration
See premium-server/README.md. Real checkout is disabled unless explicitly enabled with its separate Firebase and Play configuration. The prototype uses a monthly subscription SKU pending product/price approval. The production flag must remain off until end-to-end testing, account deletion, subscription reconciliation and purchase recovery have been verified end to end. A paid purchase being checked or registered suppresses ads even before the golden crown is granted. No anonymous account is created.

Privacy: https://vladi.fi/renovateit/privacy/
Terms: https://vladi.fi/renovateit/terms/

## Private signed advertising test APK
Use the separate `Build private ad and Premium test APK` workflow. It signs `fi.vladi.renovateit.dev` using the verified RenovateIt certificate, with Google sample app/test ad units, no checkout and no Firebase account. It is not for release or Play distribution. Tap the crown and select Free or Premium; the selection survives process restarts in this separate package. Premium clears pending ad debt and removes banners; returning to Free starts a fresh count. Interstitials preload in safe Free screens after UMP permission, but can show only after a fifth successful event and safe navigation, subject to the five-minute cooldown. A real device with network and UMP permission is required to see an actual test ad. The normal signed APK is still needed for a separate app-specific production UMP test; the private build does not verify that production message or paid entitlement.
