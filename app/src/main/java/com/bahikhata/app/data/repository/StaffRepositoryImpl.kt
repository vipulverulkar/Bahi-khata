package com.bahikhata.app.data.repository

import androidx.room.withTransaction
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.common.runCatchingResult
import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.core.security.PinHasher
import com.bahikhata.app.data.local.entity.StaffEntity
import com.bahikhata.app.domain.model.StaffMember
import com.bahikhata.app.domain.model.StaffRole
import com.bahikhata.app.domain.repository.StaffRepository
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class StaffRepositoryImpl @Inject constructor(
    private val db: BahiKhataDatabase
) : StaffRepository {

    override fun observeStaff(businessId: Long): Flow<List<StaffMember>> =
        db.staffDao().observeActiveByBusiness(businessId).map { list ->
            list.map { it.toDomain() }
        }

    override suspend fun getStaff(staffId: Long): StaffMember? =
        db.staffDao().getById(staffId)?.toDomain()

    override suspend fun createStaff(
        businessId: Long,
        name: String,
        phone: String?,
        role: StaffRole,
        pin: String,
        assignable: Set<StaffRole>
    ): Result<Long> = runCatchingResult {
        require(name.isNotBlank()) { "Staff name cannot be empty" }
        require(role in assignable) { "You cannot assign the ${role.name} role" }
        requireValidPin(pin)
        db.businessDao().getById(businessId)
            ?: throw IllegalArgumentException("Business not found")
        val salt = PinHasher.generateSalt()
        db.withTransaction {
            val id = db.staffDao().insert(
                StaffEntity(
                    uuid = UUID.randomUUID().toString(),
                    businessId = businessId,
                    name = name.trim(),
                    phone = phone?.trim()?.ifBlank { null },
                    role = role.name,
                    pinHash = PinHasher.hash(pin, salt),
                    pinSalt = PinHasher.encodeSalt(salt)
                )
            )
            val created = db.staffDao().getById(id)!!
            Outbox.enqueue(db, businessId, Outbox.STAFF, created.uuid, Outbox.CREATE)
            id
        }
    }

    override suspend fun updateStaff(
        staffId: Long,
        name: String,
        phone: String?,
        role: StaffRole,
        assignable: Set<StaffRole>
    ): Result<Unit> = runCatchingResult {
        require(name.isNotBlank()) { "Staff name cannot be empty" }
        val existing = db.staffDao().getById(staffId)
            ?: throw IllegalArgumentException("Staff member not found")
        if (existing.role != role.name) {
            require(role in assignable) { "You cannot assign the ${role.name} role" }
        }
        db.withTransaction {
            db.staffDao().update(
                existing.copy(
                    name = name.trim(),
                    phone = phone?.trim()?.ifBlank { null },
                    role = role.name,
                    updatedAt = System.currentTimeMillis()
                )
            )
            Outbox.enqueue(
                db, existing.businessId, Outbox.STAFF, existing.uuid, Outbox.UPDATE
            )
        }
    }

    override suspend fun resetPin(staffId: Long, newPin: String): Result<Unit> =
        runCatchingResult {
            requireValidPin(newPin)
            val existing = db.staffDao().getById(staffId)
                ?: throw IllegalArgumentException("Staff member not found")
            val salt = PinHasher.generateSalt()
            db.staffDao().update(
                existing.copy(
                    pinHash = PinHasher.hash(newPin, salt),
                    pinSalt = PinHasher.encodeSalt(salt),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }

    override suspend fun archiveStaff(staffId: Long): Result<Unit> = runCatchingResult {
        val existing = db.staffDao().getById(staffId)
            ?: throw IllegalArgumentException("Staff member not found")
        db.withTransaction {
            db.staffDao().archive(staffId)
            Outbox.enqueue(
                db, existing.businessId, Outbox.STAFF, existing.uuid, Outbox.ARCHIVE
            )
        }
    }

    override suspend fun verifyPin(staffId: Long, pin: String): Boolean {
        val staff = db.staffDao().getById(staffId) ?: return false
        if (!staff.isActive) return false
        return try {
            PinHasher.hash(pin, PinHasher.decodeSalt(staff.pinSalt)) == staff.pinHash
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    private fun requireValidPin(pin: String) {
        require(pin.length >= 4 && pin.all { it.isDigit() }) {
            "Staff PIN must be at least 4 digits"
        }
    }

    private fun StaffEntity.toDomain() = StaffMember(
        id = id,
        uuid = uuid,
        businessId = businessId,
        name = name,
        phone = phone,
        role = StaffRole.fromName(role),
        isActive = isActive
    )
}
