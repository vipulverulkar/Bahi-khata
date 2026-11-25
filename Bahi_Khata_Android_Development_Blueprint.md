# Bahi Khata -- Final Android Application Development Blueprint

**Product:** Bahi Khata\
**Platform:** Android\
**Technology:** Kotlin + Jetpack Compose + Material Design 3\
**Audience:** Indian shopkeepers, small businesses, and individuals\
**Storage:** Offline-first with optional encrypted cloud backup\
**Languages:** English and Hindi\
**Currency:** INR (₹) by default\
**Architecture:** Clean Architecture + MVVM\
**Database:** Room / SQLite

------------------------------------------------------------------------

## 1. Product vision

Build a modern, professional, bilingual digital ledger that replaces
traditional paper-based Bahi Khata books. Users must be able to manage
personal lending and borrowing as well as business customer receivables
and supplier payables.

Core user journey: open the app, select a business or personal ledger,
add an account, record a transaction, see the updated balance, and share
a statement within a few seconds.

The core accounting experience must work without an internet connection.
Room is the local source of truth. Cloud backup and synchronization are
optional extensions and must never block local accounting operations.

### Operating modes

**Business Khata** - For retailers, wholesalers, shopkeepers, traders,
and service providers. - Customer receivables and supplier payables. -
Business accounts, sales/payment tracking, and multiple business
profiles.

**Personal Khata** - Track money lent to friends or family. - Track
money borrowed and repayments. - Maintain personal contacts, payment
history, and outstanding balances.

Both modes share the ledger engine but use different account
relationship types and terminology.

## 2. Final product configuration

  Area                   Specification
  ---------------------- ----------------------------------------------------
  App name               Bahi Khata
  Package name           `com.bahikhata.app`
  Platform               Android
  Language               Kotlin
  UI                     Jetpack Compose
  Design                 Material Design 3
  Architecture           Clean Architecture + MVVM
  Database               Room / SQLite
  Preferences            DataStore
  Dependency injection   Hilt
  Navigation             Navigation Compose
  Async operations       Kotlin Coroutines + Flow
  Background jobs        WorkManager
  Security               Android Keystore + BiometricPrompt
  Documents              Android PdfDocument or suitable maintained library
  Serialization          Kotlin Serialization
  Images                 Coil
  Testing                JUnit, MockK, Room tests, Compose UI tests
  Minimum Android        API 26 (Android 8.0)
  Target Android         Latest stable SDK at release
  Currency               INR, configurable
  Languages              English and Hindi
  Storage                Offline-first; optional encrypted backup/sync

Use stable, mutually compatible library versions, Gradle Kotlin DSL, and
a Version Catalog (`gradle/libs.versions.toml`). Verify current Android
and library recommendations before implementation.

## 3. Architecture

Use Clean Architecture with MVVM.

### Layers

**Presentation** - Jetpack Compose screens and reusable components. -
ViewModels. - Immutable UI state and UI events. - Navigation.

**Domain** - Business models. - Repository interfaces. - Use cases. -
Accounting rules and financial calculation engine. - Validation rules.

**Data** - Room entities and DAOs. - Repository implementations. -
Mappers. - DataStore. - Backup and synchronization data sources.

### Architecture rules

1.  Compose screens must never access Room DAOs directly.
2.  ViewModels must not implement accounting calculations.
3.  Domain use cases own business rules.
4.  Repository implementations handle persistence.
5.  Room is the primary source of truth.
6.  Cloud synchronization must not block local transactions.
7.  Financial writes must be atomic and consistent.
8.  Expose reactive data using Kotlin Flow / StateFlow.
9.  Use Hilt for dependency injection.
10. Keep external integrations behind interfaces.

### Suggested package structure

