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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.bahikhata.app.R

@Composable
fun ChangePinScreen(
    viewModel: ChangePinViewModel = hiltViewModel(),
    onDone: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val mismatch = stringResource(R.string.error_pin_mismatch)
    val locked = stringResource(R.string.error_pin_locked)

    LaunchedEffect(state) {
        if (state is ChangePinUiState.Done) onDone()
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(
                if (viewModel.hasPin) R.string.change_pin else R.string.setup_pin
            ),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(16.dp))
        if (viewModel.hasPin) {
            OutlinedTextField(
                value = current,
                onValueChange = { if (it.length <= 8 && it.all { c -> c.isDigit() }) current = it },
                label = { Text(stringResource(R.string.current_pin)) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
        }
        OutlinedTextField(
            value = next,
            onValueChange = { if (it.length <= 8 && it.all { c -> c.isDigit() }) next = it },
            label = { Text(stringResource(R.string.new_pin)) },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = confirm,
            onValueChange = { if (it.length <= 8 && it.all { c -> c.isDigit() }) confirm = it },
            label = { Text(stringResource(R.string.confirm_pin)) },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth()
        )
        when (val s = state) {
            is ChangePinUiState.Error -> {
                Spacer(Modifier.height(8.dp))
                Text(
                    when (s.message) {
                        "mismatch" -> mismatch
                        "locked" -> locked
                        else -> s.message
                    },
                    color = MaterialTheme.colorScheme.error
                )
            }
            else -> Unit
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { viewModel.submit(current, next, confirm) },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.save)) }
    }
}
