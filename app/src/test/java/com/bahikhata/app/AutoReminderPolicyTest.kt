package com.bahikhata.app

import com.bahikhata.app.core.util.DateUtils
import com.bahikhata.app.core.util.Money
import com.bahikhata.app.domain.model.Account
import com.bahikhata.app.domain.model.AccountSummary
import com.bahikhata.app.domain.model.RelationshipType
import com.bahikhata.app.feature.reminders.AutoReminderPolicy
import com.bahikhata.app.feature.reminders.OutstandingAccount
import org.junit.Assert.assertEquals
import org.junit.Test

class AutoReminderPolicyTest {

    private fun item(id: Long, dueDate: Long?, paise: Long = 500_00): OutstandingAccount {
        val account = Account(
            id = id,
            uuid = "uuid-$id",
            businessId = 1,
            name = "C$id",
            relationshipType = RelationshipType.CUSTOMER_RECEIVABLE,
            dueDate = dueDate
        )
        val summary = AccountSummary(
            account = account,
            closingBalance = Money(paise),
            totalReceived = Money.ZERO,
            totalPaid = Money.ZERO,
            lastTransactionDate = null
        )
        return OutstandingAccount(account, summary)
    }

    @Test
    fun autoQueueIncludesOverdueDueAndUpcomingWithinLead() {
        val today = DateUtils.startOfToday()
        val day = AutoReminderPolicy.MILLIS_PER_DAY
        val overdue = item(1, today - day)
        val dueToday = item(2, today)
        val upcoming = item(3, today + 2 * day)
        val far = item(4, today + 10 * day)
        val noDue = item(5, null)

        val result = AutoReminderPolicy.autoQueue(
            listOf(far, noDue, upcoming, dueToday, overdue),
            today,
            leadDays = 3
        ).map { it.account.id }

        // Overdue first, then due today, then upcoming; far and no-due excluded.
        assertEquals(listOf(1L, 2L, 3L), result)
    }

    @Test
    fun leadZeroMeansDueAndOverdueOnly() {
        val today = DateUtils.startOfToday()
        val day = AutoReminderPolicy.MILLIS_PER_DAY
        val upcoming = item(1, today + day)
        val dueToday = item(2, today)

        val result = AutoReminderPolicy.autoQueue(
            listOf(upcoming, dueToday), today, leadDays = 0
        ).map { it.account.id }

        assertEquals(listOf(2L), result)
    }

    @Test
    fun coerceLeadDaysClampsToRange() {
        assertEquals(0, AutoReminderPolicy.coerceLeadDays(-5))
        assertEquals(30, AutoReminderPolicy.coerceLeadDays(99))
        assertEquals(3, AutoReminderPolicy.coerceLeadDays(3))
    }
}
