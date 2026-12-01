# Cloud backup & multi-device sync — design (Release 3)

Status: **design + offline foundation shipped; transport not built.**
No backend service exists for this project, and this document does not
pretend otherwise. Everything under "Shipped" below works fully offline
and was verified on-device. Everything under "Deferred" needs a backend
API contract before any line of sync transport code is written.

## 1. Shipped: sync-ready local foundation

### 1.1 Outbox capture (`sync_outbox`, DB v5+, unchanged in v6)
Every local mutation that a future sync must upload enqueues one row in
the *same Room transaction* as the mutation itself, so the outbox can
never drift from local state:

| Writer | Events |
|---|---|
| Accounts | ACCOUNT CREATE / UPDATE / ARCHIVE |
| Transactions | TRANSACTION CREATE / UPDATE / REVERSE |
| Invoices | INVOICE CREATE / STATUS_CHANGE |
| Stock | STOCK_ITEM CREATE / UPDATE / ARCHIVE / ADJUST |
| Business | BUSINESS CREATE / UPDATE / ARCHIVE |
| Staff | STAFF CREATE / UPDATE / ARCHIVE |

Deliberately *not* captured: PINs and PIN resets (secrets never leave the
device), UPI IDs and display preferences (device-local settings), reminder
history (ephemeral), audit log rows (local evidence; the server keeps its
own journal).

Each row carries `businessId`, `entityType`, `entityUuid`, `operation`
and `createdAt`. Payloads are hydrated at drain time from the stable UUID,
so the outbox stays small and never goes stale when a row is edited twice.

### 1.2 Visibility
The Backup screen shows a Sync status card: pending-upload count
(`observePendingCount`) plus the last encrypted backup
(`observeLastBackup`). Both are plain Flows; no network involved.

### 1.3 Already sync-shaped primitives
- Stable UUIDs on businesses, accounts, transactions, invoices,
  attachments, stock items, staff (`uuid`, unique indexes).
- Idempotency keys on transactions (`idempotencyKey`, unique).
- Soft deletion everywhere (archive flags; nothing is hard-deleted).
- Optimistic versioning (`version` on transactions).
- `sync_metadata` table reserved for last-sync cursors.
- Monotonic, server-independent ordering
  (`transactionDate`, `createdAt`, stable `id`).

## 2. Deferred: what needs a backend

### 2.1 Proposed API contract (to be agreed with the backend team)
- `POST /v1/sync/push` — accepts an ordered batch of outbox events;
  returns per-event accept/reject with server versions. Auth: per-device
  token issued at backup-enrollment time.
- `GET /v1/sync/pull?since=<serverVersion>&scope=<businessUuid>` —
  returns changed entities with server versions and tombstones.
- Idempotency: the server must dedupe on `(entityUuid, operation)` or the
  client-supplied event UUID; retries are at-least-once by design.
- Deletes are tombstones (`isActive=false` + `deletedAt`), never row
  deletion, so a device that was offline for a month converges correctly.

### 2.2 Drain worker (not implemented)
A `SyncWorker` (WorkManager, constraints: unmetered network + charging)
should: read `pending(limit)`, POST a batch, on per-event accept call
`deleteByIds`, on reject with a newer server version write the conflict
to `sync_metadata` (status=CONFLICT) and surface it in Settings for
manual resolution, on transport failure `attemptCount++` with exponential
backoff. Pull-then-push ordering per business to keep running balances
reproducible.

### 2.3 Conflict rules (proposed)
Financial rows are append-mostly: edits are rare and reversals are
explicit linked rows, so last-writer-wins on scalar fields is acceptable
*except* balances, which are always recomputed from history, never synced
as values. Quantity/stock conflicts: server wins, client re-applies its
pending outbox on top and flags the item for review. Staff role changes:
owner-wins; a demoted device wipes its session on next pull.

### 2.4 Security
- Transport over TLS with certificate pinning; auth tokens in Keystore.
- PIN hashes, salts and biometric material never leave the device and
  are excluded from the outbox by construction.
- Encrypted backups (already shipped, AES-256-GCM) remain the disaster
  recovery path independent of sync; sync is convenience, backup is
  survival.

## 3. Explicit non-goals
Real-time collaboration, shared multi-user ledgers on one business, and
server-side statements. Sync converges *records*; the app recomputes
every balance locally from converged history.

## 4. Test strategy (shipped)
- `MigrationTest`: 1→5 and 2→5 chains validated on-device with schema
  comparison (`runMigrationsAndValidate`).
- Outbox assertions live with the repository suites: transaction
  record/edit/reverse, invoice create/status, stock adjust, business
  create each assert the exact expected event rows.
- Not yet tested (needs backend): drain worker retries, conflict
  resolution, tombstone convergence — these require a fake server and
  are tracked as the first transport milestone.
