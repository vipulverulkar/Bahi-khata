# Release guide

Target: Release 1 (core) + Release 2 (advanced) per blueprint §17 —
Release 3 (cloud sync) is explicitly out of scope.

## Pre-release checklist

1. `./gradlew testDebugUnitTest` — all green.
2. Manual pass: onboarding → PIN → create business → add customer →
   receive/pay → ledger balances → PDF/CSV → reminder → backup/restore.
3. Airplane-mode pass of the same flow (offline-first requirement).
4. Verify UPI flow shows the unverified-payment note and never auto-confirms.
5. `./gradlew assembleRelease` with a real signing config.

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
