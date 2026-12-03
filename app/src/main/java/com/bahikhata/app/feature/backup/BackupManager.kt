package com.bahikhata.app.feature.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.room.withTransaction
import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.core.security.BackupCrypto
import com.bahikhata.app.core.security.BackupPasswordStore
import com.bahikhata.app.data.local.entity.AccountEntity
import com.bahikhata.app.data.local.entity.AttachmentEntity
import com.bahikhata.app.data.local.entity.AuditLogEntity
import com.bahikhata.app.data.local.entity.BackupRecordEntity
import com.bahikhata.app.data.local.entity.BusinessEntity
import com.bahikhata.app.data.local.entity.BusinessSettingsEntity
import com.bahikhata.app.data.local.entity.InvoiceEntity
import com.bahikhata.app.data.local.entity.InvoiceItemEntity
import com.bahikhata.app.data.local.entity.StaffEntity
import com.bahikhata.app.data.local.entity.StockItemEntity
import com.bahikhata.app.data.local.entity.StockMovementEntity
import com.bahikhata.app.data.local.entity.TransactionEntity
import com.bahikhata.app.data.repository.Outbox
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.bahikhata.app.domain.model.require

// ---------------------------------------------------------------- payload v2

@Serializable
internal data class BackupPayloadV2(
    val version: Int = 2,
    val exportedAt: Long,
    val businesses: List<BusinessB> = emptyList(),
    val settings: List<SettingsB> = emptyList(),
    val accounts: List<AccountB> = emptyList(),
    val transactions: List<TransactionB> = emptyList(),
    val attachments: List<AttachmentB> = emptyList(),
    val invoices: List<InvoiceB> = emptyList(),
    val stockItems: List<StockItemB> = emptyList(),
    val staff: List<StaffB> = emptyList(),
    val audit: List<AuditB> = emptyList()
)

@Serializable
internal data class BusinessB(
    val uuid: String,
    val name: String,
    val mode: String,
    val address: String? = null,
    val gstin: String? = null,
    val currencyCode: String = "INR",
    val isActive: Boolean = true,
    val createdAt: Long = 0L,
    /** Zip entry holding the logo image, if any. */
    val logoEntry: String? = null
)

@Serializable
internal data class SettingsB(
    val businessUuid: String,
    val language: String = "en",
    val theme: String = "SYSTEM",
    val currencyCode: String = "INR",
    val dateFormat: String = "dd MMM yyyy",
    val financialYearStartMonth: Int = 4,
    val defaultPaymentMode: String = "CASH",
    val defaultUpiId: String? = null,
    val merchantName: String? = null,
    val notificationsEnabled: Boolean = true
)

@Serializable
internal data class AccountB(
    val uuid: String,
    val businessUuid: String,
    val name: String,
    val relationshipType: String,
    val phone: String? = null,
    val email: String? = null,
    val address: String? = null,
    val openingBalanceMinor: Long = 0L,
    val notes: String? = null,
    val isActive: Boolean = true,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val dueDate: Long? = null
)

@Serializable
internal data class TransactionB(
    val uuid: String,
    val businessUuid: String,
    val accountUuid: String,
    val transactionType: String,
    val amountMinor: Long,
    val paymentMode: String,
    val transactionDate: Long,
    val referenceNumber: String? = null,
    val description: String? = null,
    val notes: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val version: Int = 1,
    val isReversed: Boolean = false,
    val idempotencyKey: String? = null,
    val reversesUuid: String? = null,
    val createdByStaffUuid: String? = null,
    val createdBy: String? = null
)

@Serializable
internal data class AttachmentB(
    val uuid: String,
    val transactionUuid: String,
    val mimeType: String,
    val extension: String,
    val entry: String,
    val createdAt: Long = 0L
)

@Serializable
internal data class InvoiceItemB(
    val description: String,
    val hsnCode: String? = null,
    val quantityMilli: Long,
    val rateMinor: Long,
    val gstRateBps: Int,
    val lineTotalMinor: Long,
    val stockItemUuid: String? = null
)

@Serializable
internal data class InvoiceB(
    val uuid: String,
    val businessUuid: String,
    val accountUuid: String? = null,
    val invoiceNumber: String,
    val financialYear: String,
    val sequence: Int,
    val issueDate: Long,
    val dueDate: Long? = null,
    val placeOfSupply: String? = null,
    val isInterState: Boolean = false,
    val subtotalMinor: Long = 0L,
    val taxMinor: Long = 0L,
    val grandTotalMinor: Long = 0L,
    val roundOffMinor: Long = 0L,
    val notes: String? = null,
    val status: String = "ISSUED",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val items: List<InvoiceItemB> = emptyList(),
    val kind: String = "INVOICE",
    val originalUuid: String? = null
)

