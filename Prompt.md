PROJECT: BAHI KHATA – DIGITAL LEDGER AND ACCOUNT MANAGEMENT ANDROID APPLICATION

1. ROLE AND OBJECTIVE

Act as a Senior Android Application Architect, Kotlin Developer, Jetpack Compose Expert, UI/UX Designer, Database Engineer, and Software Tester.

Your task is to design and develop a complete, production-ready Android application called Bahi Khata.

Bahi Khata is a digital replacement for traditional Indian paper-based account books used by small businesses, shopkeepers, wholesalers, retailers, freelancers, and individuals to maintain customer and supplier financial records.

The application must allow users to:

Maintain customer and supplier accounts.

Record money received and money paid.

Track outstanding balances and dues.

Maintain detailed transaction histories.

Generate account statements.

Share payment reminders through WhatsApp and SMS.

Generate PDF reports and receipts.

Manage business transactions without requiring an internet connection.

The application must be reliable, easy to use, secure, fast, and suitable for non-technical Indian users.

2. TECHNOLOGY STACK

Use the following technologies:

Android Development

Kotlin

Android SDK

Jetpack Compose

Material Design 3

Navigation Compose

Kotlin Coroutines

Kotlin Flow

ViewModel

Lifecycle-aware state management

Architecture

Clean Architecture

MVVM Architecture

Repository Pattern

Dependency Injection using Hilt

SOLID principles

Modular and maintainable code structure

Local Database

Room Database

SQLite

DataStore Preferences

Background Processing

WorkManager

Kotlin Coroutines

Notification Manager

Additional Libraries

Kotlin Serialization

AndroidX Security Crypto or an actively maintained secure storage solution

Android Sharesheet

Android PdfDocument or a suitable PDF generation library

Coil for image loading

Use stable, mutually compatible dependency versions. Maintain dependency version management through Gradle Version Catalogs.

3. APPLICATION DESIGN AND USER EXPERIENCE

Create a modern, professional, clean, and intuitive Indian financial application.

Design Guidelines

Material Design 3.

Modern card-based layouts.

Rounded corners.

Clear typography.

Consistent spacing.

Professional color palette.

Light and dark themes.

Responsive layouts for different Android screen sizes.

Smooth navigation and transitions.

Accessible UI components.

Proper empty states, loading states, and error states.

Suggested Color Palette

