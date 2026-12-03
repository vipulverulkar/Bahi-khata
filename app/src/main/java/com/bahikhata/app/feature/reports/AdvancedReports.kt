package com.bahikhata.app.feature.reports

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bahikhata.app.R
import com.bahikhata.app.core.designsystem.DateField
import com.bahikhata.app.core.designsystem.EmptyState
import com.bahikhata.app.core.designsystem.labelRes
import com.bahikhata.app.core.util.CurrencyFormatter
import com.bahikhata.app.core.util.DateUtils
import com.bahikhata.app.core.util.ReportExport
import com.bahikhata.app.core.util.ReportTable
import com.bahikhata.app.core.util.ShareHelper
import com.bahikhata.app.domain.accounting.AgeingReport
import com.bahikhata.app.domain.accounting.CashBook
import com.bahikhata.app.domain.accounting.DayBook
import com.bahikhata.app.domain.accounting.GstEngine
import com.bahikhata.app.domain.accounting.GstSummary
import com.bahikhata.app.domain.accounting.ProfitLoss
import com.bahikhata.app.domain.accounting.ReportsEngine
import com.bahikhata.app.domain.accounting.StockValuation
import com.bahikhata.app.domain.model.BusinessPrefs
import com.bahikhata.app.domain.repository.AccountRepository
import com.bahikhata.app.domain.repository.BusinessRepository
import com.bahikhata.app.domain.repository.InvoiceRepository
import com.bahikhata.app.domain.repository.SettingsRepository
import com.bahikhata.app.domain.repository.StockRepository
import com.bahikhata.app.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Reports beyond the cash summary. */
enum class ReportKind(val usesRange: Boolean) {
    SUMMARY(true),
    PROFIT_LOSS(true),
    AGEING(false),
    GST(true),
    DAY_BOOK(true),
    CASH_BOOK(true),
    STOCK(false)
}

sealed interface ReportData {
    data class Pl(val value: ProfitLoss) : ReportData
    data class Ageing(val value: AgeingReport) : ReportData
    data class Gst(val value: GstSummary) : ReportData
    data class Day(val value: DayBook) : ReportData
    data class Cash(val value: CashBook) : ReportData
    data class Stock(val value: StockValuation) : ReportData
}

