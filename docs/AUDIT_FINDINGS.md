# Code audit findings — 2026-11-27

A static review of the whole app (accounting engine, repositories, every
feature ViewModel and screen, navigation, backup and security). Nothing in
this list came from running the app; each item cites the code that causes it.

Status values: **open**, **fixed**, **won't fix** (with a reason).

## Fix summary (2026-11-27)

- Backups now use a user-chosen password (PBKDF2 + chunked AES-256-GCM, `core/security/BackupCrypto.kt`), include every table plus receipt and logo files, can be saved anywhere ("Save a copy…") or copied daily to a chosen folder, and restore on any phone. Old Keystore backups still restore on the phone that made them.
- Ledger, accounts, dashboard, reminders and reports are live (Room flows over accounts + transactions).
- Invoices post an ADJUSTMENT charge to the customer's khata; "Mark paid" posts the payment; cancelling reverses both. These rows can only be changed through the invoice.
- Security: relock after 30 s in the background (overlay keeps the screen underneath), Lock/switch user, FLAG_SECURE (toggle), escalating clock-safe lockouts for owner and staff PINs, forgot-PIN via biometrics or erase-all.
- Verified: `assembleDebug` succeeds, 49/49 unit tests pass (new: `BackupCryptoTest`, `TotalsAndFiltersTest`), on-device suite 60/60 on SM-M536B (Android 16). `OnboardingUiTest.getStartedPersistsLanguageChoice` was already failing before these changes (a race with the DataStore write); fixed with `waitUntil`.

## Feature build (2026-11-28)

- Database v6 (additive migration, tested from v1, v2 and v5): entry author, audit actor, invoice kind and credit-note link, invoice line → stock item, account due date. Backups carry all of it and restore stock and staff before the records that point at them.
- New entry type CREDIT_NOTE (lowers a receivable, raises a payable).
- Fixed along the way: the invoice editor's totals preview never updated while typing; invoice and credit-note screens showed raw status names; WhatsApp links for 10-digit Indian numbers had no country code; stock search didn't escape LIKE wildcards; cancelling an invoice had no confirmation.
- Verified: `assembleDebug` succeeds, 60/60 unit tests (new: `ReportsEngineTest`), 74/74 on-device on SM-M536B (new: `InvoiceStockPermissionTest`, `NewFeaturesDataTest`, `NewScreensUiTest`, `MigrationTest.migrate5To6…`).
- Not covered by automated tests: the contact picker, the notification itself (only the due-account query is tested), and the WhatsApp/SMS hand-off.

### What each feature does

| # | Feature | How it works | Main code |
|---|---------|--------------|-----------|
| F2 | Edit invoices, credit notes | An unpaid (ISSUED) invoice can be edited; its number, customer and financial year stay fixed, and its khata charge is updated in place with an audit row. It can't be edited while it has active credit notes. A credit note (`CN/yy-yy/nnnn`, own sequence) can be raised against an issued or paid invoice, up to the amount not yet credited. It posts a CREDIT_NOTE entry to the khata. Marking an invoice paid posts only what's still owed after credit notes. An invoice can't be cancelled until its credit notes are cancelled. | `InvoiceRepositoryImpl`, `InvoiceEditorScreen`, `InvoiceDetailScreen` |
| F3 | Invoices move stock | Each line can be picked from stock (fills name and sale rate, shows stock on hand). Issuing takes stock out, cancelling puts it back, a credit note returns it, an edit moves only the difference. If any line would take stock below zero, the whole invoice is refused and nothing is written. Moves still apply to items archived since the sale. | `StockWrites`, `InvoiceRepositoryImpl` |
| F4 | Due dates and alerts | Optional "payment due on" date per account. A daily job (first run about 9am) posts one notification listing customers who are due or overdue and still owe money; suppliers are never included. Names and amounts are hidden on the lock screen. On/off switch in Settings; the notification permission is asked when a due date is set or the switch is turned on. The reminder history (unused `reminders` table) now records each reminder opened. | `DueReminderWorker`, `ReminderRepositoryImpl`, `AddEditAccountScreen` |
| F5 | Entries search and paging | Search by account name, phone, description, reference, note, or exact amount (typing "500" finds ₹500 entries). Filters: type, payment mode, All / Today / Last 7 days / This month. 50 rows at a time with "Load more". Each row shows account, mode, date and who recorded it, and opens the ledger. | `TransactionDao.observeEntries`, `EntriesViewModel` |
| F6 | Bulk reminders, contacts | Select customers (or "Select due"), then "Remind N selected" steps through them: WhatsApp, SMS, Skip, Stop. Overdue customers are listed first. "Pick from contacts" fills name and phone using the system picker, so the app never needs the contacts permission. | `RemindersScreen`, `ContactPicker` |
| F8 | Activity log | Settings → Activity log, for the owner and managers only. Shows readable actions, account, before → after values, reason, time and who did it. Filters: All, Entries, Accounts, Invoices, Stock. The log re-checks access when the signed-in user changes. | `AuditLogScreen`, `AuditRepositoryImpl`, `AuditFormat` |
| F9 | Reports | Tabs on the Reports screen: Summary (existing), Profit & loss, Ageing, GST summary, Day book, Cash book, Stock value. Every tab exports to PDF and Excel (CSV with UTF-8 BOM so ₹ and Hindi show correctly). | `ReportsEngine`, `AdvancedReports.kt`, `ReportTable.kt` |
| F10 | Permissions in the data layer | Every repository write checks the signed-in user's permission, and staff may only touch their own business; a locked app can't write. Entries record `createdBy` / `createdByStaffId`, and audit rows record `actor`. Restore requires the backup permission. `StaffSession` is now an app-wide singleton so the UI and data layer agree on who is signed in. | `domain/model/Actor.kt`, every `*RepositoryImpl` |