@Serializable
internal data class MovementB(
    val deltaMilli: Long,
    val resultingMilli: Long,
    val reason: String? = null,
    val createdAt: Long = 0L
)

@Serializable
internal data class StockItemB(
    val uuid: String,
    val businessUuid: String,
    val name: String,
    val sku: String? = null,
    val unit: String = "pcs",
    val quantityMilli: Long = 0L,
    val reorderLevelMilli: Long = 0L,
    val saleRateMinor: Long = 0L,
    val notes: String? = null,
    val isActive: Boolean = true,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val movements: List<MovementB> = emptyList()
)

@Serializable
internal data class StaffB(
    val uuid: String,
    val businessUuid: String,
    val name: String,
    val phone: String? = null,
    val role: String = "CASHIER",
    val pinHash: String,
    val pinSalt: String,
    val isActive: Boolean = true,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

@Serializable
internal data class AuditB(
    val businessUuid: String,
    val accountUuid: String? = null,
    val transactionUuid: String? = null,
    val action: String,
    val previousValue: String? = null,
    val newValue: String? = null,
    val reason: String? = null,
    val createdAt: Long = 0L,
    val actor: String? = null
)

// ------------------------------------------------------- legacy v1 payload

@Serializable
private data class LegacyPayload(
    val version: Int = 1,
    val exportedAt: Long = 0L,
    val businesses: List<LegacyBusiness> = emptyList(),
    val settings: List<SettingsB> = emptyList(),
    val accounts: List<LegacyAccount> = emptyList(),
    val transactions: List<LegacyTransaction> = emptyList()
)

@Serializable
private data class LegacyBusiness(
    val uuid: String,
    val name: String,
    val mode: String,
    val address: String? = null,
    val gstin: String? = null,
    val currencyCode: String = "INR"
)

@Serializable
private data class LegacyAccount(
    val uuid: String,
    val businessUuid: String,
    val name: String,
    val relationshipType: String,
    val phone: String? = null,
    val email: String? = null,
    val address: String? = null,
    val openingBalanceMinor: Long = 0L,
    val notes: String? = null
)

@Serializable
private data class LegacyTransaction(
    val uuid: String,
    val businessUuid: String,
    val accountUuid: String,
    val transactionType: String,
    val amountMinor: Long,
    val paymentMode: String,
    val transactionDate: Long,
    val referenceNumber: String? = null,
    val description: String? = null,
    val notes: String? = null,
    val isReversed: Boolean = false,
    val idempotencyKey: String? = null,
    val reversesUuid: String? = null
)

/** The file needs a password and none (or a wrong one) was supplied. */
class PasswordRequiredException : Exception("Backup password required")

/**
 * Encrypted, portable backup of everything the app stores: businesses
 * (active and archived) with logos, settings, accounts, transactions with
 * receipt files, invoices, stock, staff and the audit log.
 *
 * Files are a zip (payload.json + binary entries) sealed with
 * [BackupCrypto] using the user's backup password, so they restore on any
 * phone. Files made by older versions (Keystore-only, same install) can
 * still be restored.
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: BahiKhataDatabase,
    private val passwordStore: BackupPasswordStore,
    private val actor: com.bahikhata.app.domain.model.ActorSource =
        com.bahikhata.app.domain.model.ActorSource.OWNER
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val backupDir: File
        get() = File(context.getExternalFilesDir(null) ?: context.filesDir, "backups")
            .apply { mkdirs() }

    private val receiptsDir: File
        get() = File(context.filesDir, "receipts").apply { mkdirs() }

    private val logosDir: File
        get() = File(context.filesDir, "logos").apply { mkdirs() }

    fun hasPassword(): Boolean = passwordStore.isSet()

    fun setPassword(password: CharArray) = passwordStore.set(password)

    // ------------------------------------------------------------- create

    /**
     * Writes a new backup file (consistent snapshot) and prunes old local
     * copies. Uses the saved backup password unless one is given.
     */
    suspend fun createBackup(password: CharArray? = null): File {
        val secret = password ?: passwordStore.get() ?: throw PasswordRequiredException()
        val snapshot = db.withTransaction { snapshot() }
        val file = File(backupDir, "bahi_khata_${System.currentTimeMillis()}.bkp")
        val tmp = File(backupDir, file.name + ".tmp")
        try {
            ZipOutputStream(
                BufferedOutputStream(BackupCrypto.encrypt(tmp.outputStream(), secret))
            ).use { zip ->
                zip.putNextEntry(ZipEntry(PAYLOAD_ENTRY))
                zip.write(json.encodeToString(snapshot.payload).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                for ((entry, source) in snapshot.files) {
                    if (!source.isFile) continue
                    zip.putNextEntry(ZipEntry(entry))
                    source.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
            if (!tmp.renameTo(file)) throw java.io.IOException("Could not save backup")
        } finally {
            tmp.delete()
        }
        db.backupDao().insert(
            BackupRecordEntity(
                fileName = file.name,
                checksumSha256 = sha256(file),
                recordCount = snapshot.payload.let {
                    it.accounts.size + it.transactions.size + it.invoices.size +
                        it.stockItems.size + it.staff.size
                }
            )
        )
        prune()
        return file
    }

    private class Snapshot(val payload: BackupPayloadV2, val files: List<Pair<String, File>>)

    private suspend fun snapshot(): Snapshot {
        val files = mutableListOf<Pair<String, File>>()
        val businesses = db.businessDao().listAll()
        val businessUuid = businesses.associate { it.id to it.uuid }
        val accounts = businesses.flatMap { db.accountDao().listAllByBusiness(it.id) }
        val accountUuid = accounts.associate { it.id to it.uuid }
        val transactions = businesses.flatMap { db.transactionDao().listAllByBusiness(it.id) }
        val txUuid = transactions.associate { it.id to it.uuid }
        val staffUuid = businesses.flatMap { db.staffDao().listAllByBusiness(it.id) }
            .associate { it.id to it.uuid }
        val stockUuid = businesses.flatMap { db.stockDao().listAllByBusiness(it.id) }
            .associate { it.id to it.uuid }
        val invoiceUuid = businesses.flatMap { db.invoiceDao().listWithItemsByBusiness(it.id) }
            .associate { it.invoice.id to it.invoice.uuid }

        val businessB = businesses.map { b ->
            val logo = b.logoPath?.let(::File)?.takeIf { it.isFile }
            val entry = logo?.let { "logos/${b.uuid}" }
            if (logo != null) files += entry!! to logo
            BusinessB(
                uuid = b.uuid, name = b.name, mode = b.mode, address = b.address,
                gstin = b.gstin, currencyCode = b.currencyCode, isActive = b.isActive,
                createdAt = b.createdAt, logoEntry = entry
            )
        }
        val attachments = transactions.flatMap { tx ->
            db.attachmentDao().listByTransaction(tx.id).mapNotNull { a ->
                val source = File(a.filePath).takeIf { it.isFile } ?: return@mapNotNull null
                val entry = "files/${a.uuid}"
                files += entry to source
                AttachmentB(
                    uuid = a.uuid, transactionUuid = tx.uuid, mimeType = a.mimeType,
                    extension = source.extension.take(8), entry = entry, createdAt = a.createdAt
                )
            }
        }
        val payload = BackupPayloadV2(
            exportedAt = System.currentTimeMillis(),
            businesses = businessB,
            settings = businesses.mapNotNull { b ->
                db.settingsDao().getBusinessSettings(b.id)?.let { s ->
                    SettingsB(
                        businessUuid = b.uuid, language = s.language, theme = s.theme,
                        currencyCode = s.currencyCode, dateFormat = s.dateFormat,
                        financialYearStartMonth = s.financialYearStartMonth,
                        defaultPaymentMode = s.defaultPaymentMode,
                        defaultUpiId = s.defaultUpiId, merchantName = s.merchantName,
                        notificationsEnabled = s.notificationsEnabled
                    )
                }
            },
            accounts = accounts.map { a ->
                AccountB(
                    uuid = a.uuid, businessUuid = businessUuid.getValue(a.businessId),
                    name = a.name, relationshipType = a.relationshipType, phone = a.phone,
                    email = a.email, address = a.address,
                    openingBalanceMinor = a.openingBalanceMinor, notes = a.notes,
                    isActive = a.isActive, createdAt = a.createdAt, updatedAt = a.updatedAt,
                    dueDate = a.dueDate
                )
            },
            transactions = transactions.mapNotNull { t ->
                TransactionB(
                    uuid = t.uuid,
                    businessUuid = businessUuid.getValue(t.businessId),
                    accountUuid = accountUuid[t.accountId] ?: return@mapNotNull null,
                    transactionType = t.transactionType, amountMinor = t.amountMinor,
                    paymentMode = t.paymentMode, transactionDate = t.transactionDate,
                    referenceNumber = t.referenceNumber, description = t.description,
                    notes = t.notes, createdAt = t.createdAt, updatedAt = t.updatedAt,
                    version = t.version, isReversed = t.isReversed,
                    idempotencyKey = t.idempotencyKey,
                    reversesUuid = t.reversesTransactionId?.let { txUuid[it] },
                    createdByStaffUuid = t.createdByStaffId?.let { staffUuid[it] },
                    createdBy = t.createdBy
                )
            },
            attachments = attachments,
            invoices = businesses.flatMap { b ->
                db.invoiceDao().listWithItemsByBusiness(b.id).map { w ->
                    val i = w.invoice
                    InvoiceB(
                        uuid = i.uuid, businessUuid = b.uuid,
                        accountUuid = i.accountId?.let { accountUuid[it] },
                        invoiceNumber = i.invoiceNumber, financialYear = i.financialYear,
                        sequence = i.sequence, issueDate = i.issueDate, dueDate = i.dueDate,
                        placeOfSupply = i.placeOfSupply, isInterState = i.isInterState,
                        subtotalMinor = i.subtotalMinor, taxMinor = i.taxMinor,
                        grandTotalMinor = i.grandTotalMinor, roundOffMinor = i.roundOffMinor,
                        notes = i.notes, status = i.status, createdAt = i.createdAt,
                        updatedAt = i.updatedAt,
                        items = w.items.map {
                            InvoiceItemB(
                                it.description, it.hsnCode, it.quantityMilli, it.rateMinor,
                                it.gstRateBps, it.lineTotalMinor,
                                stockItemUuid = it.stockItemId?.let { id -> stockUuid[id] }
                            )
                        },
                        kind = i.kind,
                        originalUuid = i.originalInvoiceId?.let { invoiceUuid[it] }
                    )
                }
            },
            stockItems = businesses.flatMap { b ->
                db.stockDao().listAllByBusiness(b.id).map { s ->
                    StockItemB(
                        uuid = s.uuid, businessUuid = b.uuid, name = s.name, sku = s.sku,
                        unit = s.unit, quantityMilli = s.quantityMilli,
                        reorderLevelMilli = s.reorderLevelMilli, saleRateMinor = s.saleRateMinor,
                        notes = s.notes, isActive = s.isActive, createdAt = s.createdAt,
                        updatedAt = s.updatedAt,
                        movements = db.stockDao().allMovements(s.id).map {
                            MovementB(it.deltaMilli, it.resultingMilli, it.reason, it.createdAt)
                        }
                    )
                }
            },
            staff = businesses.flatMap { b ->
                db.staffDao().listAllByBusiness(b.id).map { s ->
                    StaffB(
                        uuid = s.uuid, businessUuid = b.uuid, name = s.name, phone = s.phone,
                        role = s.role, pinHash = s.pinHash, pinSalt = s.pinSalt,
                        isActive = s.isActive, createdAt = s.createdAt, updatedAt = s.updatedAt
                    )
                }
            },
            audit = businesses.flatMap { b ->
                db.auditLogDao().allByBusiness(b.id).map { a ->
                    AuditB(
                        businessUuid = b.uuid,
                        accountUuid = a.accountId?.let { accountUuid[it] },
                        transactionUuid = a.transactionId?.let { txUuid[it] },
                        action = a.action, previousValue = a.previousValue,
                        newValue = a.newValue, reason = a.reason, createdAt = a.createdAt,
                        actor = a.actor
                    )
                }
            }
        )
        return Snapshot(payload, files)
    }

    /** Keeps the newest [KEEP_LOCAL] local backup files. */
    private fun prune() {
        backupDir.listFiles { f -> f.name.endsWith(".bkp") }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(KEEP_LOCAL)
            ?.forEach { it.delete() }
    }

    fun listBackupFiles(): List<File> =
        backupDir.listFiles { f -> f.name.endsWith(".bkp") }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()

    // --------------------------------------------------------- copy / SAF

    /** Copies [file] to a user-chosen document (e.g. Downloads, Drive). */
    fun exportTo(file: File, target: Uri) {
        val out = context.contentResolver.openOutputStream(target, "w")
            ?: throw java.io.IOException("Cannot open destination")
        out.use { o -> file.inputStream().use { it.copyTo(o) } }
    }

    /** Copies a user-picked document into app cache so it can be restored. */
    fun importToCache(source: Uri): File {
        val dest = File(context.cacheDir, "import_${System.currentTimeMillis()}.bkp")
        val input = context.contentResolver.openInputStream(source)
            ?: throw java.io.IOException("Cannot read file")
        input.use { i -> dest.outputStream().use { i.copyTo(it) } }
        return dest
    }

    /**
     * Copies [file] into a persisted SAF folder (outside the app, so it
     * survives uninstall) and keeps the newest [KEEP_LOCAL] copies there.
     */
    fun copyToTree(file: File, treeUri: Uri) {
        val resolver = context.contentResolver
        val parent = DocumentsContract.buildDocumentUriUsingTree(
            treeUri, DocumentsContract.getTreeDocumentId(treeUri)
        )
        val doc = DocumentsContract.createDocument(
            resolver, parent, "application/octet-stream", file.name
        ) ?: throw java.io.IOException("Cannot create backup in folder")
        resolver.openOutputStream(doc, "w")?.use { o -> file.inputStream().use { it.copyTo(o) } }
            ?: throw java.io.IOException("Cannot write backup in folder")
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
            treeUri, DocumentsContract.getTreeDocumentId(treeUri)
        )
        val ours = mutableListOf<Pair<String, String>>()
        resolver.query(
            children,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME
            ),
            null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1) ?: continue
                if (name.startsWith("bahi_khata_") && name.endsWith(".bkp")) {
                    ours += c.getString(0) to name
                }
            }
        }
        // Names embed the creation time, so lexical order is age order.
        ours.sortedByDescending { it.second }.drop(KEEP_LOCAL).forEach { (id, _) ->
            runCatching {
                DocumentsContract.deleteDocument(
                    resolver, DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                )
            }
        }
    }

    // ------------------------------------------------------------ restore

    /** True when [file] needs a password (new format). */
    fun needsPassword(file: File): Boolean = file.inputStream().use { input ->
        val header = ByteArray(BackupCrypto.MAGIC.size)
        input.read(header) == header.size && BackupCrypto.isPasswordFormat(header)
    }

    /**
     * Adds the backup's records to this phone. Records already present
     * (same UUID, active or archived) are kept as they are. Returns the
     * number of records added.
     */
    suspend fun restoreBackup(file: File, password: CharArray? = null): Int {
        // Restore adds records in bulk, so it needs the backup permission
        // whatever screen it is called from.
        actor.require(com.bahikhata.app.domain.model.Permission.BACKUP_RESTORE)
        if (!needsPassword(file)) return restore(legacyPayload(file), emptyMap())
        val secret = password ?: passwordStore.get() ?: throw PasswordRequiredException()
        val staging = File(context.cacheDir, "restore_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            var payload: BackupPayloadV2? = null
            val staged = mutableMapOf<String, File>()
            ZipInputStream(BufferedInputStream(BackupCrypto.decrypt(file.inputStream(), secret))).use { zip ->
                var index = 0
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    if (entry.name == PAYLOAD_ENTRY) {
                        payload = json.decodeFromString<BackupPayloadV2>(
                            zip.readBytes().toString(Charsets.UTF_8)
                        )
                    } else {
                        // Never trust entry names as paths (zip-slip): stage
                        // under a generated name and look up by entry name.
                        val target = File(staging, "f${index++}")
                        target.outputStream().use { zip.copyTo(it) }
                        staged[entry.name] = target
                    }
                }
            }
            return restore(payload ?: throw BackupCrypto.BadPasswordException(), staged)
        } finally {
            staging.deleteRecursively()
        }
    }

    private suspend fun restore(payload: BackupPayloadV2, staged: Map<String, File>): Int {
        val written = mutableListOf<File>()
        try {
            return db.withTransaction { restoreRows(payload, staged, written) }
        } catch (t: Throwable) {
            written.forEach { it.delete() } // the rows were rolled back
            throw t
        }
    }

    private suspend fun restoreRows(
        payload: BackupPayloadV2,
        staged: Map<String, File>,
        written: MutableList<File>
    ): Int {
        var imported = 0
        val userId = db.userDao().firstUser()?.id ?: 0L
        val businessIds = mutableMapOf<String, Long>()
        val newBusinesses = mutableSetOf<String>()
        for (b in payload.businesses) {
            val existing = db.businessDao().getByUuid(b.uuid)
            businessIds[b.uuid] = existing?.id ?: run {
                val logo = b.logoEntry?.let(staged::get)?.let { src ->
                    File(logosDir, "logo_${b.uuid}.img").also {
                        src.copyTo(it, overwrite = true); written += it
                    }
                }
                val id = db.businessDao().insert(
                    BusinessEntity(
                        uuid = b.uuid, userId = userId, name = b.name, mode = b.mode,
                        address = b.address, gstin = b.gstin, logoPath = logo?.absolutePath,
                        currencyCode = b.currencyCode, isActive = b.isActive,
                        createdAt = b.createdAt.orNow()
                    )
                )
                Outbox.enqueue(db, id, Outbox.BUSINESS, b.uuid, Outbox.CREATE)
                newBusinesses += b.uuid
                imported++
                id
            }
        }
        // Settings: only fill in when the target has none, so a restore
        // never clobbers newer local preferences.
        for (s in payload.settings) {
            val businessId = businessIds[s.businessUuid] ?: continue
            if (db.settingsDao().getBusinessSettings(businessId) == null) {
                db.settingsDao().putBusinessSettings(
                    BusinessSettingsEntity(
                        businessId = businessId, language = s.language, theme = s.theme,
                        currencyCode = s.currencyCode, dateFormat = s.dateFormat,
                        financialYearStartMonth = s.financialYearStartMonth,
                        defaultPaymentMode = s.defaultPaymentMode,
                        defaultUpiId = s.defaultUpiId, merchantName = s.merchantName,
                        notificationsEnabled = s.notificationsEnabled
                    )
                )
            }
        }
        val accountIds = mutableMapOf<String, Long>()
        val newAccounts = mutableSetOf<String>()
        for (a in payload.accounts) {
            val businessId = businessIds[a.businessUuid] ?: continue
            val existing = db.accountDao().getByUuid(a.uuid)
            accountIds[a.uuid] = existing?.id ?: run {
                val id = db.accountDao().insert(
                    AccountEntity(
                        uuid = a.uuid, businessId = businessId, name = a.name,
                        relationshipType = a.relationshipType, phone = a.phone,
                        email = a.email, address = a.address,
                        openingBalanceMinor = a.openingBalanceMinor, notes = a.notes,
                        isActive = a.isActive, createdAt = a.createdAt.orNow(),
                        updatedAt = a.updatedAt.orNow(), dueDate = a.dueDate
                    )
                )
                Outbox.enqueue(db, businessId, Outbox.ACCOUNT, a.uuid, Outbox.CREATE)
                newAccounts += a.uuid
                imported++
                id
            }
        }
        // Stock and staff first: invoice lines and entries point at them.
        val stockIds = mutableMapOf<String, Long>()
        val staffIds = mutableMapOf<String, Long>()
        for (s in payload.stockItems) {
            val businessId = businessIds[s.businessUuid] ?: continue
            db.stockDao().getItemByUuid(s.uuid)?.let { stockIds[s.uuid] = it.id; continue }
            val itemId = db.stockDao().insertItem(
                StockItemEntity(
                    uuid = s.uuid, businessId = businessId, name = s.name, sku = s.sku,
                    unit = s.unit, quantityMilli = s.quantityMilli,
                    reorderLevelMilli = s.reorderLevelMilli, saleRateMinor = s.saleRateMinor,
                    notes = s.notes, isActive = s.isActive, createdAt = s.createdAt.orNow(),
                    updatedAt = s.updatedAt.orNow()
                )
            )
            for (m in s.movements) {
                db.stockDao().insertMovement(
                    StockMovementEntity(
                        itemId = itemId, deltaMilli = m.deltaMilli,
                        resultingMilli = m.resultingMilli, reason = m.reason,
                        createdAt = m.createdAt.orNow()
                    )
                )
            }
            stockIds[s.uuid] = itemId
            Outbox.enqueue(db, businessId, Outbox.STOCK_ITEM, s.uuid, Outbox.CREATE)
            imported++
        }
        for (s in payload.staff) {
            val businessId = businessIds[s.businessUuid] ?: continue
            db.staffDao().getByUuid(s.uuid)?.let { staffIds[s.uuid] = it.id; continue }
            staffIds[s.uuid] = db.staffDao().insert(
                StaffEntity(
                    uuid = s.uuid, businessId = businessId, name = s.name, phone = s.phone,
                    role = s.role, pinHash = s.pinHash, pinSalt = s.pinSalt,
                    isActive = s.isActive, createdAt = s.createdAt.orNow(),
                    updatedAt = s.updatedAt.orNow()
                )
            )
            Outbox.enqueue(db, businessId, Outbox.STAFF, s.uuid, Outbox.CREATE)
            imported++
        }
        val txIds = mutableMapOf<String, Long>()
        val newTx = mutableSetOf<String>()
        val pendingLinks = mutableListOf<Pair<Long, String>>()
        for (t in payload.transactions) {
            val businessId = businessIds[t.businessUuid] ?: continue
            val accountId = accountIds[t.accountUuid] ?: continue
            val existing = db.transactionDao().getByUuid(t.uuid)
                ?: t.idempotencyKey?.takeIf { it.isNotBlank() }
                    ?.let { db.transactionDao().findByIdempotencyKey(it) }
            if (existing != null) {
                txIds[t.uuid] = existing.id // duplicate-import protection
                continue
            }
            val id = db.transactionDao().insert(
                TransactionEntity(
                    uuid = t.uuid, businessId = businessId, accountId = accountId,
                    transactionType = t.transactionType, amountMinor = t.amountMinor,
                    paymentMode = t.paymentMode, transactionDate = t.transactionDate,
                    referenceNumber = t.referenceNumber, description = t.description,
                    notes = t.notes, createdAt = t.createdAt.orNow(),
                    updatedAt = t.updatedAt.orNow(), version = t.version,
                    isReversed = t.isReversed, idempotencyKey = t.idempotencyKey,
                    createdByStaffId = t.createdByStaffUuid?.let { staffIds[it] },
                    createdBy = t.createdBy
                )
            )
            Outbox.enqueue(db, businessId, Outbox.TRANSACTION, t.uuid, Outbox.CREATE)
            txIds[t.uuid] = id
            newTx += t.uuid
            t.reversesUuid?.let { pendingLinks += id to it }
            imported++
        }
        // Second pass: re-link reversals to the restored originals.
        for ((id, originalUuid) in pendingLinks) {
            val originalId = txIds[originalUuid]
            if (originalId != null && originalId != id) {
                db.transactionDao().updateReversalRef(id, originalId)
            }
        }
        for (a in payload.attachments) {
            if (a.transactionUuid !in newTx) continue
            if (db.attachmentDao().getByUuid(a.uuid) != null) continue
            val source = staged[a.entry] ?: continue
            val ext = a.extension.filter { it.isLetterOrDigit() }.ifBlank { "bin" }
            val dest = File(receiptsDir, "REC_restored_${a.uuid}.$ext")
            source.copyTo(dest, overwrite = true)
            written += dest
            db.attachmentDao().insert(
                AttachmentEntity(
                    uuid = a.uuid, transactionId = txIds.getValue(a.transactionUuid),
                    filePath = dest.absolutePath, mimeType = a.mimeType,
                    createdAt = a.createdAt.orNow()
                )
            )
        }
        val invoiceIds = mutableMapOf<String, Long>()
        val invoiceLinks = mutableListOf<Pair<Long, String>>()
        for (i in payload.invoices) {
            val businessId = businessIds[i.businessUuid] ?: continue
            db.invoiceDao().getByUuid(i.uuid)?.let { invoiceIds[i.uuid] = it.id; continue }
            val invoiceId = db.invoiceDao().insertInvoice(
                InvoiceEntity(
                    uuid = i.uuid, businessId = businessId,
                    accountId = i.accountUuid?.let { accountIds[it] },
                    invoiceNumber = i.invoiceNumber, financialYear = i.financialYear,
                    sequence = i.sequence, issueDate = i.issueDate, dueDate = i.dueDate,
                    placeOfSupply = i.placeOfSupply, isInterState = i.isInterState,
                    subtotalMinor = i.subtotalMinor, taxMinor = i.taxMinor,
                    grandTotalMinor = i.grandTotalMinor, roundOffMinor = i.roundOffMinor,
                    notes = i.notes, status = i.status, createdAt = i.createdAt.orNow(),
                    updatedAt = i.updatedAt.orNow(), kind = i.kind
                )
            )
            invoiceIds[i.uuid] = invoiceId
            i.originalUuid?.let { invoiceLinks += invoiceId to it }
            if (i.items.isNotEmpty()) {
                db.invoiceDao().insertItems(
                    i.items.map {
                        InvoiceItemEntity(
                            invoiceId = invoiceId, description = it.description,
                            hsnCode = it.hsnCode, quantityMilli = it.quantityMilli,
                            rateMinor = it.rateMinor, gstRateBps = it.gstRateBps,
                            lineTotalMinor = it.lineTotalMinor,
                            stockItemId = it.stockItemUuid?.let { u -> stockIds[u] }
                        )
                    }
                )
            }
            Outbox.enqueue(db, businessId, Outbox.INVOICE, i.uuid, Outbox.CREATE)
            imported++
        }
        // Credit notes point at their invoice; link once all are in.
        for ((id, originalUuid) in invoiceLinks) {
            val originalId = invoiceIds[originalUuid] ?: continue
            db.invoiceDao().getInvoiceWithItems(id)?.invoice?.let {
                db.invoiceDao().updateInvoice(it.copy(originalInvoiceId = originalId))
            }
        }
        // Audit rows have no identity of their own: bring them back only
        // for records this restore created, so repeats never duplicate.
        for (a in payload.audit) {
            val businessId = businessIds[a.businessUuid] ?: continue
            val belongsToNew = when {
                a.transactionUuid != null -> a.transactionUuid in newTx
                a.accountUuid != null -> a.accountUuid in newAccounts
                else -> a.businessUuid in newBusinesses
            }
            if (!belongsToNew) continue
            db.auditLogDao().insert(
                AuditLogEntity(
                    businessId = businessId,
                    accountId = a.accountUuid?.let { accountIds[it] },
                    transactionId = a.transactionUuid?.let { txIds[it] },
                    action = a.action, previousValue = a.previousValue,
                    newValue = a.newValue, reason = a.reason, createdAt = a.createdAt.orNow(),
                    actor = a.actor
                )
            )
        }
        return imported
    }

    private fun Long.orNow(): Long = if (this > 0L) this else System.currentTimeMillis()

    // ------------------------------------------------------------- legacy

    /** Decrypts an old Keystore-sealed (same-install) backup. */
    private fun legacyPayload(file: File): BackupPayloadV2 {
        val bytes = file.readBytes()
        val ivSize = bytes[0].toInt()
        require(ivSize in 12..16 && bytes.size > 1 + ivSize) { "Not a backup file" }
        val iv = bytes.sliceArray(1 until 1 + ivSize)
        val encrypted = bytes.sliceArray(1 + ivSize until bytes.size)
        val cipher = Cipher.getInstance(LEGACY_TRANSFORMATION)
        val key = legacyKey() ?: throw BackupCrypto.BadPasswordException()
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        val plain = try {
            cipher.doFinal(encrypted)
        } catch (e: javax.crypto.AEADBadTagException) {
            throw BackupCrypto.BadPasswordException()
        }
        val old = json.decodeFromString<LegacyPayload>(plain.toString(Charsets.UTF_8))
        return BackupPayloadV2(
            exportedAt = old.exportedAt,
            businesses = old.businesses.map {
                BusinessB(it.uuid, it.name, it.mode, it.address, it.gstin, it.currencyCode)
            },
            settings = old.settings,
            accounts = old.accounts.map {
                AccountB(
                    it.uuid, it.businessUuid, it.name, it.relationshipType, it.phone,
                    it.email, it.address, it.openingBalanceMinor, it.notes
                )
            },
            transactions = old.transactions.map {
                TransactionB(
                    uuid = it.uuid, businessUuid = it.businessUuid,
                    accountUuid = it.accountUuid, transactionType = it.transactionType,
                    amountMinor = it.amountMinor, paymentMode = it.paymentMode,
                    transactionDate = it.transactionDate,
                    referenceNumber = it.referenceNumber, description = it.description,
                    notes = it.notes, isReversed = it.isReversed,
                    idempotencyKey = it.idempotencyKey, reversesUuid = it.reversesUuid
                )
            }
        )
    }

    private fun legacyKey(): SecretKey? {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return (store.getEntry(LEGACY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val PAYLOAD_ENTRY = "payload.json"
        const val KEEP_LOCAL = 7
        const val LEGACY_ALIAS = "bahi_khata_backup"
        const val LEGACY_TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
