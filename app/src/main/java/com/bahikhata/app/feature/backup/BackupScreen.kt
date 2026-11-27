package com.bahikhata.app.feature.backup

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.bahikhata.app.R
import com.bahikhata.app.core.util.DateUtils
import java.io.File

@Composable
fun BackupScreen(viewModel: BackupViewModel = hiltViewModel()) {
    val files by viewModel.files.collectAsState()
    val status by viewModel.status.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val pendingCount by viewModel.pendingCount.collectAsState()
    val lastBackup by viewModel.lastBackup.collectAsState()
    val hasPassword by viewModel.hasPassword.collectAsState()
    val pendingRestore by viewModel.pendingRestore.collectAsState()
    val treeUri by viewModel.treeUri.collectAsState()
    val context = LocalContext.current

    val messages = BackupMessages(
        done = stringResource(R.string.backup_done),
        denied = stringResource(R.string.not_permitted),
        passwordFirst = stringResource(R.string.set_backup_password_first),
        wrongPassword = stringResource(R.string.error_wrong_password),
        exported = stringResource(R.string.backup_exported),
        folderError = stringResource(R.string.error_backup_folder)
    )
    val tooShort = stringResource(R.string.error_password_short)
    val mismatch = stringResource(R.string.error_password_mismatch)

    var showPasswordForm by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var restorePassword by remember { mutableStateOf("") }
    var exportSource by remember { mutableStateOf<File?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val source = exportSource
        if (uri != null && source != null) viewModel.export(source, uri, messages)
        exportSource = null
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.requestImport(it, messages) } }
    val treeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            // Keep access across reboots so the daily job can write here.
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            viewModel.setTree(uri)
        }
    }

    pendingRestore?.let { pending ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissRestore(); restorePassword = "" },
            title = { Text(stringResource(R.string.restore_confirm_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.restore_confirm_body))
                    if (pending.askPassword) {
                        OutlinedTextField(
                            value = restorePassword,
                            onValueChange = { restorePassword = it },
                            label = { Text(stringResource(R.string.enter_backup_password)) },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    status?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        viewModel.confirmRestore(
                            restorePassword.takeIf { pending.askPassword }, messages
                        )
                    }
                ) { Text(stringResource(R.string.restore)) }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissRestore(); restorePassword = "" }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.backup),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    stringResource(R.string.backup_password),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    stringResource(R.string.backup_password_hint),
                    style = MaterialTheme.typography.bodySmall
                )
                if (!hasPassword || showPasswordForm) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.backup_password)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirm,
                        onValueChange = { confirm = it },
                        label = { Text(stringResource(R.string.confirm_password)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    passwordError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Button(onClick = {
                        passwordError = viewModel.setPassword(password, confirm, tooShort, mismatch)
                        if (passwordError == null) {
                            password = ""
                            confirm = ""
                            showPasswordForm = false
                        }
                    }) { Text(stringResource(R.string.save)) }
                } else {
                    Text(stringResource(R.string.backup_password_saved))
                    TextButton(onClick = { showPasswordForm = true }) {
                        Text(stringResource(R.string.change_backup_password))
                    }
                }
            }
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(
                    stringResource(R.string.sync_status_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    stringResource(R.string.pending_upload, pendingCount),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    lastBackup?.let {
                        "${stringResource(R.string.last_backup)}: " +
                            DateUtils.formatDayTime(it.createdAt)
                    } ?: stringResource(R.string.no_backup_yet),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    stringResource(R.string.backup_folder) + ": " +
                        (treeUri?.let { android.net.Uri.parse(it).lastPathSegment }
                            ?: stringResource(R.string.no_backup_folder)),
                    style = MaterialTheme.typography.bodySmall
                )
                TextButton(onClick = { treeLauncher.launch(null) }) {
                    Text(stringResource(R.string.choose_folder))
                }
            }
        }
        if (pendingRestore == null) status?.let { Text(it) }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { viewModel.backupNow(messages) },
                enabled = !busy && hasPassword,
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.backup_now)) }
            OutlinedButton(
                onClick = { importLauncher.launch(arrayOf("*/*")) },
                enabled = !busy,
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.import_backup)) }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(files, key = { it.absolutePath }) { file ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(file.name, fontWeight = FontWeight.Medium)
                        Text(
                            DateUtils.formatDayTime(file.lastModified()),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                exportSource = file
                                exportLauncher.launch(file.name)
                            }) { Text(stringResource(R.string.export_backup)) }
                            OutlinedButton(
                                onClick = { viewModel.requestRestore(file, messages) }
                            ) { Text(stringResource(R.string.restore)) }
                        }
                    }
                }
            }
        }
    }
}
