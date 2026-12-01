# Permanent signing key (RenovateIt only)

Expected package: fi.vladi.renovateit; alias renovateit; JKS.
SHA-1: 23:D2:03:E5:6E:50:61:73:05:92:80:5C:B1:9B:32:B8:84:1B:6E:5B
SHA-256: 3E:D4:9A:44:B0:5C:30:54:C6:C5:29:D9:CD:ED:39:9C:BB:50:59:12:AB:C7:C0:F4:30:A1:CE:AD:3C:B6:5E:12

Keep the original JKS and passwords in a secure backup. Never commit or share the private key in chat. Repository Actions secrets (set from the owner's trusted device):
- RENOVATE_KEYSTORE_BASE64
- RENOVATE_KEYSTORE_PASSWORD
- RENOVATE_KEY_PASSWORD
- RENOVATE_KEY_ALIAS (value: renovateit)

From Termux with authenticated GitHub CLI:
```sh
base64 -w 0 ~/keys/renovateit.jks | gh secret set RENOVATE_KEYSTORE_BASE64 -R vladvastsenko/renovateit
gh secret set RENOVATE_KEYSTORE_PASSWORD -R vladvastsenko/renovateit
gh secret set RENOVATE_KEY_PASSWORD -R vladvastsenko/renovateit
printf %s renovateit | gh secret set RENOVATE_KEY_ALIAS -R vladvastsenko/renovateit
```
Enter the appropriate passwords in the interactive prompts. No secret values should appear in shell history or logs. Run the signed test workflow manually only after the secrets are present. It verifies both certificate fingerprints and the application ID before uploading the APK; test ads only, payment disabled. CI continues to use the standard unsigned/debug configuration and never consumes signing secrets. If an earlier installed APK was signed by a different key, back up projects/ZIP before uninstalling it. Google Play App Signing may use another certificate; add its fingerprints to Firebase when published.

The Firebase client values in Gradle are from the supplied google-services.json and used by the existing programmatic named-app initialization. The Gradle Google services plugin is intentionally not applied, to avoid auto-initializing Firebase for ordinary free and developer builds. The copied JSON is retained as a reference and does not change this initialization strategy.

The Verify signing credentials workflow checks all four repository secrets, confirms that the private key password can be used to sign a certificate request, and compares the public certificate SHA-1 and SHA-256 to the registered values without building an APK. It runs only on main when its own workflow is changed, or on manual dispatch. Secrets and the temporary certificate request are never uploaded.
