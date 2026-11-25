# Bahi Khata — Digital Ledger & Account Management (Android)

Offline-first digital replacement for traditional Indian paper Bahi Khata books.
Built with Kotlin + Jetpack Compose + Material 3, Clean Architecture + MVVM,
Room (single source of truth), Hilt, Navigation Compose, DataStore, WorkManager.

Product spec: [Bahi_Khata_Android_Development_Blueprint.md](Bahi_Khata_Android_Development_Blueprint.md)
Original brief: [Prompt.md](Prompt.md)

## Features (Release 1 + 2 scope, implemented)

- Onboarding: splash, welcome, language (EN/HI), business/personal profile, PIN + biometric
- Multi-business workspaces with strict `businessId` isolation + switcher
- Dashboard: receivable/payable, today's received/paid, counts, recent transactions
- Accounts: customers, suppliers, personal contacts; search, filter, archive (history preserved)
- Transactions: money received/paid, validation, idempotency keys, audited reversals
- Ledger: running balances, debit/credit mapping per relationship, PDF/CSV export + share
- Reports: date-range totals, net balance, transaction counts (reconcile with ledger)
- Reminders: editable EN/HI templates, WhatsApp deep link, Sharesheet (explicit user action only)
- UPI: merchant UPI intent + QR generation; payments are **never** auto-confirmed
- Backup: AES-256-GCM encrypted export/restore with checksum records + daily WorkManager job
- Settings: language (live switch), theme (system/light/dark), PIN lock, about

## Project structure

Single Gradle module (`:app`) with feature-based packages, per the blueprint:

```
app/src/main/java/com/bahikhata/app/
  BahiKhataApplication.kt  MainActivity.kt
  core/{common,database,datastore,designsystem,localization,navigation,security,util}
  data/{local/{dao,entity},mapper,repository}
  domain/{model,repository,usecase,accounting}
  feature/{onboarding,authentication->auth,business,dashboard,accounts,
           transactions,ledger,payments,reminders,reports,documents->util,backup,settings}
  di/
```

Docs: [docs/architecture.md](docs/architecture.md) ·
[docs/database-schema.md](docs/database-schema.md) ·
[docs/accounting-rules.md](docs/accounting-rules.md) ·
[docs/ui-guidelines.md](docs/ui-guidelines.md) ·
[docs/release-guide.md](docs/release-guide.md)

Progress log: [DEVELOPMENT_PROGRESS.md](DEVELOPMENT_PROGRESS.md)

## Requirements

- JDK 17 (build fails on newer-only toolchains; set `org.gradle.java.home` or `JAVA_HOME` to JDK 17)
- Android SDK with Platform 34 + Build-Tools 34.0.0 (`sdk.dir` in `local.properties`)
- Android Studio Ladybug or newer (or command line, below)

## Build & run

```bash
# generate the wrapper (first time, needs the Gradle 8.7+ binary once)
./gradlew assembleDebug          # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # JVM unit tests (Money, AccountingEngine)
./gradlew installDebug           # install on a connected device/emulator
```

Signed release: configure `signingConfigs` in `app/build.gradle.kts`
(see [docs/release-guide.md](docs/release-guide.md)), then
`./gradlew assembleRelease` / `./gradlew bundleRelease`.

## Key conventions

- Money is `Money(paise: Long)` — never Float/Double. Parse via `Money.parseInput`.
- Balances: positive = counterparty owes the business; negative = business owes.
  - Customer/personal-lent: `Closing = Opening + Paid − Received`
  - Supplier/personal-borrowed: `Closing = Opening + Received − Paid`
- Composables never touch DAOs; ViewModels never do arithmetic — `AccountingEngine` owns it.
- Account deletion = archive; history is preserved. Corrections = reversal records.
- UPI return-to-app is not proof of payment — manual confirmation only.