``` text
BahiKhata/
├── app/
│   └── src/main/
│       ├── java/com/bahikhata/app/
│       │   ├── BahiKhataApplication.kt
│       │   ├── MainActivity.kt
│       │   ├── core/
│       │   │   ├── common/
│       │   │   ├── database/
│       │   │   ├── datastore/
│       │   │   ├── designsystem/
│       │   │   ├── navigation/
│       │   │   ├── security/
│       │   │   ├── localization/
│       │   │   └── util/
│       │   ├── data/
│       │   │   ├── local/dao/
│       │   │   ├── local/entity/
│       │   │   ├── local/database/
│       │   │   ├── repository/
│       │   │   └── mapper/
│       │   ├── domain/
│       │   │   ├── model/
│       │   │   ├── repository/
│       │   │   ├── usecase/
│       │   │   └── accounting/
│       │   ├── feature/
│       │   │   ├── onboarding/
│       │   │   ├── authentication/
│       │   │   ├── business/
│       │   │   ├── dashboard/
│       │   │   ├── accounts/
│       │   │   ├── transactions/
│       │   │   ├── ledger/
│       │   │   ├── payments/
│       │   │   ├── reminders/
│       │   │   ├── reports/
│       │   │   ├── documents/
│       │   │   ├── backup/
│       │   │   └── settings/
│       │   └── di/
│       ├── res/values/strings.xml
│       └── res/values-hi/strings.xml
├── gradle/libs.versions.toml
├── docs/
│   ├── architecture.md
│   ├── database-schema.md
│   ├── accounting-rules.md
│   ├── ui-guidelines.md
│   └── release-guide.md
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
└── README.md
```

Start as a single Gradle application module with feature-based packages.
Extract independent Gradle modules when project size and build times
justify it.

## 4. Application modules

1.  Onboarding -- first-time setup and profile creation.
2.  Authentication -- PIN and biometric protection.
3.  Business Management -- multiple independent business profiles.
4.  Personal Khata -- personal lending and borrowing.
5.  Dashboard -- financial overview.
6.  Accounts -- customers, suppliers, and personal contacts.
7.  Transactions -- money received, money paid, adjustments, reversals.
8.  Ledger -- running balances and transaction history.
9.  Payments -- UPI intent and QR initiation.
10. Reminders -- WhatsApp and Android sharing flows.
11. Reports -- financial reports and analytics.
12. Documents -- PDF and CSV exports.
13. Backup -- encrypted backup and restoration.
14. Settings -- language, theme, security, and preferences.

## 5. Multi-business support

Users can create multiple independent workspaces, for example: - ABC
General Store - XYZ Wholesale - Personal Khata

Each business must have separate: - Accounts. - Transactions. - Opening
balances. - Reports. - Business profile. - Preferences and
financial-year settings.

Provide a business switcher in the dashboard. Switching businesses must
refresh all business-scoped screens and queries. Every business-owned
table must include a `businessId` or be reachable through an
account/business relationship that enforces equivalent isolation.

Never mix transactions from different businesses except in an explicitly
requested consolidated report. Add tests proving business isolation.

## 6. Accounting model and financial rules

### Account relationship types

-   `CUSTOMER_RECEIVABLE`: customer owes the business.
-   `SUPPLIER_PAYABLE`: business owes supplier.
-   `PERSONAL_LENT`: another person owes the user.
-   `PERSONAL_BORROWED`: user owes another person.

### Balance convention

Use a signed, direction-aware internal balance model and clear
user-facing labels. Positive/negative signs must never be ambiguous in
the UI.

For customer receivables:

`Closing = Opening + Money Paid - Money Received`

For supplier payables:

`Closing = Opening + Money Received - Money Paid`

For personal lending:

`Closing = Opening + Money Given - Money Received`

For personal borrowing:

`Closing = Opening + Money Received - Money Repaid`

Examples:

**Customer** - Opening balance: ₹5,000 - Money received: ₹2,000 - Money
paid: ₹500 - Closing receivable: ₹3,500

**Supplier** - Opening payable: ₹10,000 - Money paid: ₹4,000 - Money
received/refund: ₹500 - Closing payable: ₹5,500

**Personal lent** - Opening lent: ₹5,000 - Received back: ₹2,000 -
Closing receivable: ₹3,000

