# Bahi Khata 1.0.1 — release notes

| | |
|---|---|
| Version | 1.0.1 (versionCode 2) |
| Previous | 1.0.0 (versionCode 1) |
| Date | 2026-11-28 |
| Database | v5 → v6 (automatic upgrade on first launch) |
| Pull request | https://github.com/vipulverulkar/Bahi-khata/pull/1 |

This release adds the features that were still open in the 2026-11-27 code
audit, except cloud sync. Details and code locations for every item are in
[AUDIT_FINDINGS.md](AUDIT_FINDINGS.md).

## Unreleased changes since 1.0.1 (2026-12-01, not yet versioned)

### Scheduled auto-reminders (Play-safe: no new permission)
- The 9am alert now covers bills due within a lead time (due-only, 1, 3 or
  7 days ahead, in Settings → Payment due alerts) and shows each account's
  due date in the notification.
- Tapping the notification opens Reminders directly, with a one-tap "Auto"
  button that queues everyone due at once.
- The reminder message template is now saved and reused.
- Nothing is ever sent automatically: WhatsApp/SMS still open one chat at a
  time, so each message needs its tap.

### Kacha/pakka bills
- New bill type picker: pakka GST invoice (`INV/yy-yy/NNNN`) or kacha
  no-GST bill (`KACHA/yy-yy/NNNN`, own sequence). Kacha hides GST/HSN and
  place-of-supply, prints without GSTIN or tax lines, posts to the khata
  and moves stock like pakka, and stays out of the GST summary.
- Credit notes can be raised against pakka or kacha bills.
- Profit & loss counts kacha sales (tax 0).

Verification so far: `./gradlew testDebugUnitTest` 66/66 (new:
`AutoReminderPolicyTest`, `BillTypeTest`) and `./gradlew assembleDebug`
succeeds. No new on-device run yet and no database migration (kacha reuses
the `kind` column).

## What's new

### Invoices
- **Edit an invoice** while it is unpaid. The invoice number, customer and
  financial year stay the same; the amount in the customer's khata updates
  with it.
- **Credit notes** for returned goods or discounts, numbered `CN/25-26/0001`.
  A credit note lowers what the customer owes and can't be more than what is
  left on the invoice.
- **Sell from stock.** Pick an invoice line from your stock items; the name
  and rate fill in and stock on hand is shown. Issuing the invoice takes the
  stock out, cancelling or a credit note puts it back. If there isn't enough
  stock, the invoice isn't saved.
- Cancelling an invoice or credit note now asks you to confirm.
- Credit notes print as "CREDIT NOTE" on the PDF, with the invoice they are
  against.

### Entries
- **Search** by customer name, phone, note, reference or exact amount.
- **Filters** for entry type, payment mode and date (today, last 7 days,
  this month).
- Older entries load with **Load more** (previously only the latest 50
  showed). Tap an entry to open that ledger.

### Reminders and due dates
- **Payment due date** on any account.
- **Daily alert** at about 9am listing customers whose payment is due or
  overdue. Names and amounts are hidden on the lock screen. Turn it off in
  Settings → Payment due alerts.
- Reminders list shows **overdue customers first** and when each one was last
  reminded.
- **Remind several at once:** select customers (or "Select due") and the app
  takes you through them one by one on WhatsApp or SMS.
- **Pick from contacts** when adding an account.

### Reports
New tabs on the Reports screen, each with **PDF and Excel (CSV) export**
(the existing summary can now be exported too):
- Profit & loss
- Ageing (what customers owe, by 0–30, 31–60, 61–90, 90+ days)
- GST summary by rate
- Day book
- Cash book
- Stock value

### Staff and security
- Staff permissions are now enforced everywhere in the app, not only by
  hiding buttons. A cashier can't create invoices, edit or reverse entries,
  or restore backups.
- Every entry shows **who recorded it**.
- **Activity log** (Settings → Activity log) shows every change and who made
  it. Owner and managers only.

## Fixes
- The invoice total didn't update while typing items.
- Invoice status showed as `ISSUED` / `PAID` instead of words (now Unpaid,
  Paid, Cancelled, in English and Hindi).
- WhatsApp reminders to 10-digit Indian numbers opened without the 91
  country code.
- Stock search treated `%` and `_` as wildcards.
- The About screen showed a fixed "1.0.0"; it now shows the installed
  version.

## Upgrading from 1.0.0
- **Make a backup before updating** (Settings → Backup). The database upgrade
  only adds new fields and has been tested from versions 1, 2 and 5, but a
  backup is the safe way to update a ledger.
- Entries made before 1.0.1 don't show who recorded them; old activity-log
  rows show "Unknown user".
- Backups made with 1.0.1 include the new fields. Backups from 1.0.0 still
  restore.
- **New permission:** notifications (Android 13 and later), asked for when you
  set a due date or turn on payment due alerts. The app works without it; you
  just won't get the daily alert.

## Known limits
- WhatsApp and SMS only let an app open one chat at a time, so "remind
  several" still needs a tap to send each message. The reminder history
  records that a reminder was opened, not that it was sent.
- Profit & loss is a simple estimate: invoice sales (before GST, less credit
  notes) minus payments to suppliers. The app doesn't record expenses or
  purchase cost.
- Stock value uses the sale rate, because purchase cost isn't recorded.
- The GST summary is by rate only. There is no B2B/B2C split because accounts
  have no GSTIN field. Check it against your GST filing.
- Cloud sync is not included; it needs a server (see
  [cloud-sync-design.md](cloud-sync-design.md)).

## Verification

Done for this release:
- `./gradlew assembleDebug` succeeds; the APK reports versionCode 2,
  versionName 1.0.1.
- Unit tests: 60/60 pass (new: `ReportsEngineTest`).
- On-device tests on SM-M536B (Android 16): 74/74 pass (new:
  `InvoiceStockPermissionTest`, `NewFeaturesDataTest`, `NewScreensUiTest`,
  `MigrationTest.migrate5To6KeepsInvoicesAndEntries`).

Still to do before publishing (from [release-guide.md](release-guide.md)):
- [ ] Manual pass of the main flow, plus: edit an invoice, issue a credit
      note against a stocked item, set a due date and check the next
      morning's alert, bulk-remind two customers, pick a contact, export each
      report.
- [ ] Airplane-mode pass of the same flow.
- [ ] Upgrade test: install 1.0.0 with real data, update to 1.0.1, check
      balances and invoices match.
- [ ] Check the UPI flow still never auto-confirms a payment.
- [ ] `./gradlew assembleRelease` / `bundleRelease` with the real signing
      config.

Not covered by automated tests: the contact picker, the notification itself
(the check for who is due is tested), and the hand-off to WhatsApp/SMS.
