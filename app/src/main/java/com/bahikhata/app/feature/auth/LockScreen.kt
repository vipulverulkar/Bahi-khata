package com.bahikhata.app.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import com.bahikhata.app.R
import com.bahikhata.app.core.designsystem.DropDownField
import com.bahikhata.app.domain.model.StaffMember

@Composable
fun LockScreen(
    viewModel: AuthViewModel = hiltViewModel(),
    onUnlocked: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val canUseBiometric by viewModel.canUseBiometric.collectAsState()
    val staffList by viewModel.staffList.collectAsState()
    val selectedStaffId by viewModel.selectedStaffId.collectAsState()
    var pin by remember { mutableStateOf("") }
    val context = LocalContext.current
    val wrongMsg = stringResource(R.string.error_name_empty)

    LaunchedEffect(state) {
        if (state is LockState.Unlocked) onUnlocked()
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(8.dp))
        if (staffList.isNotEmpty()) {
            val ownerLabel = stringResource(R.string.owner)
            DropDownField(
                value = staffList.firstOrNull { it.id == selectedStaffId }?.name
                    ?: ownerLabel,
                label = stringResource(R.string.sign_in_as),
                options = listOf<StaffMember?>(null) + staffList,
                optionLabel = { it?.name ?: ownerLabel },
                onSelect = { viewModel.selectUser(it?.id); pin = "" },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
        }
        Text(text = stringResource(R.string.enter_pin))
        Spacer(Modifier.height(16.dp))
        if (viewModel.isPinSet || selectedStaffId != null) {
            OutlinedTextField(
                value = pin,
                onValueChange = { if (it.length <= 8 && it.all { c -> c.isDigit() }) pin = it },
                label = { Text(stringResource(R.string.enter_pin)) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            when (val s = state) {
                is LockState.Error -> Text(s.message, color = MaterialTheme.colorScheme.error)
                is LockState.LockedOut -> Text(
                    stringResource(R.string.error_pin_locked),
                    color = MaterialTheme.colorScheme.error
                )
                else -> Unit
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { viewModel.unlock(pin, wrongMsg) },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.unlock)) }
        }
        if (canUseBiometric) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    val activity = context as? FragmentActivity ?: return@OutlinedButton
                    viewModel.biometricHelper.authenticate(
                        activity,
                        context.getString(R.string.unlock),
                        onSuccess = { viewModel.biometricSuccess() },
                        onError = { viewModel.biometricError(it) }
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.enable_biometric)) }
        }
    }
}
