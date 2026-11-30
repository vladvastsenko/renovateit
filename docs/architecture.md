# Foundation architecture

The app module owns navigation and Compose UI. Core math is JVM-only and has no Android dependency. Database and settings are independent Android libraries. Future geometry, optimization, export and calculator feature modules must remain separately testable and consume immutable calculation results. Room has no destructive migration fallback. Room schemas 1 and 2 are captured from successful KSP runs and committed. Migration 1→2 is explicit and non-destructive; instrumentation test source is present. Android runtime tests require an emulator/device and are not executed in compile-only CI. Project ids are UUIDs.

Canonical length: integer micrometres. Area uses BigInteger/BigDecimal. Procurement uses decimal ceiling at package boundaries. Paint helper rounds up to microlitres for display/initial estimates; later packaging logic must use exact rational demand for boundary cases.

Locale selection is stored locally, defaults to English on first start, and is applied to Compose resources. Unit preference is persisted; future calculator input/output must use the shared conversion functions. No networking, registration, advertising or APK artifacts at this stage. Feature navigation displays an explicit not-yet-implemented notice rather than pretending to calculate.

Toolchain: AGP 9.1.1, Gradle 9.3.1, API 36/36/26, Java 17, Kotlin 2.4.20, KSP 2.3.12. Versions are pinned pending CI validation. API 37 was not available via sdkmanager on the GitHub runner; use API 36 and conservative AndroidX releases until the toolchain is confirmed. CI provisions the exact Gradle version instead of committing an unverified binary wrapper. APK workflow intentionally deferred until explicit request.
