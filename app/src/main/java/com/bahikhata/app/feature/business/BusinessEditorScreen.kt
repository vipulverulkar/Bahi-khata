package com.bahikhata.app.feature.business

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.bahikhata.app.R
import java.io.File

@Composable
fun BusinessEditorScreen(
    viewModel: BusinessEditorViewModel = hiltViewModel(),
    onDone: () -> Unit
) {
    val existing by viewModel.existing.collectAsState()
    val logoPath by viewModel.logoPath.collectAsState()
    val error by viewModel.error.collectAsState()
    val saved by viewModel.saved.collectAsState()

    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var address by remember(existing) { mutableStateOf(existing?.address.orEmpty()) }
    var gstin by remember(existing) { mutableStateOf(existing?.gstin.orEmpty()) }

    val failedMessage = stringResource(R.string.error_save_failed)
    val invalidMessage = stringResource(R.string.error_name_empty)
    val invalidGstinMessage = stringResource(R.string.error_invalid_gstin)
    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) viewModel.importLogo(uri, failedMessage)
    }

    LaunchedEffect(saved) {
        if (saved) onDone()
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.edit_business),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.business_name)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = { Text(stringResource(R.string.address)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = gstin,
            onValueChange = { gstin = it.uppercase() },
            label = { Text(stringResource(R.string.gstin)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Text(
            text = stringResource(R.string.logo),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            logoPath?.let { path ->
                AsyncImage(
                    model = File(path),
                    contentDescription = null,
                    modifier = Modifier.size(72.dp)
                )
            }
            OutlinedButton(onClick = { galleryLauncher.launch("image/*") }) {
                Text(stringResource(R.string.choose_gallery))
            }
            if (logoPath != null) {
                OutlinedButton(onClick = viewModel::removeLogo) {
                    Text(stringResource(R.string.remove_logo))
                }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = {
                viewModel.save(name, address, gstin, invalidGstinMessage, invalidMessage)
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.save)) }
    }
}
