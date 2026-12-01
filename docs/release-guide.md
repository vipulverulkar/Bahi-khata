# Release guide

Target: core + advanced + invoicing/stock/staff per blueprint §17 —
only cloud sync (Release 3 server side) is explicitly out of scope.

## Pre-release checklist

1. `./gradlew testDebugUnitTest` — all green (66/66).
2. Manual pass: onboarding → PIN → create business → add customer →
   receive/pay → ledger balances → PDF/CSV → reminder → backup/restore.
3. Reminders pass: set a due date, check the next morning's alert, tap it
   into Reminders, run the one-tap auto queue, edit and reset the saved
   template, change the lead time in Settings.
4. Bills pass: create a pakka bill and a kacha bill, sell from stock,
   cancel one, issue a credit note against the other, export each PDF.
5. Airplane-mode pass of the same flow (offline-first requirement).
6. Verify UPI flow shows the unverified-payment note and never auto-confirms.
7. Upgrade test: install the previous version with real data, update, check
   balances, invoices and kacha bills still agree.
8. `./gradlew assembleRelease` with a real signing config.

## Signing

Add to `app/build.gradle.kts`:

```kotlin
signingConfigs {
    create("release") {
        storeFile = file(System.getenv("KEYSTORE_PATH") ?: "release.keystore")
        storePassword = System.getenv("KEYSTORE_PASSWORD")
        keyAlias = System.getenv("KEY_ALIAS")
        keyPassword = System.getenv("KEY_PASSWORD")
    }
}
buildTypes {
    release {
        signingConfig = signingConfigs.getByName("release")
        ...
    }
}
```

Then `./gradlew assembleRelease` (APK) and `./gradlew bundleRelease` (AAB
for Play). `versionCode`/`versionName` live in `defaultConfig`.

## Release is blocked by (blueprint §15)

Any failing financial calculation, cross-business data leak, UPI payment
marked confirmed without verification, lost transaction, or broken backup
restore.
