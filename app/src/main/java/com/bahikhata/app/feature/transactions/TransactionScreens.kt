package com.bahikhata.app.feature.transactions

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.bahikhata.app.core.designsystem.label
import com.bahikhata.app.core.designsystem.labelRes
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.bahikhata.app.R
import com.bahikhata.app.core.designsystem.AmountText
import com.bahikhata.app.core.designsystem.DateField
import com.bahikhata.app.core.designsystem.DropDownField
import com.bahikhata.app.core.util.DateUtils
import com.bahikhata.app.core.util.ShareHelper
import com.bahikhata.app.core.util.toRupees
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import com.bahikhata.app.domain.model.Account
import com.bahikhata.app.domain.model.PaymentMode
import com.bahikhata.app.domain.model.TransactionType

@Composable
fun AddTransactionScreen(
    mode: String,
    editId: Long,
    viewModel: AddTransactionViewModel = hiltViewModel(),
    onDone: () -> Unit
) {
    val routeType = runCatching { TransactionType.valueOf(mode) }
        .getOrDefault(TransactionType.RECEIVED)
    val isEdit = editId > 0
    val options by viewModel.accountOptions.collectAsState()
    val existing by viewModel.existing.collectAsState()
    val defaultMode by viewModel.defaultMode.collectAsState()
    val error by viewModel.error.collectAsState()
    val saved by viewModel.saved.collectAsState()
    val saving by viewModel.saving.collectAsState()
    val ctx = androidx.compose.ui.platform.LocalContext.current

    var account by remember { mutableStateOf<Account?>(null) }
    var type by remember { mutableStateOf(routeType) }
    var amount by remember { mutableStateOf("") }
    var dateMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var paymentMode by remember { mutableStateOf(PaymentMode.CASH) }
    var description by remember { mutableStateOf("") }
    var reference by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var prefilled by remember { mutableStateOf(false) }
    val errorAmount = stringResource(R.string.error_amount_positive)
    val errorAccount = stringResource(R.string.error_select_account)

    LaunchedEffect(defaultMode) {
        if (!isEdit) paymentMode = defaultMode
    }

    LaunchedEffect(options) {
        if (account == null && options.isNotEmpty()) {
            account = if (isEdit) {
                options.firstOrNull { it.id == (existing?.accountId ?: -1L) }
            } else {
                viewModel.preselectedAccount(options)
            }
        }
    }
    LaunchedEffect(existing) {
        val tx = existing
        if (isEdit && tx != null && !prefilled) {
            type = tx.type
            amount = tx.amount.toRupees().toPlainString()
            dateMillis = tx.transactionDate
            paymentMode = tx.paymentMode
            description = tx.description.orEmpty()
            reference = tx.referenceNumber.orEmpty()
            notes = tx.notes.orEmpty()
            prefilled = true
        }
    }
    LaunchedEffect(saved) {
        if (saved) onDone()
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp)
            .verticalScroll(rememberScrollState())
            .testTag("tx_form"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = when {
                isEdit -> stringResource(R.string.edit_transaction)
                type == TransactionType.RECEIVED -> stringResource(R.string.money_received)
                else -> stringResource(R.string.money_paid)
            },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        if (isEdit) {
            // Account links are immutable: an edit never moves money
            // across accounts.
            OutlinedTextField(
                value = account?.name.orEmpty(),
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.accounts)) },
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            DropDownField(
                value = account?.name.orEmpty(),
                label = stringResource(R.string.accounts),
                options = options,
                optionLabel = { it.name },
                onSelect = { account = it },
                modifier = Modifier.fillMaxWidth()
            )
        }
        DropDownField(
            value = type.label(),
            label = stringResource(R.string.transaction_type),
            options = listOf(TransactionType.RECEIVED, TransactionType.PAID),
            optionLabel = { ctx.getString(it.labelRes()) },
            onSelect = { type = it },
            modifier = Modifier.fillMaxWidth()
        )
        val focusManager = LocalFocusManager.current
        OutlinedTextField(
            value = amount,
            onValueChange = { amount = it },
            label = { Text(stringResource(R.string.amount)) },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = androidx.compose.ui.text.input.ImeAction.Done
            ),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                onDone = { focusManager.clearFocus() }
            ),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        DateField(
            label = stringResource(R.string.transaction_date),
            millis = dateMillis,
            onPick = { dateMillis = it }
        )
        DropDownField(
            value = paymentMode.label(),
            label = stringResource(R.string.payment_mode),
            options = PaymentMode.values().toList(),
            optionLabel = { ctx.getString(it.labelRes()) },
            onSelect = { paymentMode = it },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text(stringResource(R.string.description)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = reference,
            onValueChange = { reference = it },
            label = { Text(stringResource(R.string.reference_number)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text(stringResource(R.string.notes)) },
            modifier = Modifier.fillMaxWidth()
        )
        if (isEdit) {
            OutlinedTextField(
                value = reason,
                onValueChange = { reason = it },
                label = { Text(stringResource(R.string.edit_reason)) },
                modifier = Modifier.fillMaxWidth()
            )
        }
        ReceiptsSection(viewModel = viewModel)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = {
                if (isEdit) {
                    viewModel.saveEdit(
                        type, amount, dateMillis, paymentMode,
                        description, reference, notes, reason, errorAmount
                    )
                } else {
                    viewModel.save(
                        account, type, amount, dateMillis, paymentMode,
                        description, reference, notes, errorAmount, errorAccount
                    )
                }
            },
            enabled = !saving,
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(if (saving) R.string.saving else R.string.save)) }
    }
}



