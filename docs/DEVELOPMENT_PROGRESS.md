# DEVELOPMENT_PROGRESS.md

Single-module build tracker for the Bahi Khata Android project.
Spec: `../Bahi_Khata_Android_Development_Blueprint.md`. Brief: `Prompt.md`.

## Phase status (blueprint §16)

- [x] Phase 1 — Foundation: Version Catalog, AGP 9.5.3, Kotlin 2.4.21,
      Compose Material 3, Hilt 2.60.1, Navigation, Room 2.8.5, DataStore, theme,
      NavGraph (5 bottom destinations + FAB), EN/HI strings. Starter app compiles.
- [x] Phase 2 — Database: 12 Room entities, 9 DAOs, `BahiKhataDatabase` v1,
      repository impls with atomic `withTransaction` financial writes.
- [x] Phase 3 — Financial engine: `Money` (paise), 4 relationship types,
      balance rules, deterministic ordering, debit/credit mapping, running
      balances, reversals. Unit tests: `MoneyTest`, `AccountingEngineTest`
      (include the blueprint §15 acceptance table cases).
- [x] Phase 4 — Onboarding/security: splash decision, profile setup, PIN
      (salted SHA-256 in EncryptedSharedPreferences, throttling), biometric,
      `PinManager`, `BiometricHelper`, app lock.
- [x] Phase 5 — Multi-business: CRUD + switcher, `businessId` isolation enforced
      in `TransactionRepositoryImpl`; editing preserves sync UUIDs in place.
- [x] Phase 6 — Dashboard: live Flow cards from DB, today totals, counts,
      recent list, quick actions.
- [x] Phase 7 — Accounts: customers/suppliers/personal contacts, create/edit/archive,
      search + relationship filter, details via ledger. Account list shows LIVE
      closing balances (not opening), direction labels
      (receivable/payable/settled via `AccountingEngine.directionOf`), last
      transaction dates, and name/dues sorting.
- [x] Phase 8 — Transactions: received/paid, numeric validation, payment modes,
      idempotency keys, audited edits (version bump + EDIT_TRANSACTION audit rows,
      account links immutable) and reversals, transaction-date picker on
      create/edit. On-device tests: edit recalculation, reversal restore,
      edit validation, cross-business rejection (`TransactionEditIsolationTest`,
      4/4 on SM-M536B). Receipt attachments: camera/gallery capture into
      app-private `receipts/` storage, thumbnails with view/remove in the
      transaction form, pending files attached after save, UUID-linked rows
      with file cleanup on remove (`AttachmentRepositoryTest`, 3/3).
- [x] Phase 9 — Ledger: header, running balances, debit/credit columns,
      reverse + audited edit actions, date-ordered history, text search and
      From/To date filters (balances stay computed from full history),
      archive-with-confirmation in the ledger header. On-device archive tests:
      hidden from active list, history intact and reconciling
      (`AccountArchiveTest`, 2/2).
- [x] Phase 10 — UPI + WhatsApp: UPI URI builder, QR (zxing), intent launch
      with availability check, unverified-payment disclaimer; EN/HI reminder
      templates, wa.me deep link, Sharesheet, copy-able message. UPI ID +
      merchant name persisted per business (`business_settings`), `name@bank`
      validation in UI + repository. Tests: `UpiHelperTest` (validation),
      `BusinessSettingsTest` 5/5 incl. URI fields on-device.
- [x] Phase 11 — Reports: range query, totals, net, counts; reconciles with
      ledger (same `AccountingEngine` + same DAO source). Plus From/To date
      filters, account + type filters, and a daily/weekly/monthly/quarterly
      auto-bucketed received-vs-paid bar chart (Canvas, no new dependency).
      Bucketing unit-tested (daily/weekly/ignore rules).
- [x] Release 3 (first slice: GST invoicing): `GstEngine` (CGST/SGST/IGST
      split, odd-paisa rule, round-to-rupee, FY + INV/yy-yy/NNNN numbering,
      GSTIN validation), `invoices` + `invoice_items` tables, v1→v2 Room
      migration (real `Migration`, `fallbackToDestructiveMigration` removed,
      schema export + `MigrationTest`), per-business FY sequences, invoice
      list/editor/detail screens, tax invoice PDF, dashboard entry point.
      Tests: `GstEngineTest` (9), `InvoiceRepositoryTest` (5: numbering,
      FY rollover, totals, status), `MigrationTest` (v1→v3 data preserved).
- [x] Release 3 (third slice: staff access): `staff` table (v4 + `MIGRATION_3_4`,
      schemas 1–4 kept), roles (Manager/Cashier) with fixed permission matrix,
      per-staff salted PINs, lock-screen sign-in picker, `StaffSession`,
      UI gating (edit/reverse/archive, create-invoice, stock master, backup,
      business + staff management), staff management + PIN reset/archive UI.
      Tests: `RolesTest` (5), `PinHasherTest` (4), `StaffRepositoryTest` (5:
      verify, ceiling, reset, archive, isolation), `StaffUiTest` (2) +
      cashier gating test, migration chain to v4.
