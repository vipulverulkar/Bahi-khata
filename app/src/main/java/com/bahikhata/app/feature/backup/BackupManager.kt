package com.bahikhata.app.feature.backup

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.room.withTransaction
import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.data.local.entity.AccountEntity
import com.bahikhata.app.data.local.entity.BusinessEntity
import com.bahikhata.app.data.local.entity.BusinessSettingsEntity
import com.bahikhata.app.data.local.entity.TransactionEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
private data class BackupPayload(
    val version: Int = 1,
    val exportedAt: Long,
    val businesses: List<BusinessBackup>,
    val settings: List<BusinessSettingsBackup> = emptyList(),
    val accounts: List<AccountBackup>,
    val transactions: List<TransactionBackup>
)

@Serializable
private data class BusinessBackup(
    val uuid: String,
    val name: String,
    val mode: String,
    val address: String? = null,
    val gstin: String? = null,
    val currencyCode: String = "INR"
)

@Serializable
private data class BusinessSettingsBackup(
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
private data class AccountBackup(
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
private data class TransactionBackup(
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
    // Stable UUID of the reversed original; numeric ids change on restore.
    val reversesUuid: String? = null
)

/**
 * Encrypted backup: JSON payload sealed with AES-256-GCM. The key lives in
 * the Android Keystore and never leaves it.
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: BahiKhataDatabase
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val backupDir: File
        get() = File(context.getExternalFilesDir(null), "backups").apply { mkdirs() }

    suspend fun createBackup(): File {
        val businesses = db.businessDao().listActive()
        val payload = BackupPayload(
            exportedAt = System.currentTimeMillis(),
            businesses = businesses.map { it.toBackup() },
            settings = businesses.mapNotNull { b ->
                db.settingsDao().getBusinessSettings(b.id)?.toBackup(b.uuid)
            },
            accounts = businesses.flatMap { b ->
                db.accountDao().listActiveByBusiness(b.id).map { it.toBackup(b.uuid) }
            },
            transactions = businesses.flatMap { b ->
                db.transactionDao()
                    .listByBusinessAndRange(b.id, 0L, Long.MAX_VALUE)
                    .mapNotNull { it.toBackup(businesses, b) }
            }
        )
        val plain = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plain)
        val file = File(backupDir, "bahi_khata_${System.currentTimeMillis()}.bkp")
        file.outputStream().use {
            it.write(iv.size)
            it.write(iv)
            it.write(encrypted)
        }
        val checksum = sha256(file.readBytes())
        db.backupDao().insert(
            com.bahikhata.app.data.local.entity.BackupRecordEntity(
                fileName = file.name,
                checksumSha256 = checksum,
                recordCount = payload.accounts.size + payload.transactions.size
            )
        )
        return file
    }

    suspend fun restoreBackup(file: File): Int {
        val bytes = file.readBytes()
        val ivSize = bytes[0].toInt()
        val iv = bytes.sliceArray(1 until 1 + ivSize)
        val encrypted = bytes.sliceArray(1 + ivSize until bytes.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        val plain = cipher.doFinal(encrypted)
        val payload = json.decodeFromString<BackupPayload>(plain.toString(Charsets.UTF_8))
        return db.withTransaction {
            var imported = 0
            val businessIdByUuid = mutableMapOf<String, Long>()
            for (b in payload.businesses) {
                val existing = db.businessDao().listActive().firstOrNull { it.uuid == b.uuid }
                val id = existing?.id ?: db.businessDao().insert(
                    BusinessEntity(
                        uuid = b.uuid,
                        userId = 0L,
                        name = b.name,
                        mode = b.mode,
                        address = b.address,
                        gstin = b.gstin,
                        currencyCode = b.currencyCode
                    )
                )
                businessIdByUuid[b.uuid] = id
            }
            // Business settings: only fill in when the target has none,
            // so a restore never clobbers newer local preferences.
            for (s in payload.settings) {
                val businessId = businessIdByUuid[s.businessUuid] ?: continue
                if (db.settingsDao().getBusinessSettings(businessId) == null) {
                    db.settingsDao().putBusinessSettings(
                        BusinessSettingsEntity(
                            businessId = businessId,
                            language = s.language,
                            theme = s.theme,
                            currencyCode = s.currencyCode,
                            dateFormat = s.dateFormat,
                            financialYearStartMonth = s.financialYearStartMonth,
                            defaultPaymentMode = s.defaultPaymentMode,
                            defaultUpiId = s.defaultUpiId,
                            merchantName = s.merchantName,
                            notificationsEnabled = s.notificationsEnabled
                        )
                    )
                }
            }
            val accountIdByUuid = mutableMapOf<String, Long>()
            for (a in payload.accounts) {
                val businessId = businessIdByUuid[a.businessUuid] ?: continue
                val existingAccount = db.accountDao()
                    .listActiveByBusiness(businessId)
                    .firstOrNull { it.uuid == a.uuid }
                val id = existingAccount?.id ?: db.accountDao().insert(
                    AccountEntity(
                        uuid = a.uuid,
                        businessId = businessId,
                        name = a.name,
                        relationshipType = a.relationshipType,
                        phone = a.phone,
                        email = a.email,
                        address = a.address,
                        openingBalanceMinor = a.openingBalanceMinor,
                        notes = a.notes
                    )
                )
                accountIdByUuid[a.uuid] = id
                if (existingAccount == null) imported++
            }
            val newIdByUuid = mutableMapOf<String, Long>()
            val pendingReversalLinks = mutableListOf<Pair<Long, String>>()
            for (t in payload.transactions) {
                val businessId = businessIdByUuid[t.businessUuid] ?: continue
                val accountId = accountIdByUuid[t.accountUuid] ?: continue
                if (!t.idempotencyKey.isNullOrBlank() &&
                    db.transactionDao().findByIdempotencyKey(t.idempotencyKey) != null
                ) {
                    continue // Duplicate import protection.
                }
                val newId = db.transactionDao().insert(
                    TransactionEntity(
                        uuid = t.uuid,
                        businessId = businessId,
                        accountId = accountId,
                        transactionType = t.transactionType,
                        amountMinor = t.amountMinor,
                        paymentMode = t.paymentMode,
                        transactionDate = t.transactionDate,
                        referenceNumber = t.referenceNumber,
                        description = t.description,
                        notes = t.notes,
                        isReversed = t.isReversed,
                        idempotencyKey = t.idempotencyKey
                    )
                )
                newIdByUuid[t.uuid] = newId
                if (t.reversesUuid != null) {
                    pendingReversalLinks.add(newId to t.reversesUuid)
                }
                imported++
            }
            // Second pass: re-link reversals to the restored originals.
            for ((newId, originalUuid) in pendingReversalLinks) {
                val originalNewId = newIdByUuid[originalUuid]
                if (originalNewId != null && originalNewId != newId) {
                    db.transactionDao().updateReversalRef(newId, originalNewId)
                }
            }
            imported
        }
    }

    fun listBackupFiles(): List<File> =
        backupDir.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return generator.generateKey()
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    private fun BusinessSettingsEntity.toBackup(businessUuid: String) = BusinessSettingsBackup(
        businessUuid = businessUuid,
        language = language,
        theme = theme,
        currencyCode = currencyCode,
        dateFormat = dateFormat,
        financialYearStartMonth = financialYearStartMonth,
        defaultPaymentMode = defaultPaymentMode,
        defaultUpiId = defaultUpiId,
        merchantName = merchantName,
        notificationsEnabled = notificationsEnabled
    )

    private fun BusinessEntity.toBackup() = BusinessBackup(
        uuid = uuid, name = name, mode = mode,
        address = address, gstin = gstin, currencyCode = currencyCode
    )

    private fun AccountEntity.toBackup(businessUuid: String) = AccountBackup(
        uuid = uuid, businessUuid = businessUuid, name = name,
        relationshipType = relationshipType, phone = phone, email = email,
        address = address, openingBalanceMinor = openingBalanceMinor, notes = notes
    )

    private suspend fun TransactionEntity.toBackup(
        businesses: List<BusinessEntity>,
        current: BusinessEntity
    ): TransactionBackup? {
        val account = db.accountDao().getById(accountId) ?: return null
        val businessUuid = businesses.firstOrNull { it.id == businessId }?.uuid
            ?: current.uuid
        return TransactionBackup(
            uuid = uuid, businessUuid = businessUuid, accountUuid = account.uuid,
            transactionType = transactionType, amountMinor = amountMinor,
            paymentMode = paymentMode, transactionDate = transactionDate,
            referenceNumber = referenceNumber, description = description,
            notes = notes, isReversed = isReversed, idempotencyKey = idempotencyKey,
            reversesUuid = reversesTransactionId?.let {
                db.transactionDao().getById(it)?.uuid
            }
        )
    }

    private companion object {
        const val ALIAS = "bahi_khata_backup"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
