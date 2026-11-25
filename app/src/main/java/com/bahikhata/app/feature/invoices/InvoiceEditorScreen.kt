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

data class ItemDraft(
    var description: String = "",
    var quantity: String = "1",
    var rate: String = "",
    var hsn: String = "",
    var gstBps: Int = 1800
)

private fun ItemDraft.toDomain(): InvoiceItem? {
    if (description.isBlank()) return null
    val qty = GstEngine.parseQuantity(quantity) ?: return null
    val rate = Money.parseInput(rate) ?: return null
    return InvoiceItem(
        description = description.trim(),
        hsnCode = hsn.trim().ifBlank { null },
        quantityMilli = qty,
        rateMinor = rate.paise,
        gstRateBps = gstBps
    )
}

@Composable
fun InvoiceEditorScreen(
    viewModel: InvoiceEditorViewModel = hiltViewModel(),
    onSaved: (Long) -> Unit
) {
    val options by viewModel.accountOptions.collectAsState()
    val savedId by viewModel.savedId.collectAsState()
    val error by viewModel.error.collectAsState()
    val invalidMessage = stringResource(R.string.error_invalid_item)

    var account by remember { mutableStateOf<com.bahikhata.app.domain.model.Account?>(null) }
    var issueDate by remember { mutableStateOf(System.currentTimeMillis()) }
    var hasDueDate by remember { mutableStateOf(false) }
    var dueDate by remember { mutableStateOf(System.currentTimeMillis()) }
    var placeOfSupply by remember { mutableStateOf("") }
    var interState by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }
    val items = remember { mutableStateListOf(ItemDraft()) }

    LaunchedEffect(options) {
        if (account == null && options.isNotEmpty()) {
            account = viewModel.preselectedAccount(options)
        }
    }
    LaunchedEffect(savedId) {
        savedId?.let { onSaved(it) }
    }

    val preview = remember(items.toList(), interState) {
        val parsed = items.mapNotNull { it.toDomain() }
        if (parsed.isEmpty()) null
        else runCatching { GstEngine.compute(parsed, interState) }.getOrNull()
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.new_invoice),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        val walkInLabel = stringResource(R.string.walk_in)
        DropDownField(
            value = account?.name ?: walkInLabel,
            label = stringResource(R.string.bill_to),
            options = listOf<com.bahikhata.app.domain.model.Account?>(null) + options,
            optionLabel = { it?.name ?: walkInLabel },
            onSelect = { account = it },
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
            DateField(
                label = stringResource(R.string.due_date),
                millis = dueDate,
                onPick = { dueDate = it; hasDueDate = true },
                modifier = Modifier.weight(1f)
            )
        }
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
        Text(
            text = stringResource(R.string.items),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        items.forEachIndexed { index, draft ->
            ItemEditor(
                draft = draft,
                onRemove = { if (items.size > 1) items.removeAt(index) }
            )
        }
        OutlinedButton(onClick = { items.add(ItemDraft()) }) {
            Text(stringResource(R.string.add_item))
        }
        preview?.let { (lines, totals) ->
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
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text(stringResource(R.string.notes)) },
            modifier = Modifier.fillMaxWidth()
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = {
                val parsed = items.mapNotNull { it.toDomain() }
                if (parsed.size != items.size) {
                    viewModel.save(
                        account?.id, issueDate,
                        if (hasDueDate) dueDate else null,
                        placeOfSupply, interState, notes,
                        emptyList(), invalidMessage
                    )
                } else {
                    viewModel.save(
                        account?.id, issueDate,
                        if (hasDueDate) dueDate else null,
                        placeOfSupply, interState, notes,
                        parsed, invalidMessage
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.save)) }
    }
}

@Composable
private fun ItemEditor(draft: ItemDraft, onRemove: () -> Unit) {
    var description by remember(draft) { mutableStateOf(draft.description) }
    var quantity by remember(draft) { mutableStateOf(draft.quantity) }
    var rate by remember(draft) { mutableStateOf(draft.rate) }
    var hsn by remember(draft) { mutableStateOf(draft.hsn) }
    var gstBps by remember(draft) { mutableStateOf(draft.gstBps) }

    fun sync() {
        draft.description = description
        draft.quantity = quantity
        draft.rate = rate
        draft.hsn = hsn
        draft.gstBps = gstBps
    }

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
            OutlinedTextField(
                value = description,
                onValueChange = { description = it; sync() },
                label = { Text(stringResource(R.string.description)) },
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = quantity,
                    onValueChange = { quantity = it; sync() },
                    label = { Text(stringResource(R.string.quantity)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = rate,
                    onValueChange = { rate = it; sync() },
                    label = { Text(stringResource(R.string.rate)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = hsn,
                    onValueChange = { hsn = it; sync() },
                    label = { Text(stringResource(R.string.hsn)) },
                    modifier = Modifier.weight(1f)
                )
                DropDownField(
                    value = GstEngine.slabLabel(gstBps),
                    label = stringResource(R.string.gst_rate),
                    options = GstEngine.STANDARD_SLABS_BPS,
                    optionLabel = GstEngine::slabLabel,
                    onSelect = { gstBps = it; sync() },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
