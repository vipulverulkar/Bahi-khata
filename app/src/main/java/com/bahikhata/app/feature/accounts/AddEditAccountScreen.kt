package com.bahikhata.app.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.bahikhata.app.core.designsystem.DropDownField
import com.bahikhata.app.core.util.Money
import com.bahikhata.app.domain.model.RelationshipType

@Composable
fun AddEditAccountScreen(
    viewModel: AddEditAccountViewModel = hiltViewModel(),
    onDone: () -> Unit
) {
    val existing by viewModel.existing.collectAsState()
    val error by viewModel.error.collectAsState()

    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var phone by remember(existing) { mutableStateOf(existing?.phone.orEmpty()) }
    var email by remember(existing) { mutableStateOf(existing?.email.orEmpty()) }
    var address by remember(existing) { mutableStateOf(existing?.address.orEmpty()) }
    var opening by remember(existing) {
        mutableStateOf(
            if ((existing?.openingBalance?.paise ?: 0L) == 0L) ""
            else (existing!!.openingBalance.paise / 100.0).toString()
        )
    }
    var notes by remember(existing) { mutableStateOf(existing?.notes.orEmpty()) }
    var relationship by remember(existing, viewModel.presetRelationship) {
        mutableStateOf(
            existing?.relationshipType
                ?: RelationshipType.values()
                    .firstOrNull { it.name == viewModel.presetRelationship }
                ?: RelationshipType.CUSTOMER_RECEIVABLE
        )
    }


    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(
                if (existing == null) R.string.add_account else R.string.edit_account
            ),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.account_name)) },
            modifier = Modifier.fillMaxWidth()
        )
        DropDownField(
            value = relationship.name,
            label = stringResource(R.string.customers),
            options = RelationshipType.values().toList(),
            optionLabel = { it.name },
            onSelect = { relationship = it },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text(stringResource(R.string.phone)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text(stringResource(R.string.email)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = { Text(stringResource(R.string.address)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = opening,
            onValueChange = { opening = it },
            label = { Text(stringResource(R.string.opening_balance)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text(stringResource(R.string.notes)) },
            modifier = Modifier.fillMaxWidth()
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = {
                if (name.isBlank()) return@Button
                val openingPaise = opening.trim().ifEmpty { null }?.let {
                    Money.parseInput(it)?.paise
                } ?: 0L
                viewModel.save(
                    name, relationship,
                    phone.ifBlank { null }, email.ifBlank { null },
                    address.ifBlank { null }, openingPaise,
                    notes.ifBlank { null }, onDone
                )
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.save)) }
    }
}
