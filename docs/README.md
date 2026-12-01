# Bahi Khata — Digital Ledger & Account Management (Android)

Offline-first digital replacement for traditional Indian paper Bahi Khata books.
Built with Kotlin + Jetpack Compose + Material 3, Clean Architecture + MVVM,
Room (single source of truth), Hilt, Navigation Compose, DataStore, WorkManager.

Product spec: [Bahi_Khata_Android_Development_Blueprint.md](../Bahi_Khata_Android_Development_Blueprint.md)
Original brief: [Prompt.md](Prompt.md)

## Features

- Onboarding: language (EN/HI), business/personal profile, PIN + biometric
- Security: re-lock after 30 s in the background, lock / switch user, hidden from recents and screenshots (toggle), escalating PIN lockouts, forgot-PIN recovery
- Staff: separate PINs and roles (manager, cashier); permissions enforced in the data layer, and every entry records who made it
- Multi-business workspaces with strict `businessId` isolation + switcher
- Dashboard: receivable/payable (advances included), today's received/paid, recent entries
- Accounts: customers, suppliers, personal; search by name or phone, opening balance with direction, payment due date, pick from contacts, archive with balance warning
- Entries: record received/paid with notes and receipt photos (double-tap safe); searchable list with type, mode and date filters
- Ledger: running balances, debit/credit mapping, author on each row, filtered PDF/CSV export
- Invoices: pakka GST invoices and kacha no-GST bills (`INV/…` / `KACHA/…`, own FY sequences) posted to the khata, edit while unpaid, credit notes, mark paid, cancel (reverses entries and stock); lines can come from stock
- Inventory: stock items and movements; invoices, kacha bills and credit notes move stock automatically
- Reports: summary, profit & loss, ageing, GST summary (pakka only), day book, cash book, stock value; PDF and Excel (CSV) export
- Reminders: WhatsApp / SMS / share, overdue first, reminder history, step-through bulk reminders, daily payments-due notification with upcoming-due lead time, one-tap auto queue of due accounts, saved message template, tap-to-open notification
- Activity log: every change with who made it (owner and managers)
- UPI: merchant UPI intent + QR generation; payments are **never** auto-confirmed
- Backup: password-encrypted (PBKDF2 + AES-256-GCM), includes everything plus receipts and logos, save anywhere or copy daily to a folder, restores on any phone
- Not built yet: cloud sync (needs a backend; see [cloud-sync-design.md](cloud-sync-design.md))

## Project structure

Single Gradle module (`:app`) with feature-based packages, per the blueprint:

```
app/src/main/java/com/bahikhata/app/
  BahiKhataApplication.kt  MainActivity.kt
  core/{common,database,datastore,designsystem,localization,navigation,security,util}
  data/{local/{dao,entity},mapper,repository}
  domain/{model,repository,usecase,accounting}
  feature/{onboarding,auth,business,dashboard,accounts,
           transactions,ledger,payments,reminders,reports,backup,settings,
           invoices,inventory,staff,audit}
  di/
```

Docs: [architecture.md](architecture.md) ·
[database-schema.md](database-schema.md) ·
[accounting-rules.md](accounting-rules.md) ·
[ui-guidelines.md](ui-guidelines.md) ·
[release-guide.md](release-guide.md)

Progress log: [DEVELOPMENT_PROGRESS.md](DEVELOPMENT_PROGRESS.md)

## Requirements

- JDK 17 (build fails on newer-only toolchains; set `org.gradle.java.home` or `JAVA_HOME` to JDK 17)
- Android SDK with Platform 36 (`sdk.dir` in `local.properties`; `compileSdk` 37, `targetSdk` 36)
- Android Studio Ladybug or newer (or command line, below)

## Build & run

```bash
./gradlew assembleDebug          # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # JVM unit tests (66 green: money, accounting, GST, bills, reminders, …)
./gradlew installDebug           # install on a connected device/emulator
```

Signed release: configure `signingConfigs` in `app/build.gradle.kts`
(see [release-guide.md](release-guide.md)), then
`./gradlew assembleRelease` / `./gradlew bundleRelease`.

## Key conventions

- Money is `Money(paise: Long)` — never Float/Double. Parse via `Money.parseInput`.
- Balances: positive = counterparty owes the business; negative = business owes.
  - Customer/personal-lent: `Closing = Opening + Paid − Received`
  - Supplier/personal-borrowed: `Closing = Opening + Received − Paid`
- Composables never touch DAOs; ViewModels never do arithmetic — `AccountingEngine` owns it.
- Account deletion = archive; history is preserved. Corrections = reversal records.
- UPI return-to-app is not proof of payment — manual confirmation only.
- Kacha bills carry no GST (`gstRateBps` forced to 0, no inter-state), keep their own `KACHA/yy-yy/NNNN` sequence, post to the khata and move stock like pakka bills, and stay out of the GST summary.
- Auto reminders never send anything: the daily worker only notifies, and the user still taps send per message (WhatsApp/SMS open one chat at a time).