Primary: Dark Green (#166534)

Secondary: Emerald Green (#16A34A)

Background: Light Gray (#F8FAFC)

Surface: White (#FFFFFF)

Credit/Received: Green

Debit/Paid: Red

Outstanding: Orange

Text: Dark Slate

Avoid unnecessary animations and overly complicated screens.

The application should be usable by people who have limited technical knowledge.

Support English and Hindi initially, with architecture allowing additional Indian languages.

4. APPLICATION MODULES

MODULE 1: USER ONBOARDING

Create an onboarding experience.

Features:

Splash screen with application branding.

Welcome screen.

User registration.

Login using mobile number or locally configured authentication.

Optional PIN authentication.

Biometric authentication.

Business profile setup.

Language selection.

Currency selection (default INR).

Theme selection.

Business profile fields:

Business name.

Owner name.

Mobile number.

Business address.

GSTIN (optional).

Business logo.

Default currency.

Financial year settings.

Allow a user to access the locally stored application data without internet access after initial setup.

Do not make cloud registration mandatory for offline functionality.

MODULE 2: DASHBOARD

Create a comprehensive dashboard showing the user's financial overview.

Display:

Total money to receive.

Total money to pay.

Net outstanding balance.

Total customers.

Total suppliers.

Today's received amount.

Today's paid amount.

Recent transactions.

Overdue accounts.

Quick action buttons.

Quick actions:

Add Customer.

Add Supplier.

Money Received.

Money Paid.

View Reports.

Share Statement.

Add graphical representations:

Monthly money received.

Monthly money paid.

Outstanding balance trends.

Transaction summaries.

Dashboard values must be calculated from actual database transactions, not hardcoded sample data.

MODULE 3: CUSTOMER MANAGEMENT

Allow users to create and manage customer accounts.

Customer fields:

Customer ID.

Customer name.

Mobile number.

Email (optional).

Address (optional).

Opening balance.

Customer type.

Notes.

Creation date.

Features:

Add customer.

Edit customer.

Delete customer with appropriate safeguards.

Search customers.

Sort customers.

Filter customers.

View customer details.

View customer transaction history.

View outstanding balance.

Export customer statement.

Share customer statement.

Customer list should display:

Name.

Mobile number.

Current balance.

Last transaction date.

Provide separate visual indicators for:

Customer owes money to the business.

Business owes money to the customer.

Account is settled.

MODULE 4: SUPPLIER MANAGEMENT

Create a dedicated supplier management module.

Supplier fields:

Supplier ID.

Supplier name.

Contact number.

Address.

Email.

Opening balance.

Notes.

Features:

Add supplier.

Edit supplier.

Delete supplier with safeguards.

Search suppliers.

View supplier account.

View supplier transactions.

Track payable amounts.

Generate supplier statements.

Customers and suppliers should be independently manageable while supporting an optional common contact model in the database.

MODULE 5: TRANSACTION MANAGEMENT

This is the core module of the application.

Support two primary transaction types:

A. MONEY RECEIVED

Used when the business receives money from a customer.

Fields:

Transaction ID.

Customer ID.

Amount.

Transaction date.

Payment mode.

Reference number.

Description.

Notes.

Attachment (optional).

Created timestamp.

Payment modes:

Cash.

UPI.

Bank Transfer.

Cheque.

Other.

B. MONEY PAID

Used when the business pays money to a customer or supplier.

Fields:

Transaction ID.

Account ID.

Amount.

Transaction date.

Payment mode.

Reference number.

Description.

Notes.

Attachment (optional).

Created timestamp.

Important:
The application must correctly distinguish between money received and money paid based on the account relationship.

For a customer:

Money received reduces the amount the customer owes.

Money paid increases the amount the customer owes.

For a supplier:

Money paid reduces the amount owed to the supplier.

Money received increases the amount owed to the supplier.

Implement transaction calculations centrally in the domain layer.

Never calculate balances differently across individual screens.

MODULE 6: ACCOUNT LEDGER

Create a detailed ledger screen for each customer and supplier.

Display:

Account name.

Mobile number.

Opening balance.

Current balance.

Total debit.

Total credit.

Transaction history.

Each transaction row should show:

Date.

Description.

Transaction type.

Debit.

Credit.

Running balance.

Features:

Date filtering.

Search transactions.

Edit transaction.

Delete transaction.

Add transaction.

Share ledger.

Download statement.

Print statement.

Implement correct running balance calculations.

Use decimal-safe financial calculations. Store money in integer minor units (paise for INR) or an equivalent exact decimal representation. Never use Float or Double for financial calculations.

MODULE 7: PAYMENT REMINDERS

Provide payment reminder functionality.

Features:

Identify customers with outstanding balances.

Identify overdue accounts.

Generate personalized payment reminders.

Share reminders through WhatsApp.

Share reminders through SMS.

Share reminders through Android Sharesheet.

Example reminder:

"Hello [Customer Name],

Your outstanding balance with [Business Name] is ₹[Amount].

Please clear your pending payment at your earliest convenience.

Thank you."

Allow users to customize reminder messages.

Do not send messages automatically without explicit user action.

MODULE 8: REPORTS AND ANALYTICS

Create a dedicated reports section.

Reports should include:

Daily transaction report.

Weekly transaction report.

Monthly transaction report.

Yearly transaction report.

Customer outstanding report.

Supplier outstanding report.

Money received report.

Money paid report.

Account-wise ledger report.

Payment mode report.

Filters:

Start date.

End date.

Customer.

Supplier.

Transaction type.

Payment mode.

Provide:

Total debit.

Total credit.

Net balance.

Transaction count.

Graphical charts.

Reports must be generated using actual database records.

MODULE 9: PDF AND SHARING

Generate professional PDF documents.

PDF documents should contain:

Business name and logo.

Business contact details.

Customer/supplier information.

Statement period.

Opening balance.

Transaction details.

Debit and credit columns.

Closing balance.

Generation date.

Allow:

PDF download.

PDF sharing.

Printing.

CSV export.

Transaction receipt generation.

Ensure that PDF documents display Indian currency formatting correctly.

MODULE 10: SETTINGS

Provide a comprehensive settings section.

Options:

Business profile.

Language selection.

Theme selection.

Currency format.

Date format.

Financial year.

Default payment mode.

Notification preferences.

App lock.

Biometric authentication.

Data backup.

Data restoration.

Export all data.

Import backup.

About application.

Privacy policy.

Terms and conditions.

5. DATABASE DESIGN

Use Room Database with proper entity relationships.

Create the following entities:

UserEntity

BusinessEntity

AccountEntity

TransactionEntity

CategoryEntity

AttachmentEntity

ReminderEntity

AppSettingsEntity

AccountEntity

Fields:

id: Long (Primary Key)

accountName: String

accountType: CUSTOMER / SUPPLIER

mobileNumber: String?

email: String?

address: String?

openingBalanceMinor: Long

notes: String?

createdAt: Long

updatedAt: Long

isActive: Boolean

TransactionEntity

Fields:

id: Long (Primary Key)

accountId: Long (Foreign Key)

transactionType: RECEIVED / PAID

amountMinor: Long

paymentMode: CASH / UPI / BANK / CHEQUE / OTHER

transactionDate: Long

description: String?

referenceNumber: String?

notes: String?

createdAt: Long

updatedAt: Long

isDeleted: Boolean

Use appropriate indexes and foreign key constraints.

Create database migrations for future schema changes.

Ensure financial records are not permanently deleted without appropriate safeguards.

Use transaction-safe database operations.

6. FINANCIAL CALCULATION ENGINE

Implement a centralized financial calculation engine.

Define the balance convention:

Positive balance = Account owes the business.

Negative balance = Business owes the account.

For customer accounts:

Closing Balance =
Opening Balance + Money Paid - Money Received

For supplier accounts:

Closing Balance =
Opening Balance + Money Received - Money Paid

Example:

Customer opening balance: ₹5,000

Money received: ₹2,000

Money paid: ₹500

Closing balance:

₹5,000 + ₹500 - ₹2,000 = ₹3,500

The customer still owes ₹3,500.

Ensure:

Correct opening balance handling.

Correct debit and credit calculations.

Correct running balances.

Correct date-based reports.

No floating-point precision errors.

Correct calculations after transaction edits.

Correct calculations after transaction deletion or reversal.

Use a consistent transaction ordering based on transaction date, creation timestamp, and a stable unique ID.

All transaction changes must update the account balance automatically.

7. APPLICATION ARCHITECTURE

Use Clean Architecture with the following layers:

Presentation Layer

Compose Screens.

Reusable UI Components.

ViewModels.

UI State.

Navigation.

Domain Layer

Models.

Repository Interfaces.

Use Cases.

Business Rules.

Financial Calculation Engine.

Data Layer

Room Entities.

DAOs.

Repository Implementations.

DTOs.

Mappers.

DataStore.

Dependency Injection

Use Hilt for dependency injection.

Separate features into manageable packages or modules.

Suggested package structure:

com.example.bahikhata

app

core

common

database

designsystem

navigation

security

util

data

local

repository

mapper

domain

model

repository

usecase

feature

onboarding

dashboard

customers

suppliers

transactions

ledger

reminders

reports

settings

Use a modular Gradle structure if it improves maintainability.

8. NAVIGATION

Create bottom navigation with five main destinations:

Home

Accounts

Transactions

Reports

Settings

Provide a floating action button for quick transactions.

Use Navigation Compose with type-safe navigation where supported.

Support:

Back navigation.

Deep links where useful.

State restoration.

Proper navigation arguments.

9. OFFLINE-FIRST FUNCTIONALITY

The application must work fully offline.

All primary operations should use Room Database.

The user must be able to:

Add accounts.

Edit accounts.

Record transactions.

View ledgers.

Generate reports.

Create PDF statements.

Export data.

without internet connectivity.

Cloud synchronization can be introduced as an optional future feature.

Design the architecture so that cloud synchronization can be added without rewriting the business logic.

10. SECURITY AND DATA PROTECTION

Implement:

Optional PIN lock.

Biometric authentication.

Secure local preferences.

Android backup controls.

Secure backup file handling.

Input validation.

Protection against accidental data loss.

Confirmation before destructive operations.

Do not store passwords or PINs in plain text.

Use Android Keystore-backed encryption where appropriate.

Never log sensitive financial information in production builds.

Provide clear backup and restoration functionality.

11. ERROR HANDLING AND VALIDATION

Implement robust validation.

Examples:

Customer name cannot be empty.

Transaction amount must be greater than zero.

Invalid phone numbers must be rejected or flagged.

Duplicate accounts should be handled carefully.

Transaction dates must be valid.

Invalid payment modes must be rejected.

Database errors should be handled gracefully.

Display user-friendly error messages.

Use sealed classes or a consistent Result type for handling operation results.

12. TESTING REQUIREMENTS

Create:

Unit Tests

Balance calculation.

Customer transactions.

Supplier transactions.

Opening balance.

Running balance.

Transaction updates.

Transaction deletion/reversal.

Date filtering.

Report calculations.

Database Tests

DAO insert operations.

DAO update operations.

DAO delete operations.

Foreign key relationships.

Database migrations.

UI Tests

Onboarding.

Customer creation.

Supplier creation.

Money received.

Money paid.

Ledger navigation.

Reports.

Settings.

Integration Tests

Verify that:

Creating an account updates the account list.

Recording a transaction updates the ledger.

Editing a transaction recalculates balances.

Reports reflect actual transaction data.

Exported statements match the database.

Use realistic financial test cases.

13. PERFORMANCE REQUIREMENTS

Use Kotlin Flow for reactive database updates.

Avoid unnecessary recompositions.

Use LazyColumn for large lists.

Use pagination when necessary.

Perform heavy operations off the main thread.

Use proper coroutine dispatchers.

Avoid memory leaks.

Optimize database queries.

Ensure smooth scrolling.

Handle large transaction histories efficiently.

14. OPTIONAL FUTURE FEATURES

Design the architecture to support:

Multiple businesses.

Multiple users.

Staff access and permissions.

Cloud backup.

Multi-device synchronization.

GST invoice management.

Inventory management.

Purchase and sales management.

Barcode scanning.

UPI payment integration.

QR code payment collection.

Recurring transactions.

Advanced analytics.

AI-powered transaction categorization.

Voice-based transaction entry.

WhatsApp Business integration.

Do not implement complex external integrations as fake functionality.

Clearly separate implemented features from planned features.

15. DEVELOPMENT AND DELIVERY REQUIREMENTS

Build the complete application incrementally.

Follow this development sequence:

Phase 1: Project setup and architecture.

Phase 2: Database and entities.

Phase 3: Domain models and financial calculation engine.

Phase 4: Onboarding and business profile.

Phase 5: Dashboard.

Phase 6: Customer and supplier management.

Phase 7: Transaction management.

Phase 8: Ledger and running balance.

Phase 9: Reports and analytics.

Phase 10: PDF and CSV export.

Phase 11: Reminders and notifications.

Phase 12: Settings and security.

Phase 13: Testing and bug fixing.

Phase 14: Release preparation.

For every phase:

Explain the implementation.

Provide complete source code.

Specify the exact file paths.

Include all required imports.

Include Gradle dependencies.

Explain database changes.

Include unit tests where applicable.

Ensure the project compiles before proceeding.

Never provide incomplete placeholder implementations for core functionality.

Do not use hardcoded financial data.

Do not skip important files.

Do not create duplicate business logic.

Do not introduce unnecessary dependencies.

Use production-quality coding practices.

16. FINAL DELIVERABLES

Deliver a complete Android Studio project containing:

Full Kotlin source code.

Jetpack Compose UI.

Room database implementation.

MVVM architecture.

Hilt dependency injection.

Navigation implementation.

Financial calculation engine.

Customer and supplier management.

Transaction management.

Account ledger.

Dashboard.

Reports.

PDF and CSV export.

Payment reminders.

Settings and security.

Unit and UI tests.

README documentation.

Build and installation instructions.

Release APK configuration.

Future enhancement documentation.

The application must build successfully in Android Studio and produce a working APK.

17. IMPORTANT FINAL INSTRUCTIONS

Prioritize correctness, reliability, simplicity, and data integrity.

This is a financial ledger application. Financial calculations must be accurate and thoroughly tested.

The user interface must feel like a polished commercial Android application rather than a basic demo project.

Before completing development:

Verify all major workflows.

Run unit tests.

Run database tests.

Run UI tests.

Verify offline functionality.

Verify financial calculations.

Verify PDF generation.

Verify data backup and restoration.

Fix compilation errors.

Fix runtime crashes.

Ensure there are no broken navigation routes.

Start by presenting the proposed architecture, complete project structure, database schema, and development roadmap. Then implement the application phase by phase.

Do not attempt to generate the entire application in one enormous response. Maintain consistency across files and phases, and keep a record of completed and pending implementation tasks.

The final result must be a functional, production-ready Bahi Khata Android application built with Kotlin and Jetpack Compose.


2. Recommended application screens
Here is the suggested screen structure for the application.










1. Dashboard
- Total receivable and payable
- Daily transactions
- Recent activity
- Financial overview













2. Accounts
- Customer accounts
- Supplier accounts
- Search and filters
- Account balances













3. Ledger
- Debit and credit
- Running balance
- Transaction history
- Account statements













4. Reports
- Monthly reports
- Outstanding reports
- Income and payment summaries
- PDF export



3. Recommended project configuration
Component	Recommendation
Language	Kotlin
UI	Jetpack Compose
Design	Material 3
Architecture	MVVM + Clean Architecture
Database	Room / SQLite
Dependency Injection	Hilt
Preferences	DataStore
Background Jobs	WorkManager
Minimum Android	Android 8.0 (API 26)
Target Android	Latest stable SDK
Currency	INR (₹)
Languages	English and Hindi
Connectivity	Offline first

4. Important features I recommend adding
These features will make the app more useful as a real commercial Bahi Khata application.










UPI QR Payment

Generate or display a merchant UPI QR code so customers can pay directly.












WhatsApp Payment Reminder

Share outstanding balances and account statements with customers.












Automatic Backup

Protect business records with encrypted backups and restore functionality.

go










Hindi and Regional Languages

Make the application accessible to shopkeepers and small business owners.

5. One important architectural recommendation
I strongly recommend building this application as an offline-first application with Room Database as the single source of truth.

This means:
- All transactions are saved locally immediately.
- The application works without internet.
- Account balances update automatically.
- Reports always reflect saved transactions.
- Cloud backup can be added later without redesigning the entire application.
This is particularly important because financial records must never disappear just because the internet connection is unavailable.

Finalize my Bahi Khata Android Kotlin + Jetpack Compose application master development specification using these choices:
Target users: Both shopkeepers and individuals
Storage: Offline first + optional cloud backup
Languages: English + Hindi
Design: Modern professional
Additional features: WhatsApp reminders, UPI QR payments, PDF statements, Multi-business support, PIN and biometric lock. Create the final detailed implementation blueprint, architecture, database schema, UI screen specifications, and phase-by-phase coding instructions.