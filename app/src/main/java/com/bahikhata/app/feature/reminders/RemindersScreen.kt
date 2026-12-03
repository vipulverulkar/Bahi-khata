package com.bahikhata.app.feature.reminders

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.bahikhata.app.R
import com.bahikhata.app.core.designsystem.AmountText
import com.bahikhata.app.core.designsystem.EmptyState
import com.bahikhata.app.core.util.CurrencyFormatter
import com.bahikhata.app.core.util.DateUtils
import com.bahikhata.app.core.util.ShareHelper

private fun buildMessage(
    context: Context,
    template: String?,
    item: OutstandingAccount,
    businessName: String
): String {
    val tpl = template ?: context.getString(R.string.reminder_template)
    return try {
        tpl.format(
            item.account.name,
            businessName,
            CurrencyFormatter.format(item.summary.closingBalance.paise)
        )
    } catch (e: Exception) {
        tpl
    }
}

@Composable
fun RemindersScreen(viewModel: RemindersViewModel = hiltViewModel()) {
    val outstanding by viewModel.outstanding.collectAsState()
    val businessName by viewModel.businessName.collectAsState()
    val selected by viewModel.selected.collectAsState()
    val queue by viewModel.queue.collectAsState()
    val savedTemplate by viewModel.template.collectAsState()
    val leadDays by viewModel.leadDays.collectAsState()
    val context = LocalContext.current
    var templateText by remember(savedTemplate) { mutableStateOf(savedTemplate) }
    val effectiveTemplate = templateText ?: context.getString(R.string.reminder_template)

    fun send(item: OutstandingAccount, channel: String) {
        val message = buildMessage(context, effectiveTemplate, item, businessName)
        runCatching {
            when (channel) {
                "WHATSAPP" -> ShareHelper.openWhatsApp(context, item.account.phone, message)
                "SMS" -> ShareHelper.openSms(context, item.account.phone, message)
                else -> ShareHelper.shareText(context, message)
            }
        }.onSuccess { viewModel.logSent(item, channel, message) }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.reminders),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        OutlinedTextField(
            value = effectiveTemplate,
            onValueChange = { templateText = it },
            label = { Text(stringResource(R.string.reminder_template_label)) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3
        )
        if (templateText != savedTemplate) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { viewModel.saveTemplate(templateText) }) {
                    Text(stringResource(R.string.save_template))
                }
                if (savedTemplate != null) {
                    OutlinedButton(onClick = { viewModel.saveTemplate(null) }) {
                        Text(stringResource(R.string.reset))
                    }
                }
            }
        }
        val autoCount = remember(outstanding, leadDays) {
            AutoReminderPolicy.autoQueue(outstanding, leadDays = leadDays).size
        }
        if (queue == null && autoCount > 0) {
            Button(
                onClick = { viewModel.startAutoBulk(leadDays) },
                modifier = Modifier.fillMaxWidth().testTag("auto_remind_due")
            ) { Text(stringResource(R.string.auto_remind_due, autoCount)) }
        }

        // Bulk run: WhatsApp and SMS can only open one chat at a time, so
        // the app steps through the list; coming back shows the next person.
        val current = queue?.current?.let { id -> outstanding.firstOrNull { it.account.id == id } }
        if (queue != null && current != null) {
            Card(
                modifier = Modifier.fillMaxWidth().testTag("bulk_card"),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        stringResource(R.string.bulk_progress, queue!!.position, queue!!.total),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(current.account.name, fontWeight = FontWeight.SemiBold)
                        AmountText(paise = current.summary.closingBalance.paise)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { send(current, "WHATSAPP"); viewModel.advance() },
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.whatsapp)) }
                        OutlinedButton(
                            onClick = { send(current, "SMS"); viewModel.advance() },
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.sms)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = viewModel::advance) { Text(stringResource(R.string.skip)) }
                        TextButton(onClick = viewModel::stopBulk) { Text(stringResource(R.string.stop)) }
                    }
                }
            }
        } else if (outstanding.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selected.isEmpty()) {
                    TextButton(onClick = viewModel::selectAll) { Text(stringResource(R.string.select_all)) }
                    if (outstanding.any { it.isOverdue() || it.isDueToday() }) {
                        TextButton(onClick = viewModel::selectDue) { Text(stringResource(R.string.select_due)) }
                    }
                } else {
                    Button(
                        onClick = viewModel::startBulk,
                        modifier = Modifier.weight(1f).testTag("bulk_start")
                    ) { Text(stringResource(R.string.remind_selected, selected.size)) }
                    TextButton(onClick = viewModel::clearSelection) { Text(stringResource(R.string.clear)) }
                }
            }
        }

        if (outstanding.isEmpty()) {
            EmptyState()
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(outstanding, key = { it.account.id }) { item ->
                    ReminderCard(
                        item = item,
                        checked = item.account.id in selected,
                        onCheck = { viewModel.toggle(item.account.id) },
                        onSend = { channel -> send(item, channel) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ReminderCard(
    item: OutstandingAccount,
    checked: Boolean,
    onCheck: () -> Unit,
    onSend: (String) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = checked, onCheckedChange = { onCheck() })
                Text(
                    item.account.name,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                AmountText(paise = item.summary.closingBalance.paise)
            }
            item.account.dueDate?.let { due ->
                val (text, color) = when {
                    item.isOverdue() -> stringResource(R.string.overdue_since, DateUtils.formatDay(due)) to
                        MaterialTheme.colorScheme.error
                    item.isDueToday() -> stringResource(R.string.due_today) to
                        MaterialTheme.colorScheme.error
                    else -> stringResource(R.string.due_on, DateUtils.formatDay(due)) to
                        MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text(text, color = color, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                item.lastReminded?.let {
                    stringResource(R.string.last_reminded, DateUtils.formatDay(it), item.timesReminded)
                } ?: stringResource(R.string.never_reminded),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onSend("WHATSAPP") },
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.share_via_whatsapp)) }
                OutlinedButton(
                    onClick = { onSend("SMS") },
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.sms)) }
                OutlinedButton(
                    onClick = { onSend("SHARE") },
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.share)) }
            }
        }
    }
}