**Personal borrowed** - Opening borrowed: ₹5,000 - Repaid: ₹2,000 -
Closing payable: ₹3,000

Define debit and credit presentation consistently for each account
relationship. Do not use one ambiguous debit/credit convention across
all relationship types without mapping it clearly.

### Money precision

-   Store money as integer minor units (paise for INR).
-   Never use `Float` or `Double` for financial arithmetic.
-   Validate decimal input and convert to paise using `BigDecimal` or
    safe integer parsing.
-   Use checked arithmetic such as `Math.addExact` /
    `Math.multiplyExact` where appropriate.
-   Define currency scale explicitly if supporting currencies other than
    INR.
-   Format display using Indian locale conventions, e.g. `₹1,25,000.00`.

Illustrative value object:

``` kotlin
@JvmInline
value class Money(val paise: Long) {
    operator fun plus(other: Money) =
        Money(Math.addExact(paise, other.paise))

    operator fun minus(other: Money) =
        Money(Math.subtractExact(paise, other.paise))

    companion object {
        val ZERO = Money(0)
    }
}
```

### Transaction types

-   `RECEIVED`
-   `PAID`
-   `OPENING_BALANCE`
-   `ADJUSTMENT`
-   `REVERSAL`

Transactions must be ordered deterministically by transaction date,
creation timestamp, and stable unique ID. Edits must recalculate
affected running balances and reports. Prefer audited correction or
reversal records over silent financial-history replacement.

Maintain audit history including action, previous values, new values,
timestamp, and reason where appropriate. Prevent duplicate submissions
using idempotency keys or unique operation identifiers.

## 7. Database design

Use Room with foreign keys, indexes, constraints, and migrations from
the first release.

### UserEntity

  Field       Type      Notes
  ----------- --------- -------------
  id          Long      Primary key
  name        String    User name
  mobile      String?   Optional
  email       String?   Optional
  createdAt   Long      Timestamp

### BusinessEntity

  Field          Type      Notes
  -------------- --------- ------------------------
  id             Long      Primary key
  uuid           String    Stable sync identifier
  userId         Long      Owner
  name           String    Business name
  mode           String    BUSINESS / PERSONAL
  address        String?   Optional
  gstin          String?   Optional
  logoPath       String?   Local path
  currencyCode   String    Default INR
  isActive       Boolean   Active status
  createdAt      Long      Timestamp
  updatedAt      Long      Timestamp

### AccountEntity

  Field                 Type      Notes
  --------------------- --------- -----------------------------------------
  id                    Long      Primary key
  uuid                  String    Stable sync identifier
  businessId            Long      Business reference
  name                  String    Account name
  relationshipType      String    Customer/supplier/personal relationship
  phone                 String?   Optional
  email                 String?   Optional
  address               String?   Optional
  openingBalanceMinor   Long      Paise
  notes                 String?   Optional
  isActive              Boolean   Archive status
  createdAt             Long      Timestamp
  updatedAt             Long      Timestamp

### TransactionEntity

  Field             Type      Notes
  ----------------- --------- -----------------------------------------
  id                Long      Primary key
  uuid              String    Stable sync identifier
  businessId        Long      Business reference
  accountId         Long      Account reference
  transactionType   String    RECEIVED / PAID / ADJUSTMENT / REVERSAL
  amountMinor       Long      Paise; validate positive amount
  paymentMode       String    CASH / UPI / BANK / CHEQUE / OTHER
  transactionDate   Long      Date/time representation
  referenceNumber   String?   Optional
  description       String?   Optional
  notes             String?   Optional
  createdAt         Long      Timestamp
  updatedAt         Long      Timestamp
  version           Int       Optimistic version
  isReversed        Boolean   Reversal state
  idempotencyKey    String?   Duplicate prevention

### Additional entities

-   `AttachmentEntity`: transaction receipt/document reference, MIME
    type, local path.
-   `ReminderEntity`: account, creation time, channel, message template
    metadata, status.
-   `BusinessSettingsEntity`: language, financial year, business
    preferences.
