package com.bahikhata.app.feature.reminders

import com.bahikhata.app.core.util.DateUtils

/** Play-safe auto-reminder rules: no SMS permission, user still taps send. */
object AutoReminderPolicy {
    const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000

    val ALLOWED_LEAD_DAYS = listOf(0, 1, 3, 7)

    fun coerceLeadDays(days: Int): Int = days.coerceIn(0, 30)

    /**
     * Due-driven auto queue: overdue + due today + due within [leadDays].
     * Accounts with no due date stay manual. Sorted overdue-first via
     * [RemindersViewModel.sortForReminders].
     */
    fun autoQueue(
        list: List<OutstandingAccount>,
        today: Long = DateUtils.startOfToday(),
        leadDays: Int = 3
    ): List<OutstandingAccount> {
        val horizon = today + coerceLeadDays(leadDays) * MILLIS_PER_DAY
        return RemindersViewModel.sortForReminders(
            list.filter { item ->
                val due = item.account.dueDate ?: return@filter false
                due < today || due == today || (due > today && due <= horizon)
            },
            today
        )
    }
}
