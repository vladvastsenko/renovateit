# RenovateIt Play submission checklist

Candidate: `fi.vladi.renovateit`, target API 36, minimum API 26. The first candidate checked here is the app with its existing UMP-gated AdMob placements and with checkout, account creation and developer overrides off. Local renovation features remain free, offline and do not require a login. Do not list paid features as available before they are enabled and reviewed. Do not deploy Firebase or change its billing plan to prepare this candidate.

## Before upload

- Run **RenovateIt Play bundle readiness**. It builds an unsigned release AAB, validates the merged manifest and checks 64-bit/16 KB compatibility at the bundle and native-library levels. Install a Play-generated build on Android 16 and a device using 16 KB pages; verify startup, the chosen language, offline planning, camera, barcode scanning, store import, project and backup restoration. CI's cold-start test uses a debug emulator build and cannot replace this.
- Agree the upload key and Play App Signing certificate in the owner’s Console. Preserve the package ID. Check the highest versionCode already uploaded to Play before assigning the upload version. Build and verify the signed AAB privately with the approved upload key. Keep signing keys out of Git and do not use the test APK as a Play artifact.
- Prepare the listing for adult/general-purpose renovation planning in the Console: screenshots from the actual candidate, description, support contact, content-rating questionnaire, target audience, ads declaration, app-access declaration and Data safety. Core features do not require login in the checkout-off candidate.
- Public landing page: https://vladi.fi/renovateit/ . Public privacy policy: https://vladi.fi/renovateit/privacy/ . Terms: https://vladi.fi/renovateit/terms/ . Confirm each remains reachable anonymously over HTTPS. Store listing developer identity and policy identity must agree.
- AdMob: verify the app uses its own IDs, associate the Play listing in AdMob, check app-ads.txt, publish the applicable European privacy message and test consent/withdrawal with test advertising. Confirm live placements only when ready; do not generate or click live impressions while testing.
- Owner completes account verification, any applicable trader-status declaration and the test track required by the actual account. Do not submit a release or publish without owner approval.

## Data safety worksheet (checkout-off candidate, not a declaration)

| Feature | What needs review |
| --- | --- |
| Local projects, materials, plans, photos and results | Stored on the device. Confirm no automatic project upload. Android file picker/share actions can send copies to a provider or recipient explicitly chosen by the user. |
| Camera and images | Camera for chosen capture or barcode workflows, system picker for user-selected images. No broad photo/storage grants. On-device text recognition; check the exact ML Kit SDK's diagnostics disclosure, even with no image upload. |
| Online product import and WebView | User-selected network searches, URLs/product identifiers and technical connection data go to search and retailer services. Determine what is required in the form for each path; do not declare the entire app network-free. |
| Google Mobile Ads and UMP | Check the exact SDK versions and enabled flags. Review IP-derived approximate location, app interactions, diagnostic data, advertising/app-set identifiers, sharing, purposes and advertising ID. Verify regional consent policy and ability to revisit choices. |
| Premium accounts and purchases | Not active in this candidate. If enabled later, re-review Play Billing, subscription terms and cancellation, account deletion in-app and by web link, Firebase/App Check data and server-side retention, plus purchase/restore with Play's test track. |

References: [target API](https://support.google.com/googleplay/android-developer/answer/11926878), [16 KB](https://developer.android.com/guide/practices/page-sizes), [Data safety](https://support.google.com/googleplay/android-developer/answer/10787469), [User Data](https://support.google.com/googleplay/android-developer/answer/10144311), [Google Mobile Ads disclosures](https://developers.google.com/admob/android/privacy/play-data-disclosure), [UMP](https://developers.google.com/admob/android/privacy), [account deletion](https://support.google.com/googleplay/android-developer/answer/13327111).