- [x] Release 3 (fourth slice: sync readiness, backend explicitly out of
      scope): `sync_outbox` table (v5 + `MIGRATION_4_5`, schemas 1–5 kept);
      every account/transaction/invoice/stock/business/staff mutation
      enqueues an outbox event atomically with the write; PINs and settings
      deliberately excluded. Backup screen shows pending-upload count +
      last backup. Design doc `cloud-sync-design.md` (API contract,
      drain worker plan, conflict rules, security, test strategy).
      Tests: migration chains to v5, outbox assertions in the repository
      suites.
- [x] Release 3 (second slice: inventory): `stock_items` + `stock_movements`
      tables, v2→v3 `Migration` (schemas 1/2/3 exported + kept for tests),
      per-business stock list with search, item master + opening stock
      auto-recorded as first movement, in/out adjustments with audit trail
      and negative-stock guard, low-stock flag, movement history,
      archive-with-history. Tests: `StockRepositoryTest` (5),
      `InventoryUiTest` (3), migration 2→3 covered.
- [x] Settings expansion (supplements Phases 4/11/14): per-business
      currency, date format, financial-year start, default payment mode
      (prefills new transactions), applied to dashboard/accounts/ledger/
      reports/entries amounts and dates; change-PIN flow; biometric opt-in
      toggle (lock screen gated on it); daily auto-backup toggle driving the
      WorkManager job; About + privacy/terms screen. Reports gains a This-FY
      shortcut. `BusinessSettingsTest` now 6/6 (prefs round-trip, validation,
      sync).
- [x] Phase 12 — PDF/CSV: framework `PdfDocument` statements, CSV export,
      FileProvider share + print path.
- [x] Phase 13 — Backup/restore: AES-256-GCM (Keystore) export, checksum
      records, duplicate-import protection, daily `WorkManager` job.
- [x] Phase 14 — Localization/UX: `values/strings.xml` + `values-hi/strings.xml`,
      `LocaleHelper` live switch, INR formatting, light/dark themes,
      loading/empty/error states.
- [x] Phase 15 — QA/release: unit tests (23/23), on-device DB tests (14/14)
      and Compose UI tests (16/16: onboarding incl. the English-enabled
      regression test, accounts, add-transaction, ledger, dashboard, reports,
      reminders, settings incl. language round-trip and auto-backup toggle),
      release config (`applicationId com.bahikhata.app`, version 1.0.0/1,
      minSdk 26, targetSdk 36), README + `release-guide.md`.
      targetSdk bumped 34 → 36 with mandatory edge-to-edge
      (`enableEdgeToEdge` before `super.onCreate`, theme-aware status/nav
      icon contrast); verified on a physical API-36 device (60/60 green,
      clean launch, activity focused).
      UI tests construct ViewModels directly (no Hilt test harness) and clean
      up via ViewModelStore so no collector outlives its test.

## Unreleased — scheduled auto-reminders (2026-12-01, Play-safe)

- No new permission and nothing is ever sent automatically: the daily worker
  only notifies, and the user still taps send per message.
- `reminder_lead_days` (0/1/3/7, default 3) widens the 9am alert to bills due
  soon, not just due/overdue; `reminder_template` persists the message.
  Pure scheduling rule lives in `AutoReminderPolicy.autoQueue`
  (overdue + due-today + due-within-lead, overdue first).
- Notification lines now show each account's due date and carry a
  "View reminders" action that deep-links straight to the Reminders screen
  (`EXTRA_OPEN_REMINDERS` → `BahiKhataNavGraph(openReminders)`).
- Reminders screen gains a one-tap "Auto: remind N due" bulk start
  (`startAutoBulk`) plus a saved-template editor with save/reset.
- Settings gains a lead-time dropdown under the due-alerts switch.
- Tests: `AutoReminderPolicyTest` (3: queue order/filtering, lead-0,
  clamping). Verified: `testDebugUnitTest` 66/66, `assembleDebug` succeeds.

## Unreleased — kacha/pakka bills (2026-12-01)

- New `InvoiceKind.KACHA_BILL`: informal no-GST bills beside pakka GST
  `INVOICE` invoices. Kacha forces `gstRateBps` 0, no inter-state and no
  place of supply; keeps its own `KACHA/yy-yy/NNNN` sequence per
  business + financial year (`GstEngine.kachaBillNumber`). No DB migration:
  `kind` is a plain string column and `maxSequence` already filters by kind.
- Kacha posts an ADJUSTMENT charge to the khata and moves stock exactly
  like pakka; edits move only the difference; credit notes can be raised
  against pakka or kacha and are capped at what is left.
