package com.bahikhata.app.feature.invoices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.bahikhata.app.R
import com.bahikhata.app.core.designsystem.AmountText
import com.bahikhata.app.core.designsystem.EmptyState
import com.bahikhata.app.core.designsystem.ErrorState
import com.bahikhata.app.core.designsystem.LoadingState
import com.bahikhata.app.core.util.CurrencyFormatter
import com.bahikhata.app.core.util.DateUtils
import com.bahikhata.app.domain.accounting.GstEngine
import com.bahikhata.app.domain.model.InvoiceStatus
import com.bahikhata.app.domain.model.Permission
import com.bahikhata.app.domain.model.can
import java.io.File
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.bahikhata.app.domain.model.InvoiceKind

@Composable
fun InvoiceDetailScreen(
    viewModel: InvoiceDetailViewModel = hiltViewModel(),
    onEdit: (Long) -> Unit = {},
    onCreditNote: (Long) -> Unit = {},
    onOpenInvoice: (Long) -> Unit = {},
    onSharePdf: (File) -> Unit
) {
    var confirmCancel by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val state by viewModel.state.collectAsState()
    val user by viewModel.session.active.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(state.sharedFile) {
        val file = state.sharedFile ?: return@LaunchedEffect
        onSharePdf(file)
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
    val invoice = state.invoice ?: return
    val isCreditNote = invoice.kind == InvoiceKind.CREDIT_NOTE
    val isKacha = invoice.kind == InvoiceKind.KACHA_BILL
    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = {
                Text(stringResource(if (isCreditNote) R.string.cancel_credit_note else R.string.cancel_invoice))
            },
            text = { Text(stringResource(R.string.cancel_invoice_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmCancel = false
                    viewModel.setStatus(InvoiceStatus.CANCELLED)
                }) { Text(stringResource(if (isCreditNote) R.string.cancel_credit_note else R.string.cancel_invoice)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmCancel = false }) { Text(stringResource(R.string.keep)) }
            }
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (isCreditNote) {
            Text(
                stringResource(R.string.txn_credit_note),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (isKacha) {
            Text(
                stringResource(R.string.bill_type_kacha),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                stringResource(R.string.kacha_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            invoice.invoiceNumber,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        if (isCreditNote && invoice.originalInvoiceId != null) {
            TextButton(onClick = { onOpenInvoice(invoice.originalInvoiceId) }) {
                Text(stringResource(R.string.against_invoice, invoice.originalInvoiceNumber.orEmpty()))
            }
        }
        invoice.accountName?.let {
            Text("${stringResource(R.string.bill_to)}: $it")
        }
        Text(
            "${DateUtils.formatDay(invoice.issueDate)}" +
                (invoice.dueDate?.let { " → ${DateUtils.formatDay(it)}" } ?: ""),
            style = MaterialTheme.typography.bodyMedium
        )
        invoice.placeOfSupply?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        Text(
            statusLabel(invoice.status),
            color = statusColor(invoice.status),
            fontWeight = FontWeight.SemiBold
        )
        invoice.items.forEach { item ->
            val line = GstEngine.computeLine(item, invoice.isInterState)
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(item.description, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Qty ${item.quantityMilli / 1000.0} × " +
                            CurrencyFormatter.format(item.rateMinor, state.currencyCode),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            if (isKacha) stringResource(R.string.no_gst)
                            else "GST ${GstEngine.slabLabel(item.gstRateBps)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        AmountText(
                            paise = line.lineTotalMinor,
                            currencyCode = state.currencyCode
                        )
                    }
                }
            }
        }
        if (invoice.items.isEmpty()) {
            EmptyState()
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                InvoiceTotalsBlock(
                    subtotal = invoice.totals.subtotalMinor,
                    cgst = invoice.totals.cgstMinor,
                    sgst = invoice.totals.sgstMinor,
                    igst = invoice.totals.igstMinor,
                    roundOff = invoice.totals.roundOffMinor,
                    grand = invoice.totals.grandTotalMinor,
                    currencyCode = state.currencyCode,
                    interState = invoice.isInterState
                )
            }
        }
        invoice.notes?.let { Text(it) }
        if (state.creditNotes.isNotEmpty()) {
            Text(
                stringResource(R.string.credit_notes),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            state.creditNotes.forEach { cn ->
                Card(modifier = Modifier.fillMaxWidth().clickable { onOpenInvoice(cn.id) }) {
                    Row(
                        Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(cn.invoiceNumber, fontWeight = FontWeight.SemiBold)
                            Text(
                                DateUtils.formatDay(cn.issueDate) + " · " + statusLabel(cn.status),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        AmountText(paise = -cn.grandTotalMinor, currencyCode = state.currencyCode)
                    }
                }
            }
        }
        val activeCredits = state.creditNotes.any { it.status != InvoiceStatus.CANCELLED }
        if (!isCreditNote && user.can(Permission.CREATE_INVOICE)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (invoice.status == InvoiceStatus.ISSUED && !activeCredits) {
                    OutlinedButton(
                        onClick = { onEdit(invoice.id) },
                        modifier = Modifier.weight(1f)
                    ) { Text(stringResource(R.string.edit)) }
                }
                if ((invoice.status == InvoiceStatus.ISSUED || invoice.status == InvoiceStatus.PAID) &&
                    invoice.totals.grandTotalMinor > invoice.creditedMinor
                ) {
                    OutlinedButton(
                        onClick = { onCreditNote(invoice.id) },
                        modifier = Modifier.weight(1f)
                    ) { Text(stringResource(R.string.new_credit_note)) }
                }
            }
        }
        Button(
            onClick = { viewModel.sharePdf(context) },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.download_pdf)) }
        state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (user.can(Permission.MANAGE_INVOICE_STATUS) &&
            (invoice.status == InvoiceStatus.ISSUED ||
                (!isCreditNote && invoice.status == InvoiceStatus.PAID))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (invoice.status == InvoiceStatus.ISSUED && !isCreditNote) {
                    OutlinedButton(
                        onClick = { viewModel.setStatus(InvoiceStatus.PAID) },
                        modifier = Modifier.weight(1f)
                    ) { Text(stringResource(R.string.mark_paid)) }
                }
                // Cancelling reverses the linked khata entries (charge and,
                // if recorded, the payment).
                OutlinedButton(
                    onClick = { confirmCancel = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(if (isCreditNote) R.string.cancel_credit_note else R.string.cancel_invoice))
                }
            }
        }
    }
}