-   `AppSettingsEntity`: user-level preferences.
-   `AuditLogEntity`: financial changes and reversals.
-   `BackupRecordEntity`: backup history, timestamp, status,
    checksum/metadata.
-   `SyncMetadataEntity`: sync state, version, server identifier,
    deletion tombstones.
-   `DeviceSessionEntity`: optional local device/session metadata; do
    not store secrets here.

### Database requirements

-   Composite indexes for business/account/date filtering.
-   Foreign keys and appropriate delete/update behavior.
-   Atomic database transactions for related financial operations.
-   Soft deletion or archival for accounts.
-   Preserve historical financial records.
-   Prevent account deletion when financial history exists unless an
    explicit archival process is used.
-   Implement schema migrations and migration tests.
-   Store timestamps consistently (prefer UTC instants) and display in
    local time.
-   Use stable UUIDs for cloud synchronization.
-   Validate that transaction `businessId` matches the referenced
    account's business.

## 8. UI/UX design system

Use a modern, professional green-and-white design with Material Design
3.

### Suggested colors

  Purpose                  Color
  ------------------------ -----------
  Primary                  `#166534`
  Secondary / success      `#16A34A`
  Warning                  `#F59E0B`
  Error / paid indicator   `#DC2626`
  Background               `#F8FAFC`
  Surface                  `#FFFFFF`
  Primary text             `#1E293B`
  Secondary text           `#64748B`

### UI standards

-   8dp spacing grid.
-   Minimum 48dp touch targets.
-   Card corners around 12--16dp.
-   Clear debit/credit colors and labels.
-   Accessible color contrast.
-   Responsive layouts for different Android screen sizes.
-   Light and dark themes.
-   Reusable components.
-   Loading, empty, success, and error states.
-   Avoid unnecessary animations and excessive decoration.

### Typography

-   Roboto for English.
-   Noto Sans Devanagari or an appropriate Hindi-capable font.
-   Medium/semibold headings.
-   Semibold financial amounts.
-   Regular supporting text.

## 9. Screen specifications

### 9.1 Splash and onboarding

Screens: 1. Splash and branding. 2. Welcome. 3. Language selection. 4.
Personal or business profile selection. 5. Business information. 6. PIN
setup. 7. Optional biometric setup. 8. Dashboard introduction.

Allow skipping optional steps. Do not require cloud registration for
offline use.

### 9.2 Dashboard

Show: - Greeting and active business switcher. - Total receivable. -
Total payable. - Today's money received. - Today's money paid. -
Customer and supplier counts. - Recent transactions. -
Overdue/outstanding accounts. - Monthly activity graph. - Quick actions:
Add Customer, Add Supplier, Money Received, Money Paid, Reports, Share
Statement.

All dashboard figures must be derived from actual database records,
never hardcoded.

### 9.3 Accounts

Tabs: - All. - Customers. - Suppliers. - Personal.

Each row: - Initial/avatar. - Name. - Mobile number. - Current balance
with direction label. - Last transaction date. - Account status.

Features: - Search and debounce. - Sort alphabetically or by balance. -
Filter outstanding/settled. - Add, edit, archive. - Account details and
ledger.

### 9.4 Add/Edit account

Fields: - Account name. - Phone. - Email. - Address. - Relationship
type. - Opening balance amount. - Opening balance direction. - Notes.

Validate required name, amount, and relationship. Make opening balance
direction explicit.

### 9.5 Money Received / Money Paid

Fields: - Account selection. - Amount with numeric keypad. - Transaction
date. - Payment mode. - Reference number. - Description. - Notes. -
Optional receipt attachment.

Show current balance before saving. On save: 1. Validate. 2. Write
transaction atomically. 3. Update/recompute affected balance. 4. Refresh
ledger and dashboard through Flow. 5. Show confirmation. 6. Offer
receipt or statement sharing.

### 9.6 Account ledger

Header: - Account name. - Contact number. - Current outstanding with
clear direction. - Call and WhatsApp share actions.

Ledger rows: - Date. - Description. - Transaction type. - Debit. -
Credit. - Running balance.

