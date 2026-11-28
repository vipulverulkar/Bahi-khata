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
import com.bahikhata.app.core.designsystem.label
import com.bahikhata.app.domain.model.isInvoiceLinked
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
    var reverseTarget by remember { mutableStateOf<Long?>(null) }
    var reverseReason by remember { mutableStateOf("") }

    reverseTarget?.let { targetId ->
        AlertDialog(
            onDismissRequest = { reverseTarget = null },
            title = { Text(stringResource(R.string.reverse_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.reverse_body))
                    OutlinedTextField(
                        value = reverseReason,
                        onValueChange = { reverseReason = it },
                        label = { Text(stringResource(R.string.reverse_reason)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.reverseTransaction(targetId, reverseReason)
                    reverseTarget = null
                    reverseReason = ""
                }) { Text(stringResource(R.string.reverse)) }
            },
            dismissButton = {
                TextButton(onClick = { reverseTarget = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showArchiveDialog) {
        AlertDialog(
            onDismissRequest = { showArchiveDialog = false },
            title = { Text(stringResource(R.string.delete_account_title)) },
            text = {
                val closingNow = state.rows.lastOrNull()?.runningBalance
                    ?: state.account?.openingBalance
                if (closingNow != null && !closingNow.isZero()) {
                    Text(
                        stringResource(
                            R.string.archive_with_balance,
                            CurrencyFormatter.format(closingNow.abs().paise, state.currencyCode)
                        )
                    )
                } else {
                    Text(stringResource(R.string.delete_account_body))
                }
            },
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
        state.message?.let { msg ->
            Text(msg, color = MaterialTheme.colorScheme.error)
            LaunchedEffect(msg) {
                kotlinx.coroutines.delay(4_000)
                viewModel.consumeMessage()
            }
        }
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
                    modifier = Modifier.weight(1f),
                    pattern = state.datePattern
                )
            } ?: DateField(
                label = stringResource(R.string.date_from),
                millis = state.rows.firstOrNull()?.transaction?.transactionDate
                    ?: System.currentTimeMillis(),
                onPick = viewModel::setFrom,
                modifier = Modifier.weight(1f),
                pattern = state.datePattern
            )
            to?.let {
                DateField(
                    label = stringResource(R.string.date_to),
                    millis = it,
                    onPick = viewModel::setTo,
                    modifier = Modifier.weight(1f),
                    pattern = state.datePattern
                )
            } ?: DateField(
                label = stringResource(R.string.date_to),
                millis = System.currentTimeMillis(),
                onPick = viewModel::setTo,
                modifier = Modifier.weight(1f),
                pattern = state.datePattern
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
            LedgerViewModel.filterRows(state.rows, query, from, to)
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
                                        ?: row.transaction.type.label(),
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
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
                                ) + com.bahikhata.app.core.designsystem.byLine(row.transaction.createdBy),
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
                                val tx = row.transaction
                                when {
                                    tx.isReversed -> Text(
                                        stringResource(R.string.reversed),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    tx.type == TransactionType.REVERSAL -> Text(
                                        stringResource(R.string.reversal_entry),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    tx.isInvoiceLinked -> Text(
                                        stringResource(R.string.invoice_entry),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    tx.type == TransactionType.OPENING_BALANCE -> Unit
                                    else -> Row {
                                        if (user.can(Permission.EDIT_TXN)) {
                                            TextButton(
                                                onClick = { onEditTransaction(tx.id) }
                                            ) { Text(stringResource(R.string.edit)) }
                                        }
                                        if (user.can(Permission.REVERSE_TXN)) {
                                            TextButton(
                                                onClick = { reverseTarget = tx.id }
                                            ) { Text(stringResource(R.string.reverse)) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
