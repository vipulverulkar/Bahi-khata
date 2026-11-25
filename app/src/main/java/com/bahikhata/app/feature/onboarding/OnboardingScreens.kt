package com.bahikhata.app.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.bahikhata.app.core.designsystem.DropDownField
import com.bahikhata.app.domain.model.BusinessMode
import kotlinx.coroutines.launch

@Composable
fun SplashScreen(
    viewModel: OnboardingViewModel = hiltViewModel(),
    onOnboarding: () -> Unit,
    onLocked: () -> Unit,
    onHome: () -> Unit
) {
    val decision by viewModel.decision.collectAsState()
    LaunchedEffect(decision) {
        when (decision) {
            SplashDecision.Onboarding -> onOnboarding()
            SplashDecision.Locked -> onLocked()
            SplashDecision.Home -> onHome()
            SplashDecision.Loading -> Unit
        }
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.onboarding_subtitle),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
fun OnboardingScreen(
    viewModel: OnboardingViewModel = hiltViewModel(),
    onDone: () -> Unit
) {
    var language by remember { mutableStateOf("en") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        language = viewModel.currentLanguage()
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.onboarding_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        Text(text = stringResource(R.string.onboarding_subtitle))
        Spacer(Modifier.height(24.dp))
        Text(text = stringResource(R.string.choose_language))
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LanguageOption(
                selected = language == "en",
                label = "English",
                onClick = { language = "en" }
            )
            LanguageOption(
                selected = language == "hi",
                label = "हिन्दी",
                onClick = { language = "hi" }
            )
        }
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = {
                scope.launch {
                    viewModel.setLanguage(language)
                    onDone()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.get_started)) }
    }
}

/** Both options stay tappable; the filled button marks the current choice. */
@Composable
private fun LanguageOption(selected: Boolean, label: String, onClick: () -> Unit) {
    if (selected) {
        Button(onClick = onClick) { Text(label) }
    } else {
        OutlinedButton(onClick = onClick) { Text(label) }
    }
}

@Composable
fun SetupProfileScreen(
    viewModel: OnboardingViewModel = hiltViewModel(),
    onDone: () -> Unit
) {
    var userName by remember { mutableStateOf("") }
    var businessName by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(BusinessMode.BUSINESS) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val nameEmpty = stringResource(R.string.error_name_empty)

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.setup_profile),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        OutlinedTextField(
            value = userName,
            onValueChange = { userName = it },
            label = { Text(stringResource(R.string.owner_name)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = businessName,
            onValueChange = { businessName = it },
            label = { Text(stringResource(R.string.business_name)) },
            modifier = Modifier.fillMaxWidth()
        )
        DropDownField(
            value = if (mode == BusinessMode.BUSINESS) "Business" else "Personal",
            label = stringResource(R.string.business),
            options = BusinessMode.values().toList(),
            optionLabel = { if (it == BusinessMode.BUSINESS) "Business" else "Personal" },
            onSelect = { mode = it },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = mobile,
            onValueChange = { mobile = it },
            label = { Text(stringResource(R.string.phone)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = { Text(stringResource(R.string.address)) },
            modifier = Modifier.fillMaxWidth()
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = {
                if (userName.isBlank()) {
                    error = nameEmpty
                    return@Button
                }
                scope.launch {
                    viewModel.createProfile(
                        userName.trim(), businessName.trim(), mode,
                        mobile.trim().ifBlank { null }, address.trim().ifBlank { null }
                    )
                    onDone()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.next)) }
    }
}

@Composable
fun SetupPinScreen(
    viewModel: OnboardingViewModel = hiltViewModel(),
    onDone: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val mismatch = stringResource(R.string.error_pin_mismatch)

    fun finish() {
        scope.launch {
            viewModel.finishOnboarding()
            onDone()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.setup_pin),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = pin,
            onValueChange = { if (it.length <= 8 && it.all { c -> c.isDigit() }) pin = it },
            label = { Text(stringResource(R.string.setup_pin)) },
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
        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                if (pin != confirm || !viewModel.savePin(pin)) {
                    error = mismatch
                    return@Button
                }
                finish()
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.done)) }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = { finish() }) { Text(stringResource(R.string.skip)) }
    }
}
