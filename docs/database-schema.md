# Database schema (Room v6 — `BahiKhataDatabase`)

18 entities, `exportSchema = true`, schemas kept under `app/schemas`
(migrations v1→v6 tested on-device).

| Table | Purpose | Key fields |
|---|---|---|
| `users` | Owner profile | id, name, mobile, email |
| `businesses` | Workspaces | id, uuid, userId, name, mode, gstin, logoPath, currencyCode, isActive |
| `accounts` | Customers/suppliers/personal | id, uuid, businessId→businesses, relationshipType, openingBalanceMinor, dueDate, isActive |
| `transactions` | Financial rows | id, uuid, businessId, accountId→accounts, transactionType, amountMinor, paymentMode, transactionDate, isReversed, idempotencyKey, createdBy/createdByStaffId |
| `attachments` | Receipt files | transactionId→transactions CASCADE, filePath, mimeType |
| `reminders` | Reminder history (opened, not sent) | accountId→accounts CASCADE, channel, message, status |
| `invoices` | Pakka/kacha bills + credit notes | id, uuid, businessId, accountId→accounts, invoiceNumber, financialYear, sequence, issueDate, dueDate, placeOfSupply (null on kacha), isInterState (false on kacha), subtotal/tax/grandTotal/roundOff, status, kind (`INVOICE`, `KACHA_BILL`, `CREDIT_NOTE`), originalInvoiceId |
| `invoice_items` | Bill lines | invoiceId→invoices CASCADE, description, hsnCode, quantityMilli, rateMinor, gstRateBps (0 on kacha), lineTotalMinor, stockItemId |
| `stock_items` | Stock master | businessId, sku, name, unit, quantityMilli, saleRateMinor, reorderLevel, isActive |
| `stock_movements` | Stock audit trail | stockItemId, quantityMilli delta + reason |
| `staff` | Staff + PINs | businessId, name, role, pin hash, assignable, isActive |
| `business_settings` | Per-business prefs | businessId PK, upiId/merchantName, currency, date format, FY start, default mode |
| `app_settings` | Key-value prefs mirror | key PK, value |
| `audit_log` | Financial audit trail | business/account refs, action, prev/new values, actor |
| `backup_records` | Backup history | fileName, checksumSha256, recordCount, status |
| `sync_metadata` | Future sync state | scope PK, lastSyncAt, status |
| `sync_outbox` | Backend-ready change feed | businessId, entity, entityUuid, op |
| `device_sessions` | Device metadata | deviceLabel (no secrets) |

Numbering: `INV/yy-yy/NNNN` for pakka, `KACHA/yy-yy/NNNN` for kacha,
`CN/yy-yy/NNNN` for credit notes — each sequenced per business +
financial year (`maxSequence … AND kind = :kind`), so adding a kind needs
no migration.

Indexes: `(businessId)`, `(businessId, relationshipType)`,
`(businessId, name)`, `(accountId)`,
`(businessId, accountId, transactionDate)`, unique `uuid`, unique
`idempotencyKey`. FK deletes are RESTRICT (accounts/transactions are
archived, never hard-deleted); attachments/reminders/invoice_items CASCADE.
