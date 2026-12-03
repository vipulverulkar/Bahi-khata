package com.bahikhata.app.feature.invoices

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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
import com.bahikhata.app.domain.model.InvoiceStatus
import com.bahikhata.app.domain.model.Permission
import com.bahikhata.app.domain.model.can

@Composable
fun InvoicesScreen(
    viewModel: InvoicesViewModel = hiltViewModel(),
    onOpenInvoice: (Long) -> Unit,
    onNewInvoice: () -> Unit
) {
    val list by viewModel.list.collectAsState()
    val user by viewModel.session.active.collectAsState()
    Scaffold(
        floatingActionButton = {
            if (user.can(Permission.CREATE_INVOICE)) {
                FloatingActionButton(
                    onClick = onNewInvoice,
                    modifier = Modifier.testTag("invoice_fab")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.invoices),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            if (list.isEmpty()) {
                EmptyState()
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list, key = { it.id }) { invoice ->
                        Card(
                            modifier = Modifier.fillMaxWidth()
                                .clickable { onOpenInvoice(invoice.id) }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        invoice.invoiceNumber,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        buildString {
                                            append(invoice.accountName ?: "")
                                            if (!invoice.accountName.isNullOrEmpty()) append(" • ")
                                            append(DateUtils.formatDay(invoice.issueDate))
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        buildString {
                                            if (invoice.kind == com.bahikhata.app.domain.model.InvoiceKind.CREDIT_NOTE) {
                                                append(stringResource(R.string.txn_credit_note))
                                                append(" · ")
                                            } else if (invoice.kind == com.bahikhata.app.domain.model.InvoiceKind.KACHA_BILL) {
                                                append(stringResource(R.string.bill_type_kacha))
                                                append(" · ")
                                            }
                                            append(statusLabel(invoice.status))
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = statusColor(invoice.status)
                                    )
                                }
                                // Credit notes take money off, so show them as negative.
                                AmountText(
                                    paise = if (invoice.kind == com.bahikhata.app.domain.model.InvoiceKind.CREDIT_NOTE)
                                        -invoice.grandTotalMinor else invoice.grandTotalMinor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun statusLabel(status: InvoiceStatus): String = stringResource(
    when (status) {
        InvoiceStatus.DRAFT -> R.string.status_draft
        InvoiceStatus.ISSUED -> R.string.status_issued
        InvoiceStatus.PAID -> R.string.status_paid
        InvoiceStatus.CANCELLED -> R.string.status_cancelled
    }
)

@Composable
fun statusColor(status: InvoiceStatus): androidx.compose.ui.graphics.Color {
    return when (status) {
        InvoiceStatus.PAID -> com.bahikhata.app.core.designsystem.BahiEmerald
        InvoiceStatus.CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant
        InvoiceStatus.DRAFT -> com.bahikhata.app.core.designsystem.BahiWarning
        InvoiceStatus.ISSUED -> MaterialTheme.colorScheme.primary
    }
}

@Composable
fun InvoiceTotalsBlock(
    subtotal: Long,
    cgst: Long,
    sgst: Long,
    igst: Long,
    roundOff: Long,
    grand: Long,
    currencyCode: String,
    interState: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TotalRow(stringResource(R.string.subtotal), subtotal, currencyCode)
        if (interState) {
            TotalRow("IGST", igst, currencyCode)
        } else {
            TotalRow("CGST", cgst, currencyCode)
            TotalRow("SGST", sgst, currencyCode)
        }
        if (roundOff != 0L) {
            TotalRow(stringResource(R.string.round_off), roundOff, currencyCode)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                stringResource(R.string.grand_total),
                fontWeight = FontWeight.Bold
            )
            AmountText(paise = grand, currencyCode = currencyCode)
        }
    }
}

@Composable
private fun TotalRow(label: String, paise: Long, currencyCode: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            CurrencyFormatter.format(paise, currencyCode),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}
