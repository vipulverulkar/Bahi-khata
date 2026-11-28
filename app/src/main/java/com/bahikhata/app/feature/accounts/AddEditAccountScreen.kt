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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.ui.platform.LocalContext
import com.bahikhata.app.core.designsystem.label
import com.bahikhata.app.core.designsystem.labelRes
import com.bahikhata.app.core.util.toRupees
import com.bahikhata.app.domain.accounting.AccountingEngine

@Composable
fun AddEditAccountScreen(
    viewModel: AddEditAccountViewModel = hiltViewModel(),
    onDone: () -> Unit
) {
    val existing by viewModel.existing.collectAsState()
    val error by viewModel.error.collectAsState()
    val typeLocked by viewModel.hasTransactions.collectAsState()
    val saving by viewModel.saving.collectAsState()
    val context = LocalContext.current

    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var phone by remember(existing) { mutableStateOf(existing?.phone.orEmpty()) }
    var email by remember(existing) { mutableStateOf(existing?.email.orEmpty()) }
    var address by remember(existing) { mutableStateOf(existing?.address.orEmpty()) }
    var notes by remember(existing) { mutableStateOf(existing?.notes.orEmpty()) }
    var relationship by remember(existing, viewModel.presetRelationship) {
        mutableStateOf(
            existing?.relationshipType
                ?: RelationshipType.values()
                    .firstOrNull { it.name == viewModel.presetRelationship }
                ?: RelationshipType.CUSTOMER_RECEIVABLE
        )
    }
    // Amount is shown unsigned (exact, no Double rounding or 1.0E7
    // notation); the direction chip carries the sign.
    var opening by remember(existing) {
        mutableStateOf(
            existing?.openingBalance?.takeIf { !it.isZero() }
                ?.abs()?.toRupees()?.stripTrailingZeros()?.toPlainString().orEmpty()
        )
    }
    var theyOweMe by remember(existing) {
        mutableStateOf(
            existing?.let {
                it.openingBalance.isZero() ||
                    AccountingEngine.directionOf(it.relationshipType, it.openingBalance) ==
                    AccountingEngine.BalanceDirection.RECEIVABLE
            } ?: true
        )
    }
    var openingTouched by remember(existing) { mutableStateOf(false) }
    var dueDate by remember(existing) { mutableStateOf(existing?.dueDate) }
    // Due-date alerts need the notification permission on Android 13+.
    val notifyPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { }
    // Contact picker: the system grants read access to the one picked row,
    // so the app never needs the contacts permission.
    val contactPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        com.bahikhata.app.core.util.ContactPicker.read(context, uri)?.let { (pickedName, pickedPhone) ->
            if (name.isBlank()) name = pickedName
            pickedPhone?.let { phone = it }
        }
    }
    // Default direction follows the type until the user picks one.
    if (!openingTouched && existing == null) {
        theyOweMe = relationship.isReceivable
    }
    val errorName = stringResource(R.string.error_name_required)
    val errorOpening = stringResource(R.string.error_opening_invalid)

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp)
            .verticalScroll(rememberScrollState()),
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
        androidx.compose.material3.OutlinedButton(
            onClick = {
                runCatching { contactPicker.launch(com.bahikhata.app.core.util.ContactPicker.intent()) }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.pick_contact)) }
        DropDownField(
            value = relationship.label(),
            label = stringResource(R.string.account_type),
            options = RelationshipType.values().toList(),
            optionLabel = { context.getString(it.labelRes()) },
            onSelect = { relationship = it },
            enabled = !typeLocked,
            supportingText = if (typeLocked) stringResource(R.string.account_type_locked) else null,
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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = theyOweMe,
                onClick = { theyOweMe = true; openingTouched = true },
                label = { Text(stringResource(R.string.opening_owes_me)) }
            )
            FilterChip(
                selected = !theyOweMe,
                onClick = { theyOweMe = false; openingTouched = true },
                label = { Text(stringResource(R.string.opening_i_owe)) }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            if (dueDate != null) {
                com.bahikhata.app.core.designsystem.DateField(
                    label = stringResource(R.string.payment_due_on),
                    millis = dueDate!!,
                    onPick = { dueDate = it },
                    modifier = Modifier.weight(1f)
                )
                androidx.compose.material3.TextButton(onClick = { dueDate = null }) {
                    Text(stringResource(R.string.remove))
                }
            } else {
                androidx.compose.material3.OutlinedButton(
                    onClick = {
                        dueDate = com.bahikhata.app.core.util.DateUtils.startOfToday() + 7L * 86_400_000L
                        if (android.os.Build.VERSION.SDK_INT >= 33) {
                            notifyPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.set_due_date)) }
            }
        }
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text(stringResource(R.string.notes)) },
            modifier = Modifier.fillMaxWidth()
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = {
                if (name.isBlank()) {
                    viewModel.showError(errorName)
                    return@Button
                }
                val trimmed = opening.trim()
                val amount = if (trimmed.isEmpty()) 0L
                else Money.parseInput(trimmed)?.paise ?: run {
                    viewModel.showError(errorOpening)
                    return@Button
                }
                // Balance convention: positive = receivable on receivable
                // accounts and payable on payable accounts.
                val positive = theyOweMe == relationship.isReceivable
                val openingPaise = if (positive) amount else -amount
                viewModel.save(
                    name, relationship,
                    phone.ifBlank { null }, email.ifBlank { null },
                    address.ifBlank { null }, openingPaise,
                    notes.ifBlank { null }, onDone,
                    dueDate = dueDate
                )
            },
            enabled = !saving,
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(if (saving) R.string.saving else R.string.save)) }
    }
}

