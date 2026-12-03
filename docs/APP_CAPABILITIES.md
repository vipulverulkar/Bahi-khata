# Bahi Khata: What the App Can Do

Nov 28, 2026 · @vipul · updated Dec 1, 2026 (scheduled auto-reminders, kacha bills)

## Overview

Bahi Khata is an Android app that replaces the paper bahi khata: it tracks who owes you, whom you owe, and what you sold, with pakka GST invoices and kacha no-GST bills, stock and reports. Version 1.0.1 plus unreleased changes works fully offline; nothing leaves the phone unless you share or back it up.

- **For:** small shops, traders and service businesses in India, and people tracking personal lending and borrowing.
- **Languages:** English and Hindi, switchable at any time.
- **Several books in one app:** run separate businesses (or a personal book) side by side, each with its own data, settings and invoice numbering.

## Day-to-day khata

The core of the app is a ledger per person: record money in and out, and the balance updates everywhere at once.

| Area | What you can do |
| --- | --- |
| Dashboard | See total to receive and to pay (advances counted on the right side), today's money in and out, and recent entries. |
| Accounts | Add customers, suppliers, or people you lent to or borrowed from. Set an opening balance and its direction, a payment due date, and pick name and phone from contacts. Search by name or phone. Archive an account without losing its history (with a warning if money is still owed). |
| Record entries | Money received or paid, with payment mode (cash, UPI, bank, cheque, other), date, reference, notes and receipt photos. Tapping Save twice never creates a duplicate. |
| Ledger | Each account's history with running balance, debit and credit, and who recorded each entry. Filter by text or date and export the filtered view as PDF or CSV to share. |
| Fix mistakes | Edit an entry, or reverse it with a confirmation and a reason; every change is kept in the activity log. |
| Entries list | Search all entries by name, phone, note, reference or exact amount; filter by type, payment mode and date; load older entries 50 at a time. |

## Invoices and stock

Pakka and kacha bills post straight into the customer's khata and move stock, so the ledger, bills and shelf always agree.

- **Pakka GST invoices:** numbered per financial year (`INV/25-26/0001`), with HSN codes, standard GST rates, CGST + SGST or IGST for inter-state, round-off, due date and place of supply. Share as PDF with your logo and GSTIN.
- **Kacha no-GST bills** (`KACHA/25-26/0001`, own numbering): informal estimates with no tax, no HSN and no GSTIN on the PDF. They add to the khata and move stock exactly like pakka bills but stay out of the GST summary.
- **Linked to the khata:** issuing adds the amount to what the customer owes; "Mark paid" records the payment; cancelling reverses both.
- **Edit while unpaid:** change items, dates and notes; the number and customer stay fixed and the khata amount follows.
- **Credit notes** (`CN/25-26/0001`) for returns or discounts, up to what is left on the invoice or kacha bill. They lower what the customer owes.
- **Sell from stock:** pick a line from your stock items to fill its name and rate. Issuing takes the stock out, cancelling or a credit note puts it back, and a bill that would go below zero stock isn't saved.
- **Inventory:** stock items with SKU, unit, sale rate and reorder level; low-stock flag; every stock change kept as a movement with its reason.

## Getting paid

The app tells you who to chase and makes asking easy, but it never sends a message on its own.

- **Reminders list:** only people who owe you, overdue first, with when each was last reminded.
- **Message:** an English or Hindi template with the name, your business and the amount, sent by WhatsApp, SMS or any app through Share. Your wording is saved and reused.
- **Remind several:** select customers (or "Select due") and step through them one at a time on WhatsApp or SMS — or tap the one-tap "Auto" button to queue everyone due at once.
- **Due dates and daily alert:** set a payment due date on an account; at about 9am the app lists customers who are due, overdue, or due within your lead time (due-only, 1, 3 or 7 days ahead, in Settings). Tapping the alert opens Reminders directly. Names and amounts are hidden on the lock screen, and the alert can be turned off in Settings.
- **UPI collection:** your UPI ID turns into a payment link and QR code. A payment is never marked received automatically; you record it once you see the money.

## Reports

Seven reports, each exportable as PDF or Excel (CSV) for your accountant.

| Report | What it answers |
| --- | --- |
| Summary | Money in, money out and net for any date range, with a chart and filters by account, type and payment mode. Jumps to the current financial year in one tap. |
| Profit & loss | Bill sales before GST (pakka plus kacha, less credit notes) minus payments to suppliers, plus GST collected. A simple estimate. |
| Ageing | Who owes what, split into 0–30, 31–60, 61–90 and 90+ days. |
| GST summary | Taxable value, CGST, SGST and IGST by rate for pakka invoices issued, less credit notes. Kacha bills are excluded. |
| Day book | Every entry in the period: money in, money out, and khata-only changes such as sales on credit. |
| Cash book | Cash entries only, with opening cash, running balance and closing cash. |
| Stock value | Each item's quantity times its sale rate, and the total. |

## Staff, security and privacy

Staff can share the phone safely: each signs in with their own PIN and can only do what their role allows.

| What | Owner | Manager | Cashier |
| --- | --- | --- | --- |
| Record money in and out, adjust stock counts, view and export reports | Yes | Yes | Yes |
| Edit or reverse entries, manage accounts and stock items | Yes | Yes | No |
| Create invoices and credit notes, mark paid or cancel | Yes | Yes | No |
| Settings, business details, backup and restore, activity log | Yes | Yes | No |
| Add or change staff | Yes | No | No |