Features: - Date filters. - Search. - Transaction details. - Audited
edit/correction. - Reversal. - Money received/paid. - PDF statement. -
Share statement.

### 9.7 WhatsApp reminders

Features: - Select account. - Outstanding amount preview. -
English/Hindi templates. - Editable message. - Insert customer and
business names. - Open WhatsApp or Android Sharesheet. - Copy
reminder. - Reminder history.

Example:

``` text
Namaste Rahul ji,

Your outstanding balance with ABC Store is ₹3,500.

Please make the payment at your convenience.

Thank you.
```

Opening WhatsApp does not prove delivery. Do not send unsolicited
messages or claim delivery without evidence.

### 9.8 UPI QR and payment initiation

Allow: - Merchant UPI ID configuration. - Merchant name. - Default
description. - Generate UPI payment intent. - Generate/display QR
code. - Enter amount and reference. - Launch installed UPI apps. -
Return to app and record payment status.

Example UPI URI construction:

``` kotlin
val uri = Uri.Builder()
    .scheme("upi")
    .authority("pay")
    .appendQueryParameter("pa", upiId)
    .appendQueryParameter("pn", merchantName)
    .appendQueryParameter("am", amount)
    .appendQueryParameter("cu", "INR")
    .appendQueryParameter("tn", description)
    .build()
```

A UPI app returning to Bahi Khata is not proof of successful payment. Do
not automatically mark an intent payment as confirmed based only on a
callback or return URI. Require verified provider confirmation or
explicit manual confirmation with clear unverified status. Automated
confirmation requires a suitable payment provider and server-side
verification.

### 9.9 Reports

Reports: 1. Daily transactions. 2. Weekly transactions. 3. Monthly
transactions. 4. Yearly transactions. 5. Customer outstanding. 6.
Supplier outstanding. 7. Money received. 8. Money paid. 9. Account-wise
ledger. 10. Payment mode summary.

Filters: - Start/end date. - Business. - Account. - Relationship. -
Transaction type. - Payment mode.

Show totals, transaction counts, net balance, and charts. All reports
must reconcile with the ledger.

### 9.10 PDF and CSV

PDF should contain: - Business logo/name/contact. - Account name and
relationship. - Statement period. - Opening balance. - Transaction
table. - Debit and credit. - Closing balance and direction. - Generation
timestamp.

Support PDF sharing, printing, CSV export, and receipt generation. Embed
an appropriate Hindi font so Devanagari glyphs render correctly.
Generate large documents off the main thread.

### 9.11 Settings

-   Business profile and business switcher.
-   Language.
-   Theme.
-   Currency and date format.
-   Financial year.
-   Default payment mode.
-   Notification preferences.
-   PIN management.
-   Biometric lock.
-   Backup and restore.
-   Export/import.
-   About, privacy policy, and terms.

## 10. Navigation

Five bottom destinations: 1. Home. 2. Accounts. 3. Entries /
Transactions. 4. Reports. 5. Settings.

Add a prominent floating action button for recording a transaction.

Navigation tree:

``` text
Home
 ├── Business Switcher
 ├── Financial Summary
 └── Recent Transactions

Accounts
 ├── Customers
 ├── Suppliers
 ├── Personal Contacts
 └── Account Details
      └── Ledger

Entries
 ├── Money Received
 ├── Money Paid
 ├── Transaction History
 └── Transaction Details

Reports
 ├── Daily
 ├── Monthly
 ├── Outstanding
 └── Account Statements

Settings
 ├── Business Profiles
 ├── Language
 ├── Security
 ├── Backup
 └── About
```

Use Navigation Compose and type-safe routes where supported. Support
back navigation, state restoration, and appropriate deep links.

## 11. English and Hindi localization

Use Android resource-based localization, not hardcoded UI strings.

``` text
app/src/main/res/
    values/strings.xml
    values-hi/strings.xml
```

