package com.bahikhata.app.data.repository

import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.domain.model.ActorSource
import com.bahikhata.app.domain.model.AuditEntry
import com.bahikhata.app.domain.model.Permission
import com.bahikhata.app.domain.model.can
import com.bahikhata.app.domain.repository.AuditRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

class AuditRepositoryImpl @Inject constructor(
    private val db: BahiKhataDatabase,
    private val actor: ActorSource = ActorSource.OWNER
) : AuditRepository {

    override fun observeLog(
        businessId: Long,
        actions: List<String>?,
        limit: Int
    ): Flow<List<AuditEntry>> {
        val user = actor.current()
        if (!user.can(Permission.MANAGE_SETTINGS)) return flowOf(emptyList())
        if (user is com.bahikhata.app.domain.model.ActiveUser.Staff && user.businessId != businessId) {
            return flowOf(emptyList())
        }
        return db.auditLogDao().observePage(
            businessId, actions == null, actions.orEmpty(), limit.coerceIn(1, 5_000)
        )
            .map { rows ->
                rows.map { row ->
                    AuditEntry(
                        id = row.log.id,
                        action = row.log.action,
                        accountName = row.accountName,
                        actor = row.log.actor,
                        previousValue = row.log.previousValue,
                        newValue = row.log.newValue,
                        reason = row.log.reason,
                        createdAt = row.log.createdAt
                    )
                }
            }
    }
}