These rules are checked inside the app's data layer, not just by hiding buttons, and a staff member only sees their own business.

- **App lock:** PIN with fingerprint or face unlock; locks again after 30 seconds in the background; "Lock / switch user" in Settings.
- **Wrong PINs:** longer waits after repeated tries, and changing the phone's clock doesn't skip them. A forgotten owner PIN can be reset with fingerprint/face, or by erasing everything.
- **Privacy:** balances are hidden from screenshots and the recent-apps preview (can be turned off).
- **Activity log:** every entry, edit, reversal, invoice and stock change, with who did it and when.

## Backup and your data

Everything lives on the phone, and an encrypted backup brings it all back on any phone.

- **Password-protected backups** (AES-256 encryption) with a password you choose.
- **Complete:** every business, account, entry, invoice, credit note, stock item, staff member, setting and activity-log row, plus receipt photos and logos.
- **Keep a copy off the phone:** save a backup anywhere, or have a copy made every day into a folder you pick (such as a cloud-synced folder).
- **Restore on any phone** with the password. Restoring twice never duplicates records.
- **Works offline:** no account, sign-up or internet needed.

## How it compares on the Play Store

Free apps with tens of millions of users already cover this market, so Bahi Khata stands out only on privacy, offline use and staff control. Install figures and prices below come from third-party trackers and comparison sites, which don't always agree; check the live store pages.

| App | Focus | Scale | Price |
| --- | --- | --- | --- |
| Khatabook | Ledger, GST/non-GST invoices shared on WhatsApp, payment links, inventory, GST reports | 50M+ installs, rated 4.4 | Free; paid tier reported |
| OkCredit | Udhar ledger, automatic and bulk SMS/WhatsApp reminders, UPI, billing, stock, loans, 11 languages | Says 30M+ businesses | Free basic plan; Premium adds unlimited SMS |
| Vyapar | Full GST accounting and invoicing, inventory, multi-user, desktop too | 10M+ installs, rated 4.8 | Paid plans |
| myBillBook | GST billing, inventory, custom invoices | 10M+ installs, rated 4.4 | Paid plans |
| Bahi Khata | Ledger, pakka/kacha bills with stock and credit notes, scheduled reminders, staff roles, seven reports, encrypted backups | Not yet published | Free |

| | Bahi Khata | Khatabook / OkCredit |
| --- | --- | --- |
| Account needed | None: no sign-up or phone number | Phone number login |
| Where data lives | Only on your phone, plus backups you control | Their servers |
| Works without internet | Fully | Mostly needs internet |
| Staff permissions and activity log | Owner / manager / cashier, enforced in the data layer, with a log of who changed what | Varies; no activity log seen in their listings |
| Credit notes, ageing, cash book, day book | Yes | Partly; Vyapar is closest |
| Automatic SMS to customers | No: the daily alert and one-tap queue prepare everything, but you still tap send on each message | Yes, including a record of each entry |
| Cloud sync / several phones | No | Yes |
| Languages | 2 (English, Hindi) | Up to 11 |
| Loans, payment collection, brand trust | None | Yes |

**Where Bahi Khata can win:** a privacy-first khata with no account, for owners who don't want customer balances on someone else's server; shops with several staff who need roles and an audit trail; or a branded app for one business, a group of shops or a trade association.

**What it needs to compete head-on:** cloud sync across phones, automatic SMS or WhatsApp entry records to customers, more Indian languages, GSTIN on accounts, purchase cost and expenses, and a Play Store listing with a privacy policy. Kacha/pakka billing and scheduled reminders are now done.

## Not yet available and known limits

- **No cloud sync or multi-phone use yet.** It needs a server, which hasn't been chosen.
- **Android only;** no iPhone or web version.
- **Reminders need a tap per message:** WhatsApp and SMS let an app open only one chat at a time. The daily alert, lead-time setting and one-tap queue remove the finding work, but not the per-message tap.
- **Profit & loss is an estimate:** the app doesn't record expenses or what stock cost you.
- **Stock is valued at sale rate,** because purchase cost isn't recorded.
- **GST summary is by rate only;** there is no B2B/B2C split because accounts have no GSTIN field. Check it against your GST filing.

## Sources

- [SaaSworthy: Vyapar vs KhataBook vs OkCredit vs myBillBook](https://www.saasworthy.com/compare/vyapar-vs-khatabook-vs-okcredit-vs-mybillbook?pIds=2841%2C8396%2C31224%2C34992)
- [SourceForge comparison](https://sourceforge.net/software/compare/KhataBook-vs-OkCredit-vs-Vyapar-vs-myBillBook/)
- [UdyogBook: Best GST billing apps 2026](https://udyogbook.in/blog/best-gst-billing-app-android-india-2026)
- [Vyop: Best billing software India 2026](https://vyop.in/best-billing-software-india)
- [AppBrain listing (Khatabook installs and rating)](https://www.appbrain.com/app/khata-billing-easy-invoicing/com.khata.billing)
- [OkCredit site](https://okcredit.in), [payment reminders](https://okcredit.in/payment-reminder-app) and [FAQ](https://okcredit.in/faq)