Example translations:

  English            Hindi
  ------------------ -----------
  Home               होम
  Accounts           खाते
  Customers          ग्राहक
  Suppliers          सप्लायर
  Money Received     पैसे मिले
  Money Paid         पैसे दिए
  You Will Receive   आपको लेने हैं
  You Need to Pay    आपको देने हैं
  Outstanding        बकाया
  Transactions       लेन-देन
  Reports            रिपोर्ट
  Settings           सेटिंग्स

Requirements: - English default. - Hindi selectable in settings. -
Immediate language update without losing important navigation state. -
Indian currency formatting and number grouping. - Localized date
formatting. - Devanagari font support. - Persist language preference. -
Translate validation, errors, notifications, PDF labels, and reminder
templates.

## 12. Security

Use Android Keystore and AndroidX BiometricPrompt.

-   Never store PIN in plaintext.
-   Store a securely derived PIN verifier using an appropriate
    password-hashing/KDF approach and per-user salt.
-   Throttle repeated failed attempts and implement temporary lockout.
-   Use biometric authentication on supported devices.
-   Define inactivity timeout and protected-screen behavior.
-   Offer a secure recovery process.
-   Avoid logging financial or personal information.
-   Protect backup encryption keys.
-   Exclude sensitive data from ordinary Android backup unless
    explicitly protected by the app's encrypted backup design.
-   Consider screenshot protection for selected sensitive screens as a
    user setting.
-   Do not claim biometric support on devices without supported
    hardware.

## 13. Offline-first and optional cloud backup

### Local-first behavior

All core functions must work offline: - Add/edit/archive accounts. -
Record transactions. - View ledgers. - Calculate balances. - Generate
reports. - Create PDF/CSV. - Export and restore local backup.

### Optional backup

Support: - Manual encrypted backup. - Scheduled backup. - Restore and
device migration. - Backup history. - Integrity/checksum validation. -
Sync status and retry.

A backup should include business profiles, accounts, transactions,
attachments, settings, and required metadata.

Use authenticated encryption such as AES-256-GCM. Protect keys using
Android Keystore and provide a secure recovery mechanism for moving
backups to another device. A device-only key that cannot be recovered
elsewhere is not a complete migration strategy.

### Future multi-device sync

Design for: - Stable UUIDs. - Outbox-based synchronization. -
Idempotency. - Server-side authorization. - Version numbers. - Conflict
detection/resolution. - Soft-delete tombstones. - Audit history.

Treat backup and multi-device synchronization as separate capabilities.
Cloud services must remain optional.

## 14. Performance and reliability

-   Use Flow for reactive database updates.
-   Use LazyColumn for long lists.
-   Paginate large histories.
-   Debounce search.
-   Move PDF/report work off the main thread.
-   Use appropriate coroutine dispatchers.
-   Index database queries.
-   Avoid unnecessary recomposition.
-   Prevent duplicate transaction submissions.
-   Handle process death and interrupted backup/restore.
-   Run database consistency checks after restore.
-   Keep UI responsive on lower-end Android devices.

## 15. Testing and quality assurance

### Unit tests

-   Money parsing and formatting.
-   Customer balance.
-   Supplier balance.
-   Personal lent/borrowed balance.
-   Opening balances.
-   Running balance.
-   Transaction ordering.
-   Transaction edit and reversal.
-   Date filters.
-   Report totals.
-   Overflow and invalid amounts.

### Database tests

-   DAO insert/update/archive.
-   Foreign keys.
-   Business/account isolation.
-   Unique constraints and idempotency.
-   Migrations.
-   Atomic financial writes.
-   Backup/restore consistency.

### UI tests

-   Onboarding.
-   Language switching.
-   Business switching.
-   Customer/supplier creation.
-   Money received and paid.
-   Ledger.
-   Reports.
-   PIN and biometric flows.
-   WhatsApp sharing.
-   UPI intent launch.
-   PDF sharing.

### Integration tests

-   New account appears in account list.
-   Transaction updates ledger and dashboard.
-   Editing/reversing transaction recalculates balances.
-   Reports match ledger.
-   PDF matches database records.
-   App restart preserves transactions.
-   Core functionality works with network disabled.
-   Business data never leaks across workspaces.
-   Backup restores all required records.

