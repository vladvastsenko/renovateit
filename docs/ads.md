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
Checkout is enabled only on the dedicated candidate and uses the Google Play product and plan documented below; price still requires approval. The production flag must remain off until end-to-end testing, account deletion, subscription reconciliation and purchase recovery have been verified end to end. A paid purchase being checked or registered suppresses ads even before the golden crown is granted. No anonymous account is created.

Privacy: https://vladi.fi/renovateit/privacy/
Terms: https://vladi.fi/renovateit/terms/

## Private signed advertising test APK
Use the separate `Build private ad and Premium test APK` workflow. It signs `fi.vladi.renovateit.dev` using the verified RenovateIt certificate, with Google sample app/test ad units, no checkout and no Firebase account. It is not for release or Play distribution. Tap the crown and select Free or Premium; the selection survives process restarts in this separate package. Premium clears pending ad debt and removes banners; returning to Free starts a fresh count. Interstitials preload in safe Free screens after UMP permission, but can show only after a fifth successful event and safe navigation, subject to the five-minute cooldown. A real device with network and UMP permission is required to see an actual test ad. The normal signed APK is still needed for a separate app-specific production UMP test; the private build does not verify that production message or paid entitlement.


### Google Play Premium (no account)
The Android client uses Google Play Billing for `renovateit_premium` and the `monthly` base plan. An active unsuspended payment must already be acknowledged, or be acknowledged successfully, before ads are removed. A pending payment does not grant Premium; restoration queries the user's current Play purchases without creating an account or collecting email. All tools stay free. The local seven-day ad-free trial remains independent and cannot trigger auto-renewal. The old Firebase backend under `premium-server/` is historical, not used or deployed by this build; no Firebase Auth, Functions or App Check dependencies are packaged. A short in-memory grace period during connection errors is not a permanent entitlement and does not survive process loss.

The signed candidate flag `premiumCheckout=true` enables the Play checkout. Before production, configure an approved price and availability for the `monthly` base plan, update the public privacy/terms copy to reflect the actual shipping build, and test a Play license-tester purchase, pending/acknowledgment, restoration with the same Play account, and inactive/revoked access. Do not mark the candidate live based only on local or emulator tests. For this low-stakes ad-free entitlement the release uses the client-only path; Google recommends secure server-side verification for stronger protection.
