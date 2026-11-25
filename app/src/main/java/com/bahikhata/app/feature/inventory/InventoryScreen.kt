package com.bahikhata.app.feature.inventory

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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.bahikhata.app.R
import com.bahikhata.app.core.designsystem.EmptyState

@Composable
fun InventoryScreen(
    viewModel: InventoryViewModel = hiltViewModel(),
    onOpenItem: (Long) -> Unit,
    onNewItem: () -> Unit
) {
    val list by viewModel.searched.collectAsState()
    val query by viewModel.query.collectAsState()

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = onNewItem) {
                Icon(Icons.Filled.Add, contentDescription = null)
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.inventory),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::setQuery,
                label = { Text(stringResource(R.string.search)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            if (list.isEmpty()) {
                EmptyState()
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list, key = { it.id }) { item ->
                        Card(
                            modifier = Modifier.fillMaxWidth()
                                .clickable { onOpenItem(item.id) }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.name, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        formatQty(item.quantityMilli, item.unit),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                if (item.isLowStock) {
                                    Text(
                                        stringResource(R.string.low_stock),
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

fun formatQty(milli: Long, unit: String): String {
    val whole = milli / 1000
    val frac = (milli % 1000).toString().padStart(3, '0').trimEnd('0')
    val amount = if (frac.isEmpty()) whole.toString() else "$whole.$frac"
    return "$amount $unit"
}
