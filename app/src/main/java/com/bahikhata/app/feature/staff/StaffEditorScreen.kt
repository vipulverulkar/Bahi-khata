package com.bahikhata.app.feature.staff

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.bahikhata.app.R
import com.bahikhata.app.core.designsystem.DropDownField
import com.bahikhata.app.domain.model.StaffRole

@Composable
fun StaffEditorScreen(
    viewModel: StaffEditorViewModel = hiltViewModel(),
    onDone: () -> Unit
) {
    val existing by viewModel.existing.collectAsState()
    val error by viewModel.error.collectAsState()
    val saved by viewModel.saved.collectAsState()
    val invalidMessage = stringResource(R.string.error_invalid_staff)
    val allowedRoles = viewModel.assignableRoles()

    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var phone by remember(existing) { mutableStateOf(existing?.phone.orEmpty()) }
    var role by remember(existing) {
        mutableStateOf(existing?.role ?: allowedRoles.firstOrNull() ?: StaffRole.CASHIER)
    }
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }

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
                if (viewModel.isEditMode) R.string.edit_staff else R.string.new_staff
            ),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.staff_name)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text(stringResource(R.string.phone)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth()
        )
        if (allowedRoles.size > 1) {
            DropDownField(
                value = role.name,
                label = stringResource(R.string.role),
                options = allowedRoles.toList(),
                optionLabel = { it.name },
                onSelect = { role = it },
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Text(
                "${stringResource(R.string.role)}: ${role.name}",
                style = MaterialTheme.typography.bodyMedium
            )
        }
        OutlinedTextField(
            value = pin,
            onValueChange = { if (it.length <= 8 && it.all { c -> c.isDigit() }) pin = it },
            label = {
                Text(
                    if (viewModel.isEditMode) stringResource(R.string.reset_pin)
                    else stringResource(R.string.setup_pin)
                )
            },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth()
        )
        if (pin.isNotBlank() || !viewModel.isEditMode) {
            OutlinedTextField(
                value = confirm,
                onValueChange = { if (it.length <= 8 && it.all { c -> c.isDigit() }) confirm = it },
                label = { Text(stringResource(R.string.confirm_pin)) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth()
            )
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = {
                viewModel.save(name, phone.ifBlank { null }, role, pin, confirm, invalidMessage)
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.save)) }
    }
}