### Things to know

- **Database update:** v5 → v6 only adds columns. Old entries show no author; old audit rows show "Unknown user".
- **Bulk reminders aren't fully automatic.** WhatsApp and SMS only let an app open one chat at a time, so you still tap send for each person. The history records that a reminder was opened, not that it was sent.
- **Profit & loss is a simple estimate:** invoice sales (before GST, less credit notes) minus payments to suppliers. The app doesn't record expenses or what stock cost.
- **Ageing:** payments clear the oldest amounts first, so what's still owed is aged from the newest charges. Buckets are 0–30, 31–60, 61–90 and 90+ days.
- **GST summary is by rate only.** There's no B2B/B2C split because accounts have no GSTIN field; check it against your GST filing.
- **Cash book** counts cash-mode entries only; its opening amount is the cash recorded in the app before the period.
- **Stock value uses sale price**, because the app doesn't store purchase price.
- **WhatsApp numbers:** a 10-digit (or 0-prefixed) number is treated as Indian and gets the 91 country code.
- **The `reminders` table is not in backups** (history only).
- **Phone tests remove the app.** Android's test runner normally uninstalls the app when it finishes, so reinstall with `./gradlew installDebug` after running the on-device suite.

### Still to decide

- **F7 cloud sync** needs a server. Options: Firebase, Supabase, your own server, or skip it and rely on encrypted backups copied daily to a cloud-synced folder.
- Possible follow-ups: a GSTIN field on accounts (for a B2B/B2C GST split), purchase price on stock items (for real stock value and profit), and recording expenses (for a fuller profit & loss).

## Follow-up build (2026-12-01)

- **Scheduled auto-reminders (Play-safe, no new permission).** The daily
  worker reads `reminder_lead_days` (0/1/3/7, default 3) and notifies for
  due, overdue and upcoming accounts; lines show each due date and a "View
  reminders" action deep-links to the Reminders screen
  (`DueReminderWorker.EXTRA_OPEN_REMINDERS` → `MainActivity` →
  `BahiKhataNavGraph(openReminders)`). The list offers one-tap
  `startAutoBulk` over `AutoReminderPolicy.autoQueue`, and the message
  template persists via `reminder_template`. Nothing is sent automatically.
- **Kacha/pakka bills.** New `InvoiceKind.KACHA_BILL` with
  `GstEngine.kachaBillNumber` (`KACHA/yy-yy/NNNN`, own sequence, no
  migration — `kind` is a string column). Kacha forces GST 0, drops
  inter-state/place-of-supply, posts the khata charge and moves stock like
  pakka, accepts edits and credit notes, counts in profit & loss, and stays
  out of the GST summary. UI hides GST fields, badges kacha rows, and
  prints `KACHA BILL (no GST)` without GSTIN/tax lines.
- Verified: `assembleDebug` succeeds, 66/66 JVM unit tests (new:
  `AutoReminderPolicyTest` 3, `BillTypeTest` 3). No new on-device run yet.
