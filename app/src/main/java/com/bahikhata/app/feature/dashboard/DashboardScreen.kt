package com.bahikhata.app.feature.dashboard

import com.bahikhata.app.core.designsystem.label
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.bahikhata.app.R
import com.bahikhata.app.core.designsystem.AmountText
import com.bahikhata.app.core.designsystem.LoadingState
import com.bahikhata.app.core.designsystem.SummaryCard
import com.bahikhata.app.core.util.DateUtils
import com.bahikhata.app.domain.model.Permission
import com.bahikhata.app.domain.model.TransactionType
import com.bahikhata.app.domain.model.can

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel = hiltViewModel(),
    onAddTransaction: (String) -> Unit,
    onOpenLedger: (Long) -> Unit,
    onOpenBusinesses: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenInvoices: () -> Unit,
    onOpenInventory: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val user by viewModel.session.active.collectAsState()
    if (state.isLoading) {
        LoadingState()
        return
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = stringResource(R.string.dashboard_greeting),
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = state.businessName.ifEmpty { stringResource(R.string.business) },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            if (user.can(Permission.MANAGE_SETTINGS)) {
                OutlinedButton(onClick = onOpenBusinesses) {
                    Text(stringResource(R.string.switch_business))
                }
            }
        }
        state.summary?.let { summary ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryCard(
                    title = stringResource(R.string.you_will_receive),
                    amountPaise = summary.totalReceivable.paise,
                    modifier = Modifier.weight(1f),
                    currencyCode = state.currencyCode
                )
                SummaryCard(
                    title = stringResource(R.string.you_need_to_pay),
                    amountPaise = summary.totalPayable.paise,
                    modifier = Modifier.weight(1f),
                    currencyCode = state.currencyCode
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryCard(
                    title = stringResource(R.string.todays_received),
                    amountPaise = summary.todayReceived.paise,
                    modifier = Modifier.weight(1f),
                    currencyCode = state.currencyCode
                )
                SummaryCard(
                    title = stringResource(R.string.todays_paid),
                    amountPaise = summary.todayPaid.paise,
                    modifier = Modifier.weight(1f),
                    currencyCode = state.currencyCode
                )
            }
            Text(
                text = "${stringResource(R.string.customers)}: ${summary.customerCount}   " +
                    "${stringResource(R.string.suppliers)}: ${summary.supplierCount}",
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onAddTransaction("RECEIVED") },
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.money_received)) }
            Button(
                onClick = { onAddTransaction("PAID") },
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.money_paid)) }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = onOpenReports, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.reports))
            }
            OutlinedButton(onClick = onOpenReminders, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.reminders))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = onOpenInvoices, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.invoices))
            }
            OutlinedButton(onClick = onOpenInventory, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.inventory))
            }
        }
        Text(
            text = stringResource(R.string.recent_transactions),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        state.recent.forEach { tx ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        tx.description ?: tx.type.label(),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        DateUtils.formatDay(tx.transactionDate, pattern = state.datePattern),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                AmountText(
                    paise = if (tx.type == TransactionType.RECEIVED) tx.amount.paise
                    else -tx.amount.paise,
                    currencyCode = state.currencyCode
                )
            }
        }
    }
}
