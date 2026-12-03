package com.bahikhata.app.feature.reports

import com.bahikhata.app.core.designsystem.label
import com.bahikhata.app.core.designsystem.labelRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.bahikhata.app.R
import com.bahikhata.app.core.designsystem.AmountText
import com.bahikhata.app.core.designsystem.BahiEmerald
import com.bahikhata.app.core.designsystem.BahiError
import com.bahikhata.app.core.designsystem.DateField
import com.bahikhata.app.core.designsystem.DropDownField
import com.bahikhata.app.core.designsystem.EmptyState
import com.bahikhata.app.core.designsystem.LoadingState
import com.bahikhata.app.core.util.DateUtils
import com.bahikhata.app.domain.model.PaymentMode
import com.bahikhata.app.domain.model.ReportBucket
import com.bahikhata.app.domain.model.TransactionType
import kotlinx.coroutines.launch
import androidx.compose.foundation.horizontalScroll

@Composable
fun ReportsScreen(
    viewModel: ReportsViewModel = hiltViewModel(),
    /** Created on first use of a non-summary tab when not supplied. */
    advanced: AdvancedReportsViewModel? = null
) {
    var selected by androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableStateOf(ReportKind.SUMMARY)
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp)
            .verticalScroll(rememberScrollState())
            .testTag("reports_screen"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.reports),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReportKind.values().forEach { k ->
                androidx.compose.material3.FilterChip(
                    selected = k == selected,
                    onClick = { selected = k },
                    label = { Text(stringResource(k.titleRes())) },
                    modifier = Modifier.testTag("report_kind_${k.name}")
                )
            }
        }
        if (selected == ReportKind.SUMMARY) {
            SummaryReport(viewModel)
        } else {
            val vm = advanced ?: hiltViewModel<AdvancedReportsViewModel>()
            LaunchedEffect(selected) { vm.setKind(selected) }
            AdvancedReport(vm)
        }
    }
}

private fun ReportKind.titleRes(): Int = when (this) {
    ReportKind.SUMMARY -> R.string.report_summary
    ReportKind.PROFIT_LOSS -> R.string.report_pl
    ReportKind.AGEING -> R.string.report_ageing
    ReportKind.GST -> R.string.report_gst
    ReportKind.DAY_BOOK -> R.string.report_day_book
    ReportKind.CASH_BOOK -> R.string.report_cash_book
    ReportKind.STOCK -> R.string.report_stock
}

