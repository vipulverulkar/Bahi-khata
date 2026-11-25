package com.bahikhata.app.feature.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.bahikhata.app.core.designsystem.EmptyState
import com.bahikhata.app.core.designsystem.ErrorState
import com.bahikhata.app.core.designsystem.LoadingState
import com.bahikhata.app.core.util.DateUtils
import com.bahikhata.app.domain.model.Permission
import com.bahikhata.app.domain.model.can

@Composable
fun StockDetailScreen(
    viewModel: StockDetailViewModel = hiltViewModel(),
    onArchived: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val user by viewModel.session.active.collectAsState()
    var showAdjust by remember { mutableStateOf(false) }
    var adjustIn by remember { mutableStateOf(true) }
    var showArchive by remember { mutableStateOf(false) }

    if (state.isLoading) {
        LoadingState()
        return
    }
    state.error?.let {
        ErrorState(it)
        return
    }
    val item = state.item ?: return

    if (showAdjust) {
        AdjustDialog(
            isIn = adjustIn,
            onDismiss = { showAdjust = false },
            onConfirm = { qtyInput, reason, error ->
                val milli = com.bahikhata.app.domain.accounting.GstEngine
                    .parseQuantity(qtyInput)
                if (milli == null) {
                    error()
                    return@AdjustDialog
                }
                viewModel.adjust(if (adjustIn) milli else -milli, reason) {
                    error()
                }
                showAdjust = false
            }
        )
    }
    if (showArchive) {
        AlertDialog(
            onDismissRequest = { showArchive = false },
            title = { Text(stringResource(R.string.delete_account_title)) },
            text = { Text(stringResource(R.string.archive_item_body)) },
            confirmButton = {
                TextButton(onClick = {
                    showArchive = false
                    viewModel.archive(onArchived)
                }) { Text(stringResource(R.string.archive_account)) }
            },
            dismissButton = {
                TextButton(onClick = { showArchive = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                item.name,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (user.can(Permission.MANAGE_STOCK_MASTER)) {
                TextButton(onClick = { showArchive = true }) {
                    Text(stringResource(R.string.archive_account))
                }
            }
        }
        item.sku?.let { Text("SKU: $it", style = MaterialTheme.typography.bodyMedium) }
        Text(
            "${stringResource(R.string.current_stock)}: " +
                formatQty(item.quantityMilli, item.unit),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        if (item.isLowStock) {
            Text(
                stringResource(R.string.low_stock),
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.SemiBold
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { adjustIn = true; showAdjust = true },
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.stock_in)) }
            Button(
                onClick = { adjustIn = false; showAdjust = true },
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.stock_out)) }
        }
        Text(
            text = stringResource(R.string.movements),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        if (state.movements.isEmpty()) {
            EmptyState()
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.movements, key = { it.id }) { m ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    (if (m.deltaMilli >= 0) "+" else "-") +
                                        formatQty(kotlin.math.abs(m.deltaMilli), item.unit)
                                )
                                Text(
                                    m.reason.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Text(
                                DateUtils.formatDay(m.createdAt),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdjustDialog(
    isIn: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (qty: String, reason: String, error: () -> Unit) -> Unit
) {
    var qty by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(if (isIn) R.string.stock_in else R.string.stock_out)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = qty,
                    onValueChange = { qty = it; invalid = false },
                    label = { Text(stringResource(R.string.quantity)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text(stringResource(R.string.edit_reason)) }
                )
                if (invalid) {
                    Text(
                        stringResource(R.string.error_invalid_item),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(qty, reason) { invalid = true }
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