### Critical accounting acceptance cases

  Test                                      Expected result
  ----------------------------------------- -------------------
  Customer opening ₹5,000                   ₹5,000 receivable
  Customer receives ₹2,000                  ₹3,000 receivable
  Customer paid ₹500                        ₹3,500 receivable
  Supplier opening ₹10,000                  ₹10,000 payable
  Supplier paid ₹4,000                      ₹6,000 payable
  Supplier refund ₹500                      ₹5,500 payable
  Personal lent ₹5,000, received ₹2,000     ₹3,000 receivable
  Personal borrowed ₹5,000, repaid ₹2,000   ₹3,000 payable

Release is blocked by any failing financial calculation, cross-business
data leak, unverified UPI payment marked confirmed, lost transaction, or
broken backup restore.

## 16. Development roadmap: 15 phases

### Phase 1 -- Foundation and Android Studio setup

-   Create Kotlin Android project.
-   Configure Gradle and Version Catalog.
-   Add Compose Material 3, Hilt, Navigation, Room, DataStore.
-   Set minimum SDK 26.
-   Create themes, navigation shell, and reusable components.
-   Deliver: compilable starter app.

### Phase 2 -- Database and data layer

-   Create Room entities and DAOs.
-   Add foreign keys and indexes.
-   Implement database and migrations.
-   Create repository interfaces/implementations and mappers.
-   Deliver: tested local persistence.

### Phase 3 -- Financial calculation engine

-   Implement Money value object.
-   Implement relationship types and balance rules.
-   Implement running balances, ordering, adjustments, and reversals.
-   Add comprehensive unit tests.
-   Deliver: UI-independent accounting engine.

### Phase 4 -- Onboarding and security

-   Splash, language selection, profile setup.
-   PIN and optional biometric.
-   Secure preferences and authentication state.
-   Deliver: working onboarding and app lock.

### Phase 5 -- Multi-business management

-   Create/edit/archive businesses.
-   Business switcher.
-   Isolate account and transaction data.
-   Add isolation tests.
-   Deliver: independent workspaces.

### Phase 6 -- Dashboard

-   Financial cards.
-   Today's received/paid.
-   Recent transactions and outstanding accounts.
-   Charts backed by database queries.
-   Deliver: live dashboard.

### Phase 7 -- Account management

-   Customer, supplier, and personal contacts.
-   Create/edit/archive.
-   Search, sort, filter, details.
-   Deliver: complete account management.

### Phase 8 -- Transactions

-   Received, paid, opening balance, adjustments.
-   Validation, attachments, idempotency.
-   Audited corrections and reversals.
-   Atomic database writes.
-   Deliver: working accounting workflow.

### Phase 9 -- Ledger

-   Transaction history.
-   Running balances.
-   Date filters.
-   Debit/credit mapping.
-   Account summaries and statements.
-   Deliver: complete ledger.

### Phase 10 -- UPI and WhatsApp

-   Merchant UPI configuration.
-   QR generation and payment intent.
-   Payment status handling.
-   Reminder templates in English/Hindi.
-   WhatsApp/Sharesheet integration.
-   Deliver: payment initiation and reminders.

### Phase 11 -- Reports

-   Daily, weekly, monthly, yearly.
-   Outstanding and account-wise reports.
-   Payment mode summaries.
-   Charts and filters.
-   Deliver: reconciled reports.

### Phase 12 -- PDF and CSV

-   PDF statements and receipts.
-   Hindi font embedding.
-   CSV export.
-   Share and print.
-   Deliver: shareable documents.

### Phase 13 -- Backup and restore

-   Encrypted export/import.
-   Integrity validation.
-   Duplicate import handling.
-   Backup history.
-   Optional cloud integration and sync metadata.
-   Deliver: tested data protection.

### Phase 14 -- Localization and UX

-   English/Hindi strings.
-   Number/date/currency formatting.
-   Dark theme, accessibility, responsive layouts.
-   Empty/error/loading states.
-   Deliver: polished bilingual experience.