- Reports: profit & loss counts kacha sales (tax 0); the GST summary
  excludes kacha entirely.
- UI: bill-type picker on new bills, GST/HSN/place-of-supply hidden for
  kacha, kacha badges on list + detail, "No GST" line labels, PDF header
  `KACHA BILL (no GST)` without GSTIN or tax lines. EN/HI strings added.
- Tests: `BillTypeTest` (3: numbering, zero-tax totals, P&L-includes /
  GST-excludes). Verified: `testDebugUnitTest` 66/66, `assembleDebug`
  succeeds.

## Files created

- Gradle: `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`,
  `gradle.properties`, `local.properties`, `app/build.gradle.kts`,
  `app/proguard-rules.pro`, `gradlew` wrapper.
- Manifest + FileProvider + EN/HI strings + theme placeholder.
- `core/`: `Result`, `Constants`, `BahiKhataDatabase`, `PreferencesManager`,
  `Theme`/`Components`, `LocaleHelper`, `Routes`/`BahiKhataNavGraph`,
  `PinManager`, `BiometricHelper`, `Money`, `CurrencyFormatter`, `DateUtils`,
  `UpiHelper`, `ShareHelper`, `PdfGenerator`, `CsvExporter`.
- `data/`: 3 entity files (12 tables), 4 DAO files, `Mappers`,
  `RepositoriesImpl`, `SettingsRepositoryImpl`.
- `domain/`: `Enums`, `Models`, `Repositories`, `AccountingEngine`, `UseCases`.
- `di/AppModule`.
- 13 features: onboarding (VM + 4 screens), auth, business, dashboard,
  accounts (+ add/edit), transactions (+ entries), ledger, payments (UPI),
  reminders, reports, backup (+ manager + worker), settings.
- Tests: `MoneyTest` (9), `AccountingEngineTest` (12), `GstEngineTest` (9),
  `UpiHelperTest` (2), `AutoReminderPolicyTest` (3), `BillTypeTest` (3).
- Docs: `{architecture,database-schema,accounting-rules,ui-guidelines,release-guide,cloud-sync-design}.md`
  plus `README.md`, `APP_CAPABILITIES.md`, `AUDIT_FINDINGS.md`,
  `RELEASE_NOTES_1.0.1.md` (all under `docs/` since the 2026-12-01 move).

## Database changes

- v1 schema with all 12 entities, composite indexes, FK RESTRICT on
  account/transaction links, unique `uuid` + `idempotencyKey` indexes.
- v2 adds `invoices` + `invoice_items` via real `Migration(1, 2)`
  (`fallbackToDestructiveMigration` removed); schemas exported to
  `app/schemas`, 1.json kept for the migration test.

## Tests

- Unit (66/66, 2026-12-01): `MoneyTest` (9), `AccountingEngineTest` (12),
  `GstEngineTest` (9), `UpiHelperTest` (2), `RolesTest` (5: manager/cashier
  matrix, owner allow-all, role ceilings), `PinHasherTest` (4),
  `BackupCryptoTest` (5), `ReportsEngineTest` (11), `TotalsAndFiltersTest`
  (3), `AutoReminderPolicyTest` (3), `BillTypeTest` (3) — covers the
  blueprint §15 acceptance table plus linked-reversal undo, GST
  splits/rounding/numbering, auto-reminder queue rules and kacha bills.
- On-device (74/74, last run 2026-11-28 on SM-M536B): DB suites (isolation,
  edit incl. outbox capture, archive, attachments, settings incl. outbox,
  invoices, stock, staff, backup round-trip, documents, migrations
  v1→v6) + Compose UI tests (incl. payment-mode filter, cashier gating,
  inventory UI) + `BusinessProfileUiTest` (rename + GSTIN
  persist/validation). The 2026-12-01 changes were verified on JVM +
  `assembleDebug` only; no new on-device run yet.
- Audited vs Prompt.md (all sections): implemented payment-mode report
  filter, PDF/CSV generation tests, backup/restore round-trip test,
  business profile editor (name/address/GSTIN-validated/logo picker),
  GSTIN on PDFs, logo on business list + PDFs. Deliberately out:
  transaction hard-delete (reversal model), CategoryEntity (dropped in
  final blueprint), notification center (no notification feature),
  pagination for very large lists, deep links, targetSdk stays 34
  (edge-to-edge work needed for 35+).
- Verified: `assembleDebug` + `assembleRelease` both succeed
  (APKs in `app/build/outputs/apk/`).

## Known issues / next steps

- DAO-level and UI/integration tests are the next increment (Room in-memory
  + Compose UI tests per blueprint §15).
- Cloud sync stays a future Release 3 item; UUIDs + `sync_metadata` are ready.
- `fallbackToDestructiveMigration()` is a v1 placeholder; add a real
  `Migration` when v2 ships.
