package com.bahikhata.app.feature.accounts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.bahikhata.app.core.designsystem.AmountText
import com.bahikhata.app.core.designsystem.BahiEmerald
import com.bahikhata.app.core.designsystem.BahiError
import com.bahikhata.app.core.designsystem.EmptyState
import com.bahikhata.app.core.util.DateUtils
import com.bahikhata.app.domain.accounting.AccountingEngine
import com.bahikhata.app.domain.accounting.AccountingEngine.BalanceDirection
import com.bahikhata.app.domain.model.Permission
import com.bahikhata.app.domain.model.RelationshipType
import com.bahikhata.app.domain.model.can

@Composable
fun AccountsScreen(
    viewModel: AccountsViewModel = hiltViewModel(),
    onOpenLedger: (Long) -> Unit,
    onAddAccount: (String) -> Unit
) {
    val list by viewModel.accountList.collectAsState()
    val query by viewModel.query.collectAsState()
    val filter by viewModel.filter.collectAsState()
    val sortByDues by viewModel.sortByDues.collectAsState()
    val format by viewModel.format.collectAsState()
    val user by viewModel.session.active.collectAsState()

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.accounts),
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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip2(
                label = stringResource(R.string.all),
                selected = filter == null,
                onClick = { viewModel.setFilter(null) }
            )
            FilterChip2(
                label = stringResource(R.string.customers),
                selected = filter == RelationshipType.CUSTOMER_RECEIVABLE,
                onClick = { viewModel.setFilter(RelationshipType.CUSTOMER_RECEIVABLE) }
            )
            FilterChip2(
                label = stringResource(R.string.suppliers),
                selected = filter == RelationshipType.SUPPLIER_PAYABLE,
                onClick = { viewModel.setFilter(RelationshipType.SUPPLIER_PAYABLE) }
            )
            FilterChip2(
                label = stringResource(R.string.personal),
                selected = filter == RelationshipType.PERSONAL_LENT,
                onClick = { viewModel.setFilter(RelationshipType.PERSONAL_LENT) }
            )
        }
        if (user.can(Permission.MANAGE_ACCOUNTS)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onAddAccount(RelationshipType.CUSTOMER_RECEIVABLE.name) },
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.add_customer)) }
                Button(
                    onClick = { onAddAccount(RelationshipType.SUPPLIER_PAYABLE.name) },
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.add_supplier)) }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            OutlinedButton(onClick = viewModel::toggleSort) {
                Text(
                    stringResource(
                        if (sortByDues) R.string.sort_by_name else R.string.sort_by_dues
                    )
                )
            }
        }
        if (list.isEmpty()) {
            EmptyState()
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(list, key = { it.account.id }) { item ->
                    val direction = AccountingEngine.directionOf(
                        item.account.relationshipType,
                        item.closingBalance
                    )
                    val statusColor = when (direction) {
                        BalanceDirection.RECEIVABLE -> BahiEmerald
                        BalanceDirection.PAYABLE -> BahiError
                        BalanceDirection.SETTLED ->
                            MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth()
                            .clickable { onOpenLedger(item.account.id) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(item.account.name, fontWeight = FontWeight.SemiBold)
                                Text(
                                    buildString {
                                        append(item.account.phone.orEmpty())
                                        item.lastTransactionDate?.let {
                                            if (isNotEmpty()) append(" • ")
                                            append(DateUtils.formatDay(it, pattern = format.dateFormat))
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(
                                        when (direction) {
                                            BalanceDirection.RECEIVABLE ->
                                                R.string.you_will_receive
                                            BalanceDirection.PAYABLE ->
                                                R.string.you_need_to_pay
                                            BalanceDirection.SETTLED -> R.string.settled
                                        }
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = statusColor
                                )
                            }
                            AmountText(
                                paise = item.closingBalance.paise,
                                color = statusColor,
                                currencyCode = format.currencyCode
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChip2(label: String, selected: Boolean, onClick: () -> Unit) {
    if (selected) {
        Button(onClick = onClick) { Text(label) }
    } else {
        OutlinedButton(onClick = onClick) { Text(label) }
    }
}