@Composable
fun EntriesScreen(
    viewModel: EntriesViewModel = hiltViewModel(),
    onAddTransaction: (String) -> Unit,
    onOpenLedger: (Long) -> Unit = {}
) {
    val entries by viewModel.entries.collectAsState()
    val format by viewModel.format.collectAsState()
    val query by viewModel.query.collectAsState()
    val type by viewModel.type.collectAsState()
    val mode by viewModel.mode.collectAsState()
    val range by viewModel.range.collectAsState()
    val limit by viewModel.limit.collectAsState()
    val filtered by viewModel.filtered.collectAsState()
    val allLabel = stringResource(R.string.all)
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.entries),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onAddTransaction("RECEIVED") },
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.money_received)) }
            Button(
                onClick = { onAddTransaction("PAID") },
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.money_paid)) }
        }
        OutlinedTextField(
            value = query,
            onValueChange = viewModel::setQuery,
            label = { Text(stringResource(R.string.search_entries)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("entries_search")
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EntryRange.values().forEach { r ->
                androidx.compose.material3.FilterChip(
                    selected = r == range,
                    onClick = { viewModel.setRange(r) },
                    label = {
                        Text(
                            stringResource(
                                when (r) {
                                    EntryRange.ALL -> R.string.range_all
                                    EntryRange.TODAY -> R.string.range_today
                                    EntryRange.WEEK -> R.string.range_week
                                    EntryRange.MONTH -> R.string.range_month
                                }
                            )
                        )
                    }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DropDownField(
                value = type?.label() ?: allLabel,
                label = stringResource(R.string.entry_type),
                options = listOf<TransactionType?>(null) + TransactionType.values(),
                optionLabel = { it?.let { t -> context.getString(t.labelRes()) } ?: allLabel },
                onSelect = viewModel::setType,
                modifier = Modifier.weight(1f)
            )
            DropDownField(
                value = mode?.label() ?: allLabel,
                label = stringResource(R.string.payment_mode),
                options = listOf<PaymentMode?>(null) + PaymentMode.values(),
                optionLabel = { it?.let { m -> context.getString(m.labelRes()) } ?: allLabel },
                onSelect = viewModel::setMode,
                modifier = Modifier.weight(1f)
            )
        }
        if (filtered) {
            androidx.compose.material3.TextButton(onClick = viewModel::clearFilters) {
                Text(stringResource(R.string.clear_filters))
            }
        }
        if (entries.isEmpty()) {
            com.bahikhata.app.core.designsystem.EmptyState()
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(entries, key = { it.transaction.id }) { item ->
                val tx = item.transaction
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onOpenLedger(tx.accountId) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(item.accountName, fontWeight = FontWeight.SemiBold)
                            Text(
                                (tx.description ?: tx.type.label()) + " · " + tx.paymentMode.label(),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                DateUtils.formatDay(tx.transactionDate, pattern = format.dateFormat) +
                                    com.bahikhata.app.core.designsystem.byLine(tx.createdBy) +
                                    if (tx.isReversed) " · " + stringResource(R.string.reversed) else "",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        AmountText(
                            paise = when (tx.type) {
                                TransactionType.RECEIVED -> tx.amount.paise
                                TransactionType.PAID -> -tx.amount.paise
                                else -> tx.amount.paise
                            },
                            currencyCode = format.currencyCode
                        )
                    }
                }
            }
            if (entries.size >= limit) {
                item {
                    androidx.compose.material3.TextButton(
                        onClick = viewModel::loadMore,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.load_more)) }
                }
            }
        }
    }
}

/** Receipt capture (camera/gallery), thumbnails, view and remove. */
@Composable
private fun ReceiptsSection(viewModel: AddTransactionViewModel) {
    val attachments by viewModel.attachments.collectAsState()
    val pending by viewModel.pendingFiles.collectAsState()
    val context = LocalContext.current
    val failedMessage = stringResource(R.string.error_save_failed)

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { ok ->
        if (ok) viewModel.confirmCameraPhoto()
    }
    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) viewModel.importGallery(uri, failedMessage)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.receipts),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        if (attachments.isNotEmpty() || pending.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                attachments.forEach { attachment ->
                    ReceiptThumb(
                        model = java.io.File(attachment.filePath),
                        onOpen = {
                            ShareHelper.viewFile(
                                context,
                                java.io.File(attachment.filePath),
                                attachment.mimeType
                            )
                        },
                        onRemove = { viewModel.removeAttachment(attachment) }
                    )
                }
                pending.forEach { file ->
                    ReceiptThumb(
                        model = file,
                        onOpen = { ShareHelper.viewFile(context, file, viewModel.mimeOf(file)) },
                        onRemove = { viewModel.removePending(file) }
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { cameraLauncher.launch(viewModel.prepareCameraFile()) },
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.take_photo)) }
            OutlinedButton(
                onClick = { galleryLauncher.launch("image/*") },
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.choose_gallery)) }
        }
    }
}

@Composable
private fun ReceiptThumb(
    model: Any,
    onOpen: () -> Unit,
    onRemove: () -> Unit
) {
    Box(modifier = Modifier.size(72.dp)) {
        AsyncImage(
            model = model,
            contentDescription = null,
            modifier = Modifier.size(72.dp).clickable(onClick = onOpen),
            contentScale = ContentScale.Crop
        )
        IconButton(
            onClick = onRemove,
            modifier = Modifier.size(24.dp).align(Alignment.TopEnd)
        ) {
            Icon(Icons.Filled.Close, contentDescription = null)
        }
    }
}
