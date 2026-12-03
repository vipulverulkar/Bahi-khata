package com.bahikhata.app.feature.invoices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.bahikhata.app.R
import com.bahikhata.app.core.designsystem.DateField
import com.bahikhata.app.core.designsystem.DropDownField
import com.bahikhata.app.core.util.Money
import com.bahikhata.app.domain.accounting.GstEngine
import com.bahikhata.app.domain.model.InvoiceItem
import com.bahikhata.app.domain.model.StockItem
import com.bahikhata.app.core.util.toRupees
import androidx.compose.ui.platform.testTag

/** One editable line. Immutable so the totals preview recomputes on every change. */
data class ItemDraft(
    val key: Long = System.nanoTime(),
    val description: String = "",
    val quantity: String = "1",
    val rate: String = "",
    val hsn: String = "",
    val gstBps: Int = 1800,
    val stockItemId: Long? = null
)

private fun ItemDraft.toDomain(): InvoiceItem? {
    if (description.isBlank()) return null
    val qty = GstEngine.parseQuantity(quantity) ?: return null
    // A free line ("0") is allowed; anything else must parse to a positive amount.
    val parsedRate = if (rate.trim() == "0") Money.ZERO else Money.parseInput(rate) ?: return null
    return InvoiceItem(
        description = description.trim(),
        hsnCode = hsn.trim().ifBlank { null },
        quantityMilli = qty,
        rateMinor = parsedRate.paise,
        gstRateBps = gstBps,
        stockItemId = stockItemId
    )
}

private fun InvoiceItem.toDraft() = ItemDraft(
    description = description,
    quantity = java.math.BigDecimal(quantityMilli).movePointLeft(3).stripTrailingZeros().toPlainString(),
    rate = Money(rateMinor).toRupees().toPlainString(),
    hsn = hsnCode.orEmpty(),
    gstBps = gstRateBps,
    stockItemId = stockItemId
)

