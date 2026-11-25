package com.bahikhata.app.feature.business

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.bahikhata.app.domain.model.BusinessMode

@Composable
fun BusinessScreen(
    viewModel: BusinessViewModel = hiltViewModel(),
    onBusinessSelected: () -> Unit,
    onEditBusiness: (Long) -> Unit = {}
) {
    val list by viewModel.businessList.collectAsState()
    val activeId by viewModel.activeBusinessId.collectAsState()
    val message by viewModel.message.collectAsState()
    var name by remember { mutableStateOf("") }
    var showForm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.switch_business),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        message?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
            viewModel.consumeMessage()
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(list, key = { it.id }) { business ->
                Card(
                    modifier = Modifier.fillMaxWidth()
                        .clickable { viewModel.selectBusiness(business.id, onBusinessSelected) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        business.logoPath?.let { path ->
                            AsyncImage(
                                model = java.io.File(path),
                                contentDescription = null,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(business.name, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (business.mode == BusinessMode.BUSINESS) "Business" else "Personal",
                                style = MaterialTheme.typography.bodySmall
                            )
                            business.gstin?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        TextButton(onClick = { onEditBusiness(business.id) }) {
                            Text(stringResource(R.string.edit))
                        }
                        if (business.id == activeId) {
                            Icon(Icons.Filled.Check, contentDescription = null)
                        }
                    }
                }
            }
        }
        if (showForm) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.business_name)) },
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        viewModel.createBusiness(name, BusinessMode.BUSINESS)
                        name = ""
                        showForm = false
                    },
                    enabled = name.isNotBlank()
                ) { Text(stringResource(R.string.add_business)) }
                TextButton(onClick = { showForm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        } else {
            Button(onClick = { showForm = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.add_business))
            }
        }
    }
}
