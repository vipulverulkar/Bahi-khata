package com.bahikhata.app.feature.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.bahikhata.app.R
import com.bahikhata.app.core.designsystem.AmountText
import com.bahikhata.app.core.designsystem.DateField
import com.bahikhata.app.core.designsystem.EmptyState
import com.bahikhata.app.core.designsystem.ErrorState
import com.bahikhata.app.core.designsystem.LoadingState
import com.bahikhata.app.core.util.CurrencyFormatter
import com.bahikhata.app.core.util.DateUtils
import com.bahikhata.app.domain.model.Permission
import com.bahikhata.app.domain.model.TransactionType
import com.bahikhata.app.domain.model.can
import java.io.File

@Composable
fun LedgerScreen(
    accountId: Long,
    viewModel: LedgerViewModel = hiltViewModel(),
    onAddTransaction: (String, Long) -> Unit,
    onEditTransaction: (Long) -> Unit,
    onArchived: () -> Unit,
    onSharePdf: (File) -> Unit,
    onShareCsv: (File) -> Unit
) {
    val state by viewModel.state.collectAsState()
    val query by viewModel.query.collectAsState()
    val from by viewModel.from.collectAsState()
    val to by viewModel.to.collectAsState()
    val user by viewModel.session.active.collectAsState()
    val context = LocalContext.current
    var showArchiveDialog by remember { mutableStateOf(false) }

    if (showArchiveDialog) {
        AlertDialog(
            onDismissRequest = { showArchiveDialog = false },
            title = { Text(stringResource(R.string.delete_account_title)) },
            text = { Text(stringResource(R.string.delete_account_body)) },
            confirmButton = {
                TextButton(onClick = {
                    showArchiveDialog = false
                    viewModel.archiveAccount(onArchived)
                }) { Text(stringResource(R.string.archive_account)) }
            },
            dismissButton = {
                TextButton(onClick = { showArchiveDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    LaunchedEffect(state.generatedFile) {
        val file = state.generatedFile ?: return@LaunchedEffect
        if (file.name.endsWith(".pdf")) onSharePdf(file) else onShareCsv(file)
        viewModel.consumeFile()
    }

    if (state.isLoading) {
        LoadingState()
        return
    }
    state.error?.let {
        ErrorState(it)
        return
    }
    val account = state.account ?: return

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                account.name,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (user.can(Permission.MANAGE_ACCOUNTS)) {
                TextButton(onClick = { showArchiveDialog = true }) {
                    Text(stringResource(R.string.archive_account))
                }
            }
        }
        account.phone?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        val closing = state.rows.lastOrNull()?.runningBalance ?: account.openingBalance
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(stringResource(R.string.closing_balance))
            AmountText(paise = closing.paise, currencyCode = state.currencyCode)
        }
        Text(
            text = "${stringResource(R.string.opening_balance)}: " +
                CurrencyFormatter.format(account.openingBalance.paise, state.currencyCode),
            style = MaterialTheme.typography.bodySmall
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onAddTransaction("RECEIVED", accountId) },
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.money_received)) }
            Button(
                onClick = { onAddTransaction("PAID", accountId) },
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.money_paid)) }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { viewModel.generatePdf(context) },
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.download_pdf)) }
            OutlinedButton(
                onClick = { viewModel.generateCsv(context) },
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.export_csv)) }
        }
        OutlinedTextField(
            value = query,
            onValueChange = viewModel::setQuery,
            label = { Text(stringResource(R.string.search)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            from?.let {
                DateField(
                    label = stringResource(R.string.date_from),
                    millis = it,
                    onPick = viewModel::setFrom,
                    modifier = Modifier.weight(1f)
                )
            } ?: DateField(
                label = stringResource(R.string.date_from),
                millis = state.rows.firstOrNull()?.transaction?.transactionDate
                    ?: System.currentTimeMillis(),
                onPick = viewModel::setFrom,
                modifier = Modifier.weight(1f)
            )
            to?.let {
                DateField(
                    label = stringResource(R.string.date_to),
                    millis = it,
                    onPick = viewModel::setTo,
                    modifier = Modifier.weight(1f)
                )
            } ?: DateField(
                label = stringResource(R.string.date_to),
                millis = System.currentTimeMillis(),
                onPick = viewModel::setTo,
                modifier = Modifier.weight(1f)
            )
        }
        if (query.isNotBlank() || from != null || to != null) {
            TextButton(onClick = {
                viewModel.setQuery("")
                viewModel.clearDateFilter()
            }) { Text(stringResource(R.string.clear_filters)) }
        }
        // Running balances come from the full history; filters only hide rows.
        val visible = remember(state.rows, query, from, to) {
            val dayStart = from?.let { DateUtils.startOfDay(it) }
            val dayEndExclusive = to?.let { DateUtils.startOfDay(it) + 86_400_000L }
            state.rows.filter { row ->
                val tx = row.transaction
                val matchesQuery = query.isBlank() ||
                    tx.description?.contains(query, ignoreCase = true) == true ||
                    tx.type.name.contains(query, ignoreCase = true) ||
                    tx.referenceNumber?.contains(query, ignoreCase = true) == true
                val afterFrom = dayStart == null || tx.transactionDate >= dayStart
                val beforeTo = dayEndExclusive == null || tx.transactionDate < dayEndExclusive
                matchesQuery && afterFrom && beforeTo
            }
        }
        if (visible.isEmpty()) {
            EmptyState()
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(visible, key = { it.transaction.id }) { row ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    row.transaction.description
                                        ?: row.transaction.type.name,
                                    fontWeight = FontWeight.SemiBold
                                )
                                AmountText(
                                    paise = row.runningBalance.paise,
                                    currencyCode = state.currencyCode
                                )
                            }
                            Text(
                                DateUtils.formatDay(
                                    row.transaction.transactionDate,
                                    pattern = state.datePattern
                                ),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (row.debit.paise != 0L) {
                                        "Dr ${CurrencyFormatter.format(row.debit.paise, state.currencyCode)}"
                                    } else {
                                        "Cr ${CurrencyFormatter.format(row.credit.paise, state.currencyCode)}"
                                    },
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (!row.transaction.isReversed &&
                                    row.transaction.type != TransactionType.REVERSAL
                                ) {
                                    if (user.can(Permission.EDIT_TXN)) {
                                        TextButton(
                                            onClick = {
                                                onEditTransaction(row.transaction.id)
                                            }
                                        ) { Text(stringResource(R.string.edit)) }
                                    }
                                    if (user.can(Permission.REVERSE_TXN)) {
                                        TextButton(
                                            onClick = {
                                                viewModel.reverseTransaction(
                                                    row.transaction.id, null
                                                )
                                            }
                                        ) { Text(stringResource(R.string.reverse)) }
                                    }
                                } else {
                                    Text(
                                        stringResource(R.string.reversed),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
