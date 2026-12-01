# RenovateIt Premium (not deployed)

Provisional Google Play product: `renovateit_premium`, subscription base plan `monthly`. No price is hardcoded; the price and final product type must be agreed before checkout is enabled. The backend is independent of both Tarkastus projects. Use a separate Firebase project, Google Play service account and Android application registration for `fi.vladi.renovateit`.

- Free users must not invoke Firebase Authentication or create anonymous users.
- Play checkout uses a random local session hash, not a Firebase user. The callable checks App Check, package, subscription, plan, state, expiry and account binding with the Play API. It reserves a purchase claim transactionally, acknowledges the purchase, and returns a permit. The paid user can then create a Google or email account. No client-side boolean is an entitlement.
- Email registration is server-side; sign in and confirm email before server verification. Google identity is verified server-side and existing accounts are found by provider subject, not email. Deploy the Identity Platform blocking trigger before enabling client checkout.
- Firestore claims/permits are server-only. Configure rules, App Check Play Integrity, OAuth audience, least-privilege Play API access, quota/rate limits and retention. Never commit credentials.
- Preserve the local registration session across interruptions. Recovery of a paid purchase after uninstall before account creation, subscription replacement, RTDN reconciliation, expired/revoked access, account deletion/claim retention and end-to-end testing still require implementation and deployment validation. Do not enable production checkout until these are verified.
- npm install && npm test. No server deployment is performed by CI.