@HiltViewModel
class AdvancedReportsViewModel @Inject constructor(
    private val transactions: TransactionRepository,
    private val accounts: AccountRepository,
    private val invoices: InvoiceRepository,
    private val stock: StockRepository,
    private val businesses: BusinessRepository,
    private val settings: SettingsRepository
) : ViewModel() {

    private val _kind = MutableStateFlow(ReportKind.PROFIT_LOSS)
    val kind: StateFlow<ReportKind> = _kind

    // Default: this month so far.
    private val _from = MutableStateFlow(
        java.util.Calendar.getInstance().apply {
            timeInMillis = DateUtils.startOfToday()
            set(java.util.Calendar.DAY_OF_MONTH, 1)
        }.timeInMillis
    )
    val from: StateFlow<Long> = _from

    private val _to = MutableStateFlow(DateUtils.endOfDay(System.currentTimeMillis()))
    val to: StateFlow<Long> = _to

    private val _prefs = MutableStateFlow(BusinessPrefs())
    val prefs: StateFlow<BusinessPrefs> = _prefs

    private val _businessName = MutableStateFlow("")
    val businessName: StateFlow<String> = _businessName

    init {
        viewModelScope.launch {
            settings.observeActiveBusinessId().collect { id ->
                _prefs.value = id?.let { businesses.getBusinessPrefs(it) } ?: BusinessPrefs()
                _businessName.value = id?.let { businesses.getBusiness(it)?.name }.orEmpty()
            }
        }
    }

    fun setKind(kind: ReportKind) { _kind.value = kind }
    fun setFrom(millis: Long) { _from.value = DateUtils.startOfDay(millis) }
    fun setTo(millis: Long) { _to.value = DateUtils.endOfDay(millis) }

    /** Account id -> name, kept live for row labels. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val data: StateFlow<ReportData?> =
        combine(settings.observeActiveBusinessId(), _kind, _from, _to) { b, k, f, t -> listOf(b, k, f, t) }
            .flatMapLatest { (b, k, f, t) ->
                val businessId = b as Long?
                val from = f as Long
                val to = t as Long
                if (businessId == null) flowOf(null) else build(businessId, k as ReportKind, from, to)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun build(businessId: Long, kind: ReportKind, from: Long, to: Long): Flow<ReportData?> {
        val accountsFlow = accounts.observeAccounts(businessId)
        return when (kind) {
            ReportKind.SUMMARY -> flowOf(null)
            ReportKind.PROFIT_LOSS -> combine(
                invoices.observeInRange(businessId, from, to),
                transactions.observeInRange(businessId, from, to),
                accountsFlow
            ) { inv, txs, accs ->
                val types = accs.associate { it.id to it.relationshipType }
                ReportData.Pl(ReportsEngine.profitLoss(inv, txs) { types[it] })
            }
            ReportKind.AGEING -> combine(
                accountsFlow,
                transactions.observeInRange(businessId, 0L, Long.MAX_VALUE)
            ) { accs, txs ->
                ReportData.Ageing(
                    ReportsEngine.ageing(accs, txs.groupBy { it.accountId }, System.currentTimeMillis())
                )
            }
            ReportKind.GST -> invoices.observeInRange(businessId, from, to)
                .map { ReportData.Gst(ReportsEngine.gstSummary(it)) }
            ReportKind.DAY_BOOK -> combine(
                transactions.observeInRange(businessId, from, to), accountsFlow
            ) { txs, accs ->
                val names = accs.associate { it.id to it.name }
                ReportData.Day(ReportsEngine.dayBook(txs) { names[it] ?: "#$it" })
            }
            ReportKind.CASH_BOOK -> combine(
                transactions.observeInRange(businessId, 0L, to), accountsFlow
            ) { txs, accs ->
                val names = accs.associate { it.id to it.name }
                ReportData.Cash(ReportsEngine.cashBook(txs, from, to) { names[it] ?: "#$it" })
            }
            ReportKind.STOCK -> stock.observeItems(businessId)
                .map { ReportData.Stock(ReportsEngine.stockValuation(it)) }
        }
    }
}

/** Builds the shared table for a report, with localized labels. */
fun buildTable(
    context: Context,
    kind: ReportKind,
    data: ReportData,
    from: Long,
    to: Long,
    prefs: BusinessPrefs
): ReportTable {
    val c = prefs.currencyCode
    fun m(v: Long) = CurrencyFormatter.format(v, c)
    fun d(v: Long) = DateUtils.formatDay(v, pattern = prefs.dateFormat)
    fun s(id: Int) = context.getString(id)
    val period = if (kind.usesRange) "${d(from)} – ${d(to)}"
    else context.getString(R.string.as_of, d(System.currentTimeMillis()))
    return when (data) {
        is ReportData.Pl -> {
            val p = data.value
            ReportTable(
                title = s(R.string.report_pl), subtitle = period,
                summary = listOf(
                    s(R.string.pl_profit) to m(p.profitMinor)
                ),
                headers = listOf(s(R.string.item), s(R.string.amount)),
                rows = listOf(
                    listOf(s(R.string.pl_sales), m(p.salesMinor)),
                    listOf(s(R.string.pl_credit_notes), m(-p.creditNotesMinor)),
                    listOf(s(R.string.pl_net_sales), m(p.netSalesMinor)),
                    listOf(s(R.string.pl_supplier_payments), m(-p.supplierPaymentsMinor)),
                    listOf(s(R.string.pl_profit), m(p.profitMinor)),
                    listOf(s(R.string.pl_gst_collected), m(p.gstCollectedMinor))
                ),
                notes = listOf(s(R.string.pl_note))
            )
        }
        is ReportData.Ageing -> {
            val a = data.value
            val heads = listOf("0–30", "31–60", "61–90", "90+")
            ReportTable(
                title = s(R.string.report_ageing), subtitle = period,
                summary = listOf(s(R.string.total_outstanding) to m(a.totalMinor)) +
                    heads.mapIndexed { i, h -> context.getString(R.string.days_bucket, h) to m(a.bucketTotals[i]) },
                headers = listOf(s(R.string.account_name)) + heads + s(R.string.total),
                rows = a.rows.map { r -> listOf(r.name) + r.buckets.map(::m) + m(r.totalMinor) },
                footer = listOf(s(R.string.total)) + a.bucketTotals.map(::m) + m(a.totalMinor),
                notes = listOf(s(R.string.ageing_note))
            )
        }
        is ReportData.Gst -> {
            val g = data.value
            ReportTable(
                title = s(R.string.report_gst), subtitle = period,
                summary = listOf(
                    s(R.string.invoices) to g.invoiceCount.toString(),
                    s(R.string.credit_notes) to g.creditNoteCount.toString(),
                    s(R.string.gst_total_tax) to m(g.cgstMinor + g.sgstMinor + g.igstMinor)
                ),
                headers = listOf(s(R.string.gst_rate), s(R.string.taxable_value), "CGST", "SGST", "IGST"),
                rows = g.rows.map { r ->
                    listOf(GstEngine.slabLabel(r.gstRateBps), m(r.taxableMinor), m(r.cgstMinor), m(r.sgstMinor), m(r.igstMinor))
                },
                footer = listOf(s(R.string.total), m(g.taxableMinor), m(g.cgstMinor), m(g.sgstMinor), m(g.igstMinor)),
                notes = listOf(s(R.string.gst_note))
            )
        }
        is ReportData.Day -> {
            val b = data.value
            ReportTable(
                title = s(R.string.report_day_book), subtitle = period,
                summary = listOf(
                    s(R.string.money_received) to m(b.inMinor),
                    s(R.string.money_paid) to m(b.outMinor),
                    s(R.string.net_balance) to m(b.inMinor - b.outMinor)
                ),
                headers = listOf(s(R.string.account_name), s(R.string.date), s(R.string.money_in), s(R.string.money_out), s(R.string.khata_only)),
                rows = b.rows.map { r ->
                    listOf(
                        r.accountName + " · " + s(r.transaction.type.labelRes()) + " · " + s(r.transaction.paymentMode.labelRes()),
                        d(r.transaction.transactionDate),
                        if (r.inMinor != 0L) m(r.inMinor) else "",
                        if (r.outMinor != 0L) m(r.outMinor) else "",
                        if (r.otherMinor != 0L) m(r.otherMinor) else ""
                    )
                },
                footer = listOf(s(R.string.total), "", m(b.inMinor), m(b.outMinor), "")
            )
        }
        is ReportData.Cash -> {
            val b = data.value
            ReportTable(
                title = s(R.string.report_cash_book), subtitle = period,
                summary = listOf(
                    s(R.string.opening_cash) to m(b.openingMinor),
                    s(R.string.money_in) to m(b.inMinor),
                    s(R.string.money_out) to m(b.outMinor),
                    s(R.string.closing_cash) to m(b.closingMinor)
                ),
                headers = listOf(s(R.string.account_name), s(R.string.date), s(R.string.money_in), s(R.string.money_out), s(R.string.balance)),
                rows = b.rows.map { r ->
                    listOf(
                        r.accountName, d(r.transaction.transactionDate),
                        if (r.inMinor != 0L) m(r.inMinor) else "",
                        if (r.outMinor != 0L) m(r.outMinor) else "",
                        m(r.balanceMinor)
                    )
                },
                footer = listOf(s(R.string.closing_cash), "", m(b.inMinor), m(b.outMinor), m(b.closingMinor)),
                notes = listOf(s(R.string.cash_book_note))
            )
        }
        is ReportData.Stock -> {
            val v = data.value
            ReportTable(
                title = s(R.string.report_stock), subtitle = period,
                summary = listOf(s(R.string.stock_value_total) to m(v.totalMinor)),
                headers = listOf(s(R.string.item), s(R.string.quantity), s(R.string.rate), s(R.string.value)),
                rows = v.rows.map { r ->
                    listOf(
                        r.item.name,
                        java.math.BigDecimal(r.item.quantityMilli).movePointLeft(3).stripTrailingZeros()
                            .toPlainString() + " " + r.item.unit,
                        m(r.item.saleRateMinor),
                        m(r.valueMinor)
                    )
                },
                footer = listOf(s(R.string.total), "", "", m(v.totalMinor)),
                notes = listOf(s(R.string.stock_value_note))
            )
        }
    }
}

@Composable
fun AdvancedReport(viewModel: AdvancedReportsViewModel) {
    val kind by viewModel.kind.collectAsState()
    val data by viewModel.data.collectAsState()
    val from by viewModel.from.collectAsState()
    val to by viewModel.to.collectAsState()
    val prefs by viewModel.prefs.collectAsState()
    val businessName by viewModel.businessName.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (kind.usesRange) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DateField(
                    label = stringResource(R.string.date_from), millis = from,
                    onPick = viewModel::setFrom, modifier = Modifier.weight(1f),
                    pattern = prefs.dateFormat
                )
                DateField(
                    label = stringResource(R.string.date_to), millis = to,
                    onPick = viewModel::setTo, modifier = Modifier.weight(1f),
                    pattern = prefs.dateFormat
                )
            }
        }
        val current = data
        if (current == null) {
            EmptyState()
            return@Column
        }
        val table = buildTable(context, kind, current, from, to, prefs)
        Card(modifier = Modifier.fillMaxWidth().testTag("report_summary")) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(table.title, fontWeight = FontWeight.Bold)
                Text(table.subtitle, style = MaterialTheme.typography.bodySmall)
                table.summary.forEach { (k, v) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(k, modifier = Modifier.weight(1f))
                        Text(v, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    scope.launch {
                        val file = withContext(Dispatchers.IO) { ReportExport.pdf(context, businessName, table) }
                        runCatching { ShareHelper.shareFile(context, file, "application/pdf") }
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.export_pdf)) }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        val file = withContext(Dispatchers.IO) { ReportExport.csv(context, table) }
                        runCatching { ShareHelper.shareFile(context, file, "text/csv") }
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.export_excel)) }
        }
        if (table.rows.isEmpty()) {
            EmptyState()
        } else {
            // Each row as a small card: first cell as the title, the rest labelled.
            table.rows.take(300).forEach { row ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(10.dp)) {
                        Text(row.first(), fontWeight = FontWeight.SemiBold)
                        row.drop(1).forEachIndexed { i, cell ->
                            if (cell.isNotEmpty()) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(table.headers.getOrElse(i + 1) { "" }, style = MaterialTheme.typography.bodySmall)
                                    Text(cell, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
            if (table.rows.size > 300) {
                Text(
                    stringResource(R.string.rows_truncated, table.rows.size),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        table.notes.forEach {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