- Still open: F7 cloud sync; the reminder notification itself and the
  WhatsApp/SMS hand-off remain uncovered by automated tests.

## Critical — data loss or wrong money

| # | Finding | Where | Status |
|---|---------|-------|--------|
| C1 | Backups can only be restored on the same install. The AES key lives in the Android Keystore and cannot be exported; files sit in `getExternalFilesDir` (deleted on uninstall); `allowBackup="false"`. A lost, reset or reinstalled phone means every backup is unreadable. | `feature/backup/BackupManager.kt` | fixed |
| C2 | Backups leave out invoices, invoice items, stock items and movements, staff, receipt files, audit log and business logos. Archived accounts are skipped but their transactions are exported, so on restore those transactions are silently dropped. | `BackupManager.createBackup` | fixed |
| C3 | Restore checks only *active* businesses and accounts for duplicates. If an archived row has the same UUID, the insert breaks the unique index and the whole restore rolls back. | `BackupManager.restoreBackup` | fixed |
| C4 | The ledger loads once in `init` and never reloads. After adding or editing an entry and going back, it shows the old balance. | `feature/ledger/LedgerViewModel.kt` | fixed |
| C5 | The account list only watches the `accounts` table, so balances stay stale after a new entry (if the user returns within 5 s). It also runs one summary query per account. | `feature/accounts/AccountsViewModel.kt` | fixed |
| C6 | Dashboard totals only recalculate when transactions change. A new account with an opening balance, an edited opening balance, or an archived account leaves receivable and payable wrong. | `feature/dashboard/DashboardViewModel.kt`, `GetDashboardSummaryUseCase` | fixed |
| C7 | Reminders list every account with a positive balance. For suppliers, positive means *we* owe *them*, so the app offers to send a "please pay" message to a supplier we owe. | `feature/reminders/RemindersViewModel.kt:54` | fixed |
| C8 | The Notes field on a new transaction is never passed to `save()`, so notes are lost on create. | `feature/transactions/TransactionScreens.kt:225` | fixed |
| C9 | A new idempotency key is generated on every save call and the button is not disabled while saving, so a double tap creates duplicate entries. | `RecordTransactionUseCase`, `AddTransactionViewModel.save` | fixed |

## High

| # | Finding | Where | Status |
|---|---------|-------|--------|
| H1 | One tap reverses a transaction: no confirmation, reason always `null`, errors ignored, no way to undo. | `feature/ledger/LedgerScreen.kt:268` | fixed |
| H2 | `DateField` keeps the old time of day. The Reports "To" date defaults to midnight tomorrow (and shows tomorrow), and picking a "To" date excludes that whole day. | `core/designsystem/Components.kt` `DateField`, `ReportsViewModel` | fixed |
| H3 | Reports reload only on filter changes, not on new entries or a business switch. Overlapping `load()` calls can finish out of order. | `feature/reports/ReportsViewModel.kt` | fixed |
| H4 | An invalid opening balance silently saves as 0. Its direction can't be set (for example "I owe them"). Values ≥ ₹1 crore display as `1.0E7` because of a `Double` conversion. A blank name fails silently. | `feature/accounts/AddEditAccountScreen.kt` | fixed |
| H5 | An account's relationship type can be changed after it has entries, which flips the meaning of its whole history. Opening-balance edits are not in the audit log. | `AccountRepositoryImpl.saveAccount` | fixed |
| H6 | The global + FAB on a ledger screen opens a new entry with no account, so it defaults to the first account alphabetically. | `core/navigation/BahiKhataNavGraph.kt` | fixed |
| H7 | The app locks only on cold start. No re-lock on background, no sign-out or switch-user option, no `FLAG_SECURE` (balances show in the recents preview). With no PIN set, the session is never signed in. | `MainActivity`, `StaffSession`, `OnboardingViewModel` | fixed |
| H8 | Staff PINs have no attempt throttling (a 4-digit PIN can be brute-forced). The owner lockout never escalates and can be bypassed by changing the clock. | `StaffRepositoryImpl.verifyPin`, `PinManager.verify` | fixed |
| H9 | A forgotten owner PIN has no recovery path. | `LockScreen` | fixed |
| H11 | After onboarding, or whenever no PIN is set, the owner was never signed in, so edit/reverse/archive stayed hidden until restart. (Found while fixing H7.) | `OnboardingViewModel` | fixed |
| H10 | The lock screen's wrong-PIN error message uses `R.string.error_name_empty`. | `feature/auth/LockScreen.kt` | fixed |