### Phase 15 -- QA and release

-   Unit, database, UI, and integration tests.
-   Offline and security testing.
-   Performance profiling.
-   Signed APK and AAB.
-   README and release guide.
-   Deliver: release-ready Android project.

## 17. Recommended release strategy

### Release 1 -- Core Bahi Khata

-   Onboarding and PIN.
-   Business and personal profiles.
-   Multi-business support.
-   Customer and supplier management.
-   Money received and paid.
-   Ledger and running balances.
-   Dashboard.
-   English and Hindi.

### Release 2 -- Advanced features

-   UPI QR payment initiation.
-   WhatsApp reminders.
-   PDF and CSV statements.
-   Financial reports.
-   Biometric authentication.
-   Encrypted backup and restore.

### Release 3 -- Cloud and expansion

-   Optional cloud backup.
-   Multi-device synchronization.
-   Staff accounts and permissions.
-   GST and invoices.
-   Inventory management.
-   Advanced analytics.

Do not make Firebase or cloud services mandatory for Release 1. First
establish a reliable local accounting engine.

## 18. Release configuration and deliverables

Suggested configuration: - Application name: Bahi Khata - Package:
`com.bahikhata.app` - Version name: `1.0.0` - Version code: `1` -
Minimum SDK: `26` - Target SDK: latest stable Android SDK at release -
Language: Kotlin - UI: Jetpack Compose - Database: Room

Deliver: 1. Complete Android Studio project. 2. Kotlin source code. 3.
Jetpack Compose UI. 4. Room database and migrations. 5. MVVM/Clean
Architecture implementation. 6. Hilt dependency injection. 7.
Navigation. 8. Financial calculation engine. 9. Business/personal
account management. 10. Transaction and ledger functionality. 11.
Dashboard and reports. 12. UPI intent/QR initiation. 13. WhatsApp
reminders. 14. PDF and CSV export. 15. PIN and biometric security. 16.
Backup and restore. 17. English and Hindi resources. 18. Unit, database,
UI, and integration tests. 19. README and setup guide. 20. Signed
release APK and Android App Bundle configuration.

## 19. AI coding agent operating instructions

The complete specification is the source of truth. Work incrementally;
do not attempt to generate the entire application in one enormous
response.

### Coding rules

-   Write complete, compilable Kotlin files.
-   Include package declarations and imports.
-   Give exact file paths.
-   Include required Gradle dependencies.
-   Use meaningful names and SOLID principles.
-   Avoid deprecated APIs and unnecessary dependencies.
-   Never hardcode financial values.
-   Never place accounting logic in Composables.
-   Never access DAOs directly from UI.
-   Do not log sensitive data.
-   Do not use fake implementations for core features.

### Phase management

Maintain `DEVELOPMENT_PROGRESS.md` with: - Completed and pending
phases. - Files created. - Database changes. - Tests written and
passed. - Known issues. - Next implementation task.

Do not move to the next phase until the current phase builds and its
acceptance criteria pass.

### Error handling

When compilation or tests fail: 1. Identify the root cause. 2. Inspect
related files. 3. Fix the implementation. 4. Rebuild. 5. Run relevant
tests. 6. Update progress.

### First task

Start by presenting: 1. Proposed architecture. 2. Complete project
structure. 3. Gradle configuration and dependency plan. 4. Database
schema. 5. Financial accounting rules. 6. Development roadmap.

Then implement Phase 1 and Phase 2 incrementally.

## 20. Final product success definition

The finished app must provide: - Professional Android experience. -
Separate personal and business accounting. - Multiple independent
business profiles. - Accurate customer and supplier ledgers. - Reliable
offline transaction processing. - English and Hindi. - WhatsApp payment
reminders. - UPI QR payment initiation. - PDF statements and receipts. -
PIN and biometric security. - Encrypted backup and optional cloud
synchronization. - Complete transaction history and auditability.

Prioritize in this order:

**Financial accuracy → Data security → Offline reliability → User
experience → Advanced features.**
