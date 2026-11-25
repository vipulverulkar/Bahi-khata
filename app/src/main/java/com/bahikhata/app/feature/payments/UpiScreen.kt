package com.bahikhata.app.feature.payments

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.bahikhata.app.R
import com.bahikhata.app.core.util.UpiHelper

@Composable
fun UpiScreen(viewModel: UpiViewModel = hiltViewModel()) {
    val upiId by viewModel.upiId.collectAsState()
    val merchant by viewModel.merchantName.collectAsState()
    val qr by viewModel.qr.collectAsState()
    val saved by viewModel.saved.collectAsState()
    val error by viewModel.error.collectAsState()
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val context = LocalContext.current
    val invalidMessage = stringResource(R.string.error_invalid_upi)

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.upi_collect),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        OutlinedTextField(
            value = upiId,
            onValueChange = viewModel::setUpiId,
            label = { Text(stringResource(R.string.upi_id)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        OutlinedTextField(
            value = merchant,
            onValueChange = viewModel::setMerchantName,
            label = { Text(stringResource(R.string.merchant_name)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (saved) {
            Text(
                stringResource(R.string.upi_config_saved),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Button(
            onClick = { viewModel.saveConfig(invalidMessage) },
            enabled = upiId.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.save)) }
        OutlinedTextField(
            value = amount,
            onValueChange = { amount = it },
            label = { Text(stringResource(R.string.amount)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text(stringResource(R.string.description)) },
            modifier = Modifier.fillMaxWidth()
        )
        qr?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.size(240.dp)
            )
        }
        Button(
            onClick = { viewModel.generateQr(amount, note) },
            enabled = upiId.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.generate_qr)) }
        OutlinedButton(
            onClick = {
                val uri = UpiHelper.buildUpiUri(
                    upiId, merchant.ifBlank { "Bahi Khata" },
                    amount.ifBlank { "0" }, note.ifBlank { "Payment" }
                )
                if (UpiHelper.isUpiAppAvailable(context, uri)) {
                    context.startActivity(UpiHelper.paymentIntent(uri))
                }
            },
            enabled = upiId.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.open_upi_app)) }
        Text(
            text = stringResource(R.string.upi_unverified_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