## Medium / low

| # | Finding | Where | Status |
|---|---------|-------|--------|
| M1 | The dashboard ignores advances: a customer with a negative balance (we owe them) isn't counted as payable, and a supplier with a negative balance isn't counted as receivable. | `GetDashboardSummaryUseCase` | fixed |
| M2 | Archiving the active business doesn't switch to another one. | `BusinessViewModel.archiveBusiness` | fixed |
| M3 | Invoice status can move to any value (for example Paid → Issued). | `InvoiceRepositoryImpl.setStatus` | fixed |
| M4 | Archiving an account with a non-zero balance gives no warning, and the amount silently drops out of the totals. | `LedgerScreen` archive dialog | fixed |
| M5 | Account search matches names only (not phone numbers), and its `LIKE` wildcards aren't escaped. | `AccountDao.search` | fixed |
| M6 | Receipt photos from an unsaved form are never deleted. Old local backup files are never pruned. | `AddTransactionViewModel`, `BackupManager` | fixed |
| M7 | Ledger PDF/CSV export ignores the on-screen filters, and the PDF date range ignores the business date format. | `LedgerViewModel.generatePdf/Csv` | fixed |
| M8 | Dropdowns show raw enum names (`CUSTOMER_RECEIVABLE`, `RECEIVED`, `CASH`), so the Hindi UI is incomplete. The account-type field is labelled "Customers". | account, transaction, report screens | fixed |
| M9 | The manifest declares `SCHEDULE_EXACT_ALARM` and `POST_NOTIFICATIONS`, but nothing uses them (Play review will question exact alarms). | `AndroidManifest.xml` | fixed |
| M10 | Reversing a transaction can't be undone, and reversal rows can't be reversed (the engine would ignore a reversal-of-reversal anyway). | `TransactionRepositoryImpl.reverseTransaction` | fixed (reversing a reversal is now blocked with a clear message; to undo, re-enter the entry) |
| M11 | The duplicate-key check in `recordTransaction` runs outside the DB transaction (race). | `TransactionRepositoryImpl.recordTransaction` | fixed |

## Missing features

| # | Feature | Status |
|---|---------|--------|
| F1 | Invoices are not linked to the khata: creating one doesn't add to the customer's balance, and marking it paid doesn't record a payment. | fixed |
| F2 | Invoices can't be edited; no credit notes. | fixed (unpaid invoices can be edited; number, customer and financial year stay fixed. Credit notes `CN/yy-yy/nnnn` against issued or paid invoices, capped at what is left) |
| F3 | Invoices don't reduce stock (invoice items aren't linked to stock items). | fixed (lines can be picked from stock; issuing takes stock out, cancelling or a credit note puts it back, edits move the difference; an invoice that would take stock below zero is refused whole) |
| F4 | No scheduled payment reminders or due dates on accounts; reminder history (`ReminderDao`) is unused. | fixed (optional due date per account; daily 9am notification for unpaid due/overdue customers, names hidden on the lock screen, switch in Settings; reminder history shown per account) |
| F5 | The Entries list shows only the latest 50, with no paging, search or filters. | fixed (search by name, phone, note, reference or exact amount; type, payment mode and date filters; 50 at a time with Load more; tap opens the ledger) |
| F6 | No bulk WhatsApp/SMS reminders; no import from phone contacts. | fixed (select several or all due, then step through WhatsApp/SMS one by one, since neither app allows true bulk send; pick name and phone from contacts without the contacts permission) |
| F7 | Cloud sync: only the outbox exists, no backend. | open (needs a backend and a decision on hosting; outbox capture is unchanged) |
| F8 | No screen to view the audit log. | fixed (Settings → Activity log, owner and managers only; filter by entries, accounts, invoices, stock; shows who did it) |
| F9 | Missing reports: P&L, ageing, GST summary (GSTR-1 style), cash book/day book, stock valuation; no whole-report PDF/Excel export. | fixed (Profit & loss, Ageing, GST summary, Day book, Cash book, Stock value, plus PDF and Excel (CSV) export of every report including the summary. No GSTR-1 B2B split: accounts have no GSTIN field) |
| F10 | Staff permissions are enforced only in the UI, not in the data layer; entries don't record which staff member made them. | fixed (every repository write checks the signed-in user's permission and business; entries and audit rows record who made them; restore needs the backup permission) |
