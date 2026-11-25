package com.bahikhata.app.feature.reminders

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.bahikhata.app.R
import com.bahikhata.app.core.designsystem.AmountText
import com.bahikhata.app.core.designsystem.EmptyState
import com.bahikhata.app.core.util.CurrencyFormatter
import com.bahikhata.app.core.util.ShareHelper

@Composable
fun RemindersScreen(viewModel: RemindersViewModel = hiltViewModel()) {
    val outstanding by viewModel.outstanding.collectAsState()
    val businessName by viewModel.businessName.collectAsState()
    val context = LocalContext.current
    var template by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.reminders),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        OutlinedTextField(
            value = template ?: stringResource(R.string.reminder_template),
            onValueChange = { template = it },
            label = { Text(stringResource(R.string.reminders)) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3
        )
        if (outstanding.isEmpty()) {
            EmptyState()
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(outstanding, key = { it.account.id }) { item ->
                    val tpl = template
                        ?: context.getString(R.string.reminder_template)
                    val message = try {
                        tpl.format(
                            item.account.name,
                            businessName,
                            CurrencyFormatter.format(item.summary.closingBalance.paise)
                        )
                    } catch (e: Exception) {
                        tpl
                    }
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(item.account.name, fontWeight = FontWeight.SemiBold)
                                AmountText(paise = item.summary.closingBalance.paise)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        ShareHelper.openWhatsApp(
                                            context, item.account.phone, message
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text(stringResource(R.string.share_via_whatsapp)) }
                                OutlinedButton(
                                    onClick = { ShareHelper.shareText(context, message) },
                                    modifier = Modifier.weight(1f)
                                ) { Text(stringResource(R.string.share)) }
                            }
                        }
                    }
                }
            }
        }
    }
}
