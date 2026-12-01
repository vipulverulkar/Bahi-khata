package com.bahikhata.app.feature.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.bahikhata.app.MainActivity
import com.bahikhata.app.R
import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.core.datastore.PreferencesManager
import com.bahikhata.app.core.util.CurrencyFormatter
import com.bahikhata.app.core.util.DateUtils
import com.bahikhata.app.data.mapper.toDomain
import com.bahikhata.app.domain.accounting.AccountingEngine
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

@EntryPoint
@InstallIn(SingletonComponent::class)
interface DueReminderEntryPoint {
    fun database(): BahiKhataDatabase
    fun preferences(): PreferencesManager
}

/** One account whose payment is due today or earlier and still unpaid. */
data class DuePayment(val name: String, val amountMinor: Long, val dueDate: Long)

/**
 * Once a day: if any customer's payment is due (today or overdue) and still
 * owed, post one notification listing them. Reads only; never sends anything.
 */
class DueReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val entry = EntryPointAccessors.fromApplication(applicationContext, DueReminderEntryPoint::class.java)
        val prefs = entry.preferences()
        if (!prefs.observeDueAlerts().first()) return Result.success()
        val leadDays = AutoReminderPolicy.coerceLeadDays(prefs.observeReminderLeadDays().first())
        val horizon = System.currentTimeMillis() + leadDays * AutoReminderPolicy.MILLIS_PER_DAY
        val due = findDue(entry.database(), DateUtils.endOfDay(horizon))
        if (due.isNotEmpty()) notify(applicationContext, due)
        return Result.success()
    }

    companion object {
        const val EXTRA_OPEN_REMINDERS = "open_reminders"
        const val ACTION_OPEN_REMINDERS = "com.bahikhata.app.OPEN_REMINDERS"
        private const val WORK_NAME = "due_payment_alerts"
        private const val CHANNEL_ID = "payments_due"
        private const val NOTIFICATION_ID = 4101

        /** Daily, first run around 9am. KEEP so app starts don't reset it. */
        fun schedule(context: Context) {
            val now = Calendar.getInstance()
            val next = (now.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, 9)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                if (!after(now)) add(Calendar.DAY_OF_MONTH, 1)
            }
            val request = PeriodicWorkRequestBuilder<DueReminderWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(next.timeInMillis - now.timeInMillis, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request
            )
        }

        /** Receivable accounts with a due date on or before [asOf] and money still owed. */
        suspend fun findDue(db: BahiKhataDatabase, asOf: Long): List<DuePayment> =
            db.businessDao().listActive().flatMap { business ->
                db.accountDao().listActiveByBusiness(business.id)
                    .filter { it.dueDate != null && it.dueDate <= asOf }
                    .mapNotNull { entity ->
                        val account = entity.toDomain()
                        val txs = db.transactionDao().listByAccount(entity.id).map { it.toDomain() }
                        val closing = AccountingEngine.summarize(account, txs).closingBalance
                        val owesUs = AccountingEngine.directionOf(account.relationshipType, closing) ==
                            AccountingEngine.BalanceDirection.RECEIVABLE
                        if (owesUs) DuePayment(account.name, closing.abs().paise, entity.dueDate!!) else null
                    }
            }.sortedBy { it.dueDate }

        private fun notify(context: Context, due: List<DuePayment>) {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) return
            val manager = context.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= 26 && manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        context.getString(R.string.channel_payments_due),
                        NotificationManager.IMPORTANCE_DEFAULT
                    )
                )
            }
            val openIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_REMINDERS
                putExtra(EXTRA_OPEN_REMINDERS, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            val open = PendingIntent.getActivity(
                context, 0, openIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val title = context.resources.getQuantityString(R.plurals.payments_due_title, due.size, due.size)
            val today = DateUtils.startOfToday()
            val lines = due.take(5).map {
                val whenText = when {
                    it.dueDate < today -> context.getString(
                        R.string.overdue_since, DateUtils.formatDay(it.dueDate)
                    )
                    it.dueDate == today -> context.getString(R.string.due_today)
                    else -> context.getString(R.string.due_on, DateUtils.formatDay(it.dueDate))
                }
                "${it.name}: ${CurrencyFormatter.format(it.amountMinor)} ($whenText)"
            }
            // Names and amounts stay off the lock screen.
            val public = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .build()
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(lines.joinToString(" · "))
                .setStyle(NotificationCompat.InboxStyle().also { s -> lines.forEach(s::addLine) })
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(public)
                .setContentIntent(open)
                .addAction(0, context.getString(R.string.view_reminders), open)
                .setAutoCancel(true)
                .build()
            runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification) }
        }
    }
}
