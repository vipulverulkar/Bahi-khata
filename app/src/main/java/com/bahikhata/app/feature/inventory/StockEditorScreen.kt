package com.bahikhata.app.feature.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.bahikhata.app.R

@Composable
fun StockEditorScreen(
    viewModel: StockEditorViewModel = hiltViewModel(),
    onDone: () -> Unit
) {
    val existing by viewModel.existing.collectAsState()
    val error by viewModel.error.collectAsState()
    val saved by viewModel.saved.collectAsState()
    val invalidMessage = stringResource(R.string.error_invalid_item)

    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var sku by remember(existing) { mutableStateOf(existing?.sku.orEmpty()) }
    var unit by remember(existing) { mutableStateOf(existing?.unit ?: "pcs") }
    var reorder by remember(existing) {
        mutableStateOf(
            if ((existing?.reorderLevelMilli ?: 0L) == 0L) ""
            else (existing!!.reorderLevelMilli / 1000.0).toString()
        )
    }
    var rate by remember(existing) {
        mutableStateOf(
            if ((existing?.saleRateMinor ?: 0L) == 0L) ""
            else (existing!!.saleRateMinor / 100.0).toString()
        )
    }
    var notes by remember(existing) { mutableStateOf(existing?.notes.orEmpty()) }

    LaunchedEffect(saved) {
        if (saved) onDone()
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(
                if (viewModel.isEditMode) R.string.edit_item else R.string.new_item
            ),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.item_name)) },
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = sku,
                onValueChange = { sku = it },
                label = { Text(stringResource(R.string.sku)) },
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = unit,
                onValueChange = { unit = it },
                label = { Text(stringResource(R.string.unit)) },
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = reorder,
                onValueChange = { reorder = it },
                label = { Text(stringResource(R.string.reorder_level)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = rate,
                onValueChange = { rate = it },
                label = { Text(stringResource(R.string.sale_rate)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
        }
        if (existing != null) {
            Text(
                text = "${stringResource(R.string.current_stock)}: " +
                    formatQty(existing!!.quantityMilli, existing!!.unit),
                style = MaterialTheme.typography.bodyMedium
            )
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
                viewModel.save(name, sku, unit, reorder, rate, notes, invalidMessage)
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.save)) }
    }
}