@Composable
private fun SummaryReport(viewModel: ReportsViewModel) {
    val state by viewModel.state.collectAsState()
    val from by viewModel.from.collectAsState()
    val to by viewModel.to.collectAsState()
    val accountId by viewModel.accountId.collectAsState()
    val type by viewModel.type.collectAsState()
    val paymentMode by viewModel.paymentMode.collectAsState()
    val accountOptions by viewModel.accountOptions.collectAsState()

    if (state.isLoading) {
        LoadingState()
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DateField(
                label = stringResource(R.string.date_from),
                millis = from,
                onPick = viewModel::setFrom,
                modifier = Modifier.weight(1f),
                pattern = state.datePattern
            )
            DateField(
                label = stringResource(R.string.date_to),
                millis = to,
                onPick = viewModel::setTo,
                modifier = Modifier.weight(1f),
                pattern = state.datePattern
            )
        }
        val allLabel = stringResource(R.string.all)
        val ctx = androidx.compose.ui.platform.LocalContext.current
        DropDownField(
            value = accountOptions.firstOrNull { it.id == accountId }?.name ?: allLabel,
            label = stringResource(R.string.accounts),
            options = listOf<com.bahikhata.app.domain.model.Account?>(null) + accountOptions,
            optionLabel = { it?.name ?: allLabel },
            onSelect = { viewModel.setAccount(it?.id) },
            modifier = Modifier.fillMaxWidth()
        )
        DropDownField(
            value = type?.label() ?: allLabel,
            label = stringResource(R.string.transaction_type),
            options = listOf(null, TransactionType.RECEIVED, TransactionType.PAID),
            optionLabel = { it?.let { t -> ctx.getString(t.labelRes()) } ?: allLabel },
            onSelect = viewModel::setType,
            modifier = Modifier.fillMaxWidth()
        )
        DropDownField(
            value = paymentMode?.label() ?: allLabel,
            label = stringResource(R.string.payment_mode),
            options = listOf(null) + PaymentMode.values().toList(),
            optionLabel = { it?.let { m -> ctx.getString(m.labelRes()) } ?: allLabel },
            onSelect = viewModel::setPaymentMode,
            modifier = Modifier.fillMaxWidth()
        )
        if (state.buckets.any { !it.received.isZero() || !it.paid.isZero() }) {
            BucketChart(buckets = state.buckets)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(stringResource(R.string.money_received))
                AmountText(paise = state.totalReceived.paise, currencyCode = state.currencyCode)
            }
            Column {
                Text(stringResource(R.string.money_paid))
                AmountText(paise = -state.totalPaid.paise, currencyCode = state.currencyCode)
            }
            Column {
                Text(stringResource(R.string.net_balance))
                AmountText(paise = state.net.paise, currencyCode = state.currencyCode)
            }
        }
        Text("${stringResource(R.string.transaction_count)}: ${state.count}")
        val context = androidx.compose.ui.platform.LocalContext.current
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        fun table(): com.bahikhata.app.core.util.ReportTable {
            fun m(v: Long) = com.bahikhata.app.core.util.CurrencyFormatter.format(v, state.currencyCode)
            fun d(v: Long) = DateUtils.formatDay(v, pattern = state.datePattern)
            val names = accountOptions.associate { it.id to it.name }
            return com.bahikhata.app.core.util.ReportTable(
                title = context.getString(R.string.report_summary),
                subtitle = "${d(from)} – ${d(to)}",
                summary = listOf(
                    context.getString(R.string.money_received) to m(state.totalReceived.paise),
                    context.getString(R.string.money_paid) to m(state.totalPaid.paise),
                    context.getString(R.string.net_balance) to m(state.net.paise),
                    context.getString(R.string.transaction_count) to state.count.toString()
                ),
                headers = listOf(
                    context.getString(R.string.account_name), context.getString(R.string.date),
                    context.getString(R.string.entry_type), context.getString(R.string.payment_mode),
                    context.getString(R.string.amount)
                ),
                rows = state.transactions.map { tx ->
                    listOf(
                        (names[tx.accountId] ?: "") + (tx.description?.let { " · $it" } ?: ""),
                        d(tx.transactionDate),
                        context.getString(tx.type.labelRes()),
                        context.getString(tx.paymentMode.labelRes()),
                        m(tx.amount.paise)
                    )
                }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    scope.launch {
                        val file = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            com.bahikhata.app.core.util.ReportExport.pdf(context, "", table())
                        }
                        runCatching { com.bahikhata.app.core.util.ShareHelper.shareFile(context, file, "application/pdf") }
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.export_pdf)) }
            androidx.compose.material3.OutlinedButton(
                onClick = {
                    scope.launch {
                        val file = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            com.bahikhata.app.core.util.ReportExport.csv(context, table())
                        }
                        runCatching { com.bahikhata.app.core.util.ShareHelper.shareFile(context, file, "text/csv") }
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.export_excel)) }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(onClick = { viewModel.load() }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.retry))
            }
            Button(onClick = { viewModel.applyFinancialYear() }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.this_financial_year))
            }
        }
        if (state.transactions.isEmpty()) {
            EmptyState()
        } else {
            // Fixed-height inner list inside the scrollable column.
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(320.dp)
                    .testTag("reports_list"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.transactions, key = { it.id }) { tx ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(tx.description ?: tx.type.label())
                                Text(
                                    DateUtils.formatDay(tx.transactionDate, pattern = state.datePattern),
                                    style = MaterialTheme.typography.bodySmall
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
        }
    }
}

/** Grouped received-vs-paid bars drawn with Canvas (no chart dependency). */
@Composable
private fun BucketChart(buckets: List<ReportBucket>) {
    val max = buckets
        .maxOf { maxOf(it.received.paise, it.paid.paise) }
        .coerceAtLeast(1L)
        .toFloat()
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendDot(BahiEmerald, stringResource(R.string.money_received))
                LegendDot(BahiError, stringResource(R.string.money_paid))
            }
            Canvas(modifier = Modifier.fillMaxWidth().height(160.dp)) {
                val slot = size.width / buckets.size
                val barWidth = (slot * 0.28f).coerceAtLeast(4f)
                // Baseline.
                drawLine(
                    color = androidx.compose.ui.graphics.Color.Gray,
                    start = Offset(0f, size.height - 1f),
                    end = Offset(size.width, size.height - 1f)
                )
                buckets.forEachIndexed { index, bucket ->
                    val center = slot * index + slot / 2f
                    val receivedH = (bucket.received.paise.toFloat() / max) * size.height
                    val paidH = (bucket.paid.paise.toFloat() / max) * size.height
                    if (receivedH > 0) {
                        drawRoundRect(
                            color = BahiEmerald,
                            topLeft = Offset(center - barWidth - 2f, size.height - receivedH),
                            size = Size(barWidth, receivedH),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }
                    if (paidH > 0) {
                        drawRoundRect(
                            color = BahiError,
                            topLeft = Offset(center + 2f, size.height - paidH),
                            size = Size(barWidth, paidH),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                buckets.forEach { bucket ->
                    Text(
                        text = bucket.label,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        fontSize = 10.sp,
                        maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(10.dp).background(color))
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}