@Composable
fun InvoiceEditorScreen(
    viewModel: InvoiceEditorViewModel = hiltViewModel(),
    onSaved: (Long) -> Unit
) {
    val options by viewModel.accountOptions.collectAsState()
    val stockOptions by viewModel.stockOptions.collectAsState()
    val source by viewModel.source.collectAsState()
    val savedId by viewModel.savedId.collectAsState()
    val error by viewModel.error.collectAsState()
    val saving by viewModel.saving.collectAsState()
    val invalidMessage = stringResource(R.string.error_invalid_item)
    val mode = viewModel.mode

    var account by remember { mutableStateOf<com.bahikhata.app.domain.model.Account?>(null) }
    var issueDate by remember { mutableStateOf(System.currentTimeMillis()) }
    var hasDueDate by remember { mutableStateOf(false) }
    var dueDate by remember { mutableStateOf(System.currentTimeMillis()) }
    var placeOfSupply by remember { mutableStateOf("") }
    var interState by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }
    val items = remember { mutableStateListOf(ItemDraft()) }
    var prefilled by remember { mutableStateOf(false) }

    LaunchedEffect(options, source) {
        if (account == null && options.isNotEmpty()) {
            account = viewModel.preselectedAccount(options)
        }
    }
    // Edit: load the invoice as it is. Credit note: start from the invoice's
    // lines so the user only lowers quantities or removes lines.
    LaunchedEffect(source) {
        val invoice = source ?: return@LaunchedEffect
        if (prefilled) return@LaunchedEffect
        prefilled = true
        items.clear()
        items.addAll(invoice.items.map { it.toDraft() })
        if (items.isEmpty()) items.add(ItemDraft())
        interState = invoice.isInterState
        placeOfSupply = invoice.placeOfSupply.orEmpty()
        if (mode == EditorMode.EDIT) {
            issueDate = invoice.issueDate
            invoice.dueDate?.let { dueDate = it; hasDueDate = true }
            notes = invoice.notes.orEmpty()
        }
    }
    LaunchedEffect(savedId) {
        savedId?.let { onSaved(it) }
    }

    val sourceKind = source?.kind
    var isKachaNew by remember { mutableStateOf(false) }
    // New bills choose pakka/kacha; edits and credit notes follow the source.
    val isKacha: Boolean = when (mode) {
        EditorMode.NEW -> isKachaNew
        else -> sourceKind == com.bahikhata.app.domain.model.InvoiceKind.KACHA_BILL
    }
    val preview = remember(items.toList(), interState, isKacha) {
        val parsed = items.mapNotNull { it.toDomain() }
            .map { if (isKacha) it.copy(gstRateBps = 0) else it }
        if (parsed.isEmpty()) null
        else runCatching { GstEngine.compute(parsed, interState && !isKacha) }.getOrNull()
    }
    val locked = mode != EditorMode.NEW
    val isCredit = mode == EditorMode.CREDIT_NOTE

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = when (mode) {
                EditorMode.NEW -> stringResource(R.string.new_invoice)
                EditorMode.EDIT -> stringResource(R.string.edit_invoice_title, source?.invoiceNumber.orEmpty())
                EditorMode.CREDIT_NOTE -> stringResource(R.string.credit_note_for, source?.invoiceNumber.orEmpty())
            },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        if (isCredit) {
            Text(
                stringResource(R.string.credit_note_help),
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (mode == EditorMode.NEW) {
            val pakkaLabel = stringResource(R.string.bill_type_pakka)
            val kachaLabel = stringResource(R.string.bill_type_kacha)
            DropDownField(
                value = if (isKacha) kachaLabel else pakkaLabel,
                label = stringResource(R.string.bill_type),
                options = listOf(false, true),
                optionLabel = { kacha -> if (kacha) kachaLabel else pakkaLabel },
                onSelect = { isKachaNew = it },
                modifier = Modifier.fillMaxWidth().testTag("bill_type")
            )
            if (isKacha) {
                Text(
                    stringResource(R.string.kacha_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else if (isKacha) {
            Text(
                stringResource(R.string.bill_type_kacha),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        val walkInLabel = stringResource(R.string.walk_in)
        DropDownField(
            value = account?.name ?: source?.accountName ?: walkInLabel,
            label = stringResource(R.string.bill_to),
            options = listOf<com.bahikhata.app.domain.model.Account?>(null) + options,
            optionLabel = { it?.name ?: walkInLabel },
            onSelect = { account = it },
            enabled = !locked,
            // The customer is fixed once the invoice is in their khata.
            supportingText = if (locked) stringResource(R.string.bill_to_locked) else null,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DateField(
                label = stringResource(R.string.issue_date),
                millis = issueDate,
                onPick = { issueDate = it },
                modifier = Modifier.weight(1f)
            )
            if (!isCredit) {
                DateField(
                    label = stringResource(R.string.due_date),
                    millis = dueDate,
                    onPick = { dueDate = it; hasDueDate = true },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        if (!isCredit && !isKacha) {
            OutlinedTextField(
                value = placeOfSupply,
                onValueChange = { placeOfSupply = it },
                label = { Text(stringResource(R.string.place_of_supply)) },
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.inter_state), modifier = Modifier.weight(1f))
                Switch(checked = interState, onCheckedChange = { interState = it })
            }
        }
        Text(
            text = stringResource(R.string.items),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        items.forEachIndexed { index, draft ->
            androidx.compose.runtime.key(draft.key) {
                ItemEditor(
                    draft = draft,
                    stockOptions = stockOptions,
                    hideGst = isKacha,
                    onChange = { items[index] = it },
                    onRemove = { if (items.size > 1) items.removeAt(index) }
                )
            }
        }
        OutlinedButton(onClick = { items.add(ItemDraft()) }) {
            Text(stringResource(R.string.add_item))
        }
        preview?.let { (_, totals) ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    InvoiceTotalsBlock(
                        subtotal = totals.subtotalMinor,
                        cgst = totals.cgstMinor,
                        sgst = totals.sgstMinor,
                        igst = totals.igstMinor,
                        roundOff = totals.roundOffMinor,
                        grand = totals.grandTotalMinor,
                        currencyCode = "INR",
                        interState = interState
                    )
                }
            }
        }
        if (isCredit) {
            source?.let { invoice ->
                Text(
                    stringResource(
                        R.string.credit_left,
                        com.bahikhata.app.core.util.CurrencyFormatter.format(
                            invoice.totals.grandTotalMinor - invoice.creditedMinor
                        )
                    ),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text(stringResource(R.string.notes)) },
            modifier = Modifier.fillMaxWidth()
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            enabled = !saving && (!locked || source != null),
            onClick = {
                val parsed = items.mapNotNull { it.toDomain() }
                    .map { if (isKacha) it.copy(gstRateBps = 0) else it }
                viewModel.save(
                    account?.id, issueDate,
                    if (hasDueDate) dueDate else null,
                    placeOfSupply, interState, notes,
                    if (parsed.size != items.size) emptyList() else parsed,
                    invalidMessage,
                    if (isKacha) com.bahikhata.app.domain.model.InvoiceKind.KACHA_BILL
                    else com.bahikhata.app.domain.model.InvoiceKind.INVOICE
                )
            },
            modifier = Modifier.fillMaxWidth().testTag("invoice_save")
        ) {
            Text(
                stringResource(
                    if (isCredit) R.string.issue_credit_note else R.string.save
                )
            )
        }
    }
}

@Composable
private fun ItemEditor(
    draft: ItemDraft,
    stockOptions: List<StockItem>,
    hideGst: Boolean = false,
    onChange: (ItemDraft) -> Unit,
    onRemove: () -> Unit
) {
    val linked = stockOptions.firstOrNull { it.id == draft.stockItemId }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.item_number),
                    style = MaterialTheme.typography.labelLarge
                )
                IconButton(onClick = onRemove) {
                    Icon(Icons.Filled.Delete, contentDescription = null)
                }
            }
            if (stockOptions.isNotEmpty() || draft.stockItemId != null) {
                val noneLabel = stringResource(R.string.not_from_stock)
                DropDownField(
                    value = linked?.name ?: noneLabel,
                    label = stringResource(R.string.from_stock),
                    options = listOf<StockItem?>(null) + stockOptions,
                    optionLabel = { it?.name ?: noneLabel },
                    onSelect = { item ->
                        onChange(
                            if (item == null) draft.copy(stockItemId = null)
                            else draft.copy(
                                stockItemId = item.id,
                                description = item.name,
                                rate = if (item.saleRateMinor > 0)
                                    Money(item.saleRateMinor).toRupees().toPlainString()
                                else draft.rate
                            )
                        )
                    },
                    supportingText = linked?.let {
                        stringResource(
                            R.string.in_stock_value,
                            java.math.BigDecimal(it.quantityMilli).movePointLeft(3)
                                .stripTrailingZeros().toPlainString() + " " + it.unit
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            OutlinedTextField(
                value = draft.description,
                onValueChange = { onChange(draft.copy(description = it)) },
                label = { Text(stringResource(R.string.description)) },
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draft.quantity,
                    onValueChange = { onChange(draft.copy(quantity = it)) },
                    label = { Text(stringResource(R.string.quantity)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = draft.rate,
                    onValueChange = { onChange(draft.copy(rate = it)) },
                    label = { Text(stringResource(R.string.rate)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }
            if (!hideGst) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draft.hsn,
                        onValueChange = { onChange(draft.copy(hsn = it)) },
                        label = { Text(stringResource(R.string.hsn)) },
                        modifier = Modifier.weight(1f)
                    )
                    DropDownField(
                        value = GstEngine.slabLabel(draft.gstBps),
                        label = stringResource(R.string.gst_rate),
                        options = GstEngine.STANDARD_SLABS_BPS,
                        optionLabel = GstEngine::slabLabel,
                        onSelect = { onChange(draft.copy(gstBps = it)) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
