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
| F2 | Invoices can't be edited; no credit notes. | open |
| F3 | Invoices don't reduce stock (invoice items aren't linked to stock items). | open |
| F4 | No scheduled payment reminders or due dates on accounts; reminder history (`ReminderDao`) is unused. | open |
| F5 | The Entries list shows only the latest 50, with no paging, search or filters. | open |
| F6 | No bulk WhatsApp/SMS reminders; no import from phone contacts. | open |
| F7 | Cloud sync: only the outbox exists, no backend. | open |
| F8 | No screen to view the audit log. | open |
| F9 | Missing reports: P&L, ageing, GST summary (GSTR-1 style), cash book/day book, stock valuation; no whole-report PDF/Excel export. | open |
| F10 | Staff permissions are enforced only in the UI, not in the data layer; entries don't record which staff member made them. | open |
