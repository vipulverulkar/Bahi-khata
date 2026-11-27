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

@Composable
fun InvoiceDetailScreen(
    viewModel: InvoiceDetailViewModel = hiltViewModel(),
    onSharePdf: (File) -> Unit
) {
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

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            invoice.invoiceNumber,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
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
            invoice.status.name,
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
                            "GST ${GstEngine.slabLabel(item.gstRateBps)}",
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
        Button(
            onClick = { viewModel.sharePdf(context) },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.download_pdf)) }
        state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (user.can(Permission.MANAGE_INVOICE_STATUS) &&
            (invoice.status == InvoiceStatus.ISSUED || invoice.status == InvoiceStatus.PAID)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (invoice.status == InvoiceStatus.ISSUED) {
                    OutlinedButton(
                        onClick = { viewModel.setStatus(InvoiceStatus.PAID) },
                        modifier = Modifier.weight(1f)
                    ) { Text(stringResource(R.string.mark_paid)) }
                }
                // Cancelling reverses the linked khata entries (charge and,
                // if recorded, the payment).
                OutlinedButton(
                    onClick = { viewModel.setStatus(InvoiceStatus.CANCELLED) },
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.cancel_invoice)) }
            }
        }
    }
}
