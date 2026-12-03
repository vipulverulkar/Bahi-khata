package com.bahikhata.app.data.repository

import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.common.runCatchingResult
import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.data.local.entity.ReminderEntity
import com.bahikhata.app.domain.model.ActorSource
import com.bahikhata.app.domain.model.Permission
import com.bahikhata.app.domain.model.require
import com.bahikhata.app.domain.model.requireBusiness
import com.bahikhata.app.domain.repository.ReminderRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ReminderRepositoryImpl @Inject constructor(
    private val db: BahiKhataDatabase,
    private val actor: ActorSource = ActorSource.OWNER
) : ReminderRepository {

    override fun observeLastSent(businessId: Long): Flow<Map<Long, Pair<Long, Int>>> =
        db.reminderDao().observeLastByBusiness(businessId).map { rows ->
            rows.associate { it.accountId to (it.lastAt to it.count) }
        }

    /**
     * Records that the user opened WhatsApp/SMS/share for a reminder. The
     * app can't see whether the message was actually sent, so this is
     * "reminder opened", which is what the history shows.
     */
    override suspend fun logSent(
        accountId: Long,
        channel: String,
        message: String,
        amountMinor: Long
    ): Result<Unit> = runCatchingResult {
        actor.require(Permission.EXPORT_SHARE)
        val account = db.accountDao().getById(accountId)
            ?: throw IllegalArgumentException("Account not found")
        actor.requireBusiness(account.businessId)
        db.reminderDao().insert(
            ReminderEntity(
                accountId = accountId,
                channel = channel,
                message = message,
                amountMinor = amountMinor,
                status = "OPENED"
            )
        )
    }
}
