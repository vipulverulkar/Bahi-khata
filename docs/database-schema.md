# Database schema (Room v1 — `BahiKhataDatabase`)

| Table | Purpose | Key fields |
|---|---|---|
| `users` | Owner profile | id, name, mobile, email |
| `businesses` | Workspaces | id, uuid, userId, name, mode, currencyCode, isActive |
| `accounts` | Customers/suppliers/personal | id, uuid, businessId→businesses, relationshipType, openingBalanceMinor, isActive |
| `transactions` | Financial rows | id, uuid, businessId, accountId→accounts, transactionType, amountMinor, paymentMode, transactionDate, isReversed, idempotencyKey |
| `attachments` | Receipt files | transactionId→transactions CASCADE, filePath, mimeType |
| `reminders` | Reminder history | accountId→accounts CASCADE, channel, message, status |
| `business_settings` | Per-business prefs | businessId PK, language, theme, currencyCode, upi fields |
| `app_settings` | Key-value prefs mirror | key PK, value |
| `audit_log` | Financial audit trail | business/account/transaction refs, action, prev/new values |
| `backup_records` | Backup history | fileName, checksumSha256, recordCount, status |
| `sync_metadata` | Future sync state | scope PK, lastSyncAt, status |
| `device_sessions` | Device metadata | deviceLabel (no secrets) |

Indexes: `(businessId)`, `(businessId, relationshipType)`, `(businessId, name)`,
`(accountId)`, `(businessId, accountId, transactionDate)`, unique `uuid`,
unique `idempotencyKey`. FK deletes are RESTRICT (accounts/transactions are
archived, never hard-deleted); attachments/reminders CASCADE.

`fallbackToDestructiveMigration()` is a v1 placeholder — add a real
`Migration` object for v2.
