package com.bahikhata.app.feature.settings

import com.bahikhata.app.core.designsystem.label
import com.bahikhata.app.core.designsystem.labelRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.bahikhata.app.R
import com.bahikhata.app.core.designsystem.AppTheme
import com.bahikhata.app.core.designsystem.DropDownField
import com.bahikhata.app.domain.model.ActiveUser
import com.bahikhata.app.domain.model.BusinessPrefs
import com.bahikhata.app.domain.model.PaymentMode
import com.bahikhata.app.domain.model.Permission
import com.bahikhata.app.domain.model.can
import java.text.DateFormatSymbols

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
    onOpenBackup: () -> Unit,
    onOpenUpi: () -> Unit,
    onOpenBusinesses: () -> Unit,
    onOpenStaff: () -> Unit = {},
    onChangePin: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenAuditLog: () -> Unit = {},
    onLockNow: () -> Unit
) {
    val language by viewModel.language.collectAsState()
    val theme by viewModel.theme.collectAsState()
    val prefs by viewModel.prefs.collectAsState()
    val prefsError by viewModel.prefsError.collectAsState()
    val biometricEnabled by viewModel.biometricEnabled.collectAsState()
    val autoBackup by viewModel.autoBackup.collectAsState()
    val isPinSet by viewModel.isPinSet.collectAsState()
    val user by viewModel.session.active.collectAsState()
    val canManage = user.can(Permission.MANAGE_SETTINGS)
    val isOwner = user is ActiveUser.Owner

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp)
            .verticalScroll(rememberScrollState())
            .testTag("settings_list"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.settings),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        SectionTitle(stringResource(R.string.language))
        SettingsRow(
            title = stringResource(R.string.language),
            value = if (language == "hi") "हिन्दी" else "English",
            onClick = { viewModel.setLanguage(if (language == "hi") "en" else "hi") },
            testTag = "language_row"
        )

        SectionTitle(stringResource(R.string.theme))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ThemeButton(
                label = stringResource(R.string.theme_system),
                selected = theme == AppTheme.SYSTEM,
                modifier = Modifier.weight(1f),
                onClick = { viewModel.setTheme(AppTheme.SYSTEM) }
            )
            ThemeButton(
                label = stringResource(R.string.theme_light),
                selected = theme == AppTheme.LIGHT,
                modifier = Modifier.weight(1f),
                onClick = { viewModel.setTheme(AppTheme.LIGHT) }
            )
            ThemeButton(
                label = stringResource(R.string.theme_dark),
                selected = theme == AppTheme.DARK,
                modifier = Modifier.weight(1f),
                onClick = { viewModel.setTheme(AppTheme.DARK) }
            )
        }

        if (canManage) {
            SectionTitle(stringResource(R.string.business_prefs))
            DropDownField(
                value = prefs.currencyCode,
                label = stringResource(R.string.currency_format),
                options = BusinessPrefs.SUPPORTED_CURRENCIES,
                optionLabel = { it },
                onSelect = { selected -> viewModel.updatePrefs { p -> p.copy(currencyCode = selected) } },
                modifier = Modifier.fillMaxWidth()
            )
            DropDownField(
                value = prefs.dateFormat,
                label = stringResource(R.string.date_format),
                options = BusinessPrefs.SUPPORTED_DATE_FORMATS,
                optionLabel = { it },
                onSelect = { selected -> viewModel.updatePrefs { p -> p.copy(dateFormat = selected) } },
                modifier = Modifier.fillMaxWidth()
            )
            DropDownField(
                value = monthName(prefs.fyStartMonth),
                label = stringResource(R.string.financial_year),
                options = (1..12).toList(),
                optionLabel = ::monthName,
                onSelect = { selected -> viewModel.updatePrefs { p -> p.copy(fyStartMonth = selected) } },
                modifier = Modifier.fillMaxWidth()
            )
            val ctx = androidx.compose.ui.platform.LocalContext.current
            DropDownField(
                value = prefs.defaultPaymentMode.label(),
                label = stringResource(R.string.default_payment_mode),
                options = PaymentMode.values().toList(),
                optionLabel = { ctx.getString(it.labelRes()) },
                onSelect = { selected -> viewModel.updatePrefs { p -> p.copy(defaultPaymentMode = selected) } },
                modifier = Modifier.fillMaxWidth()
            )
            prefsError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }

        SectionTitle(stringResource(R.string.security))
        if (isOwner) {
            SettingsRow(
                title = if (isPinSet) stringResource(R.string.change_pin)
                else stringResource(R.string.setup_pin),
                value = "",
                onClick = onChangePin
            )
        }
        if (isOwner && viewModel.biometricAvailable) {
            SwitchRow(
                title = stringResource(R.string.enable_biometric),
                checked = biometricEnabled,
                onChecked = viewModel::setBiometricEnabled
            )
        }
        if (canManage) {
            SwitchRow(
                title = stringResource(R.string.auto_backup),
                checked = autoBackup,
                onChecked = viewModel::setAutoBackup,
                testTag = "auto_backup_switch"
            )
        }
        if (isOwner) {
            val secure by viewModel.secureScreen.collectAsState()
            SwitchRow(
                title = stringResource(R.string.hide_in_recents),
                checked = secure,
                onChecked = viewModel::setSecureScreen
            )
        }
        if (canManage) {
            val dueAlerts by viewModel.dueAlerts.collectAsState()
            val leadDays by viewModel.reminderLeadDays.collectAsState()
            val notifyPermission = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
            ) { }
            SwitchRow(
                title = stringResource(R.string.due_alerts),
                checked = dueAlerts,
                onChecked = { on ->
                    viewModel.setDueAlerts(on)
                    if (on && android.os.Build.VERSION.SDK_INT >= 33) {
                        notifyPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            )
            if (dueAlerts) {
                val ctx = androidx.compose.ui.platform.LocalContext.current
                DropDownField(
                    value = if (leadDays == 0) ctx.getString(R.string.lead_days_due_only)
                    else ctx.getString(R.string.lead_days_before, leadDays),
                    label = stringResource(R.string.reminder_lead_days),
                    options = com.bahikhata.app.feature.reminders.AutoReminderPolicy.ALLOWED_LEAD_DAYS,
                    optionLabel = { days ->
                        if (days == 0) ctx.getString(R.string.lead_days_due_only)
                        else ctx.getString(R.string.lead_days_before, days)
                    },
                    onSelect = viewModel::setReminderLeadDays,
                    modifier = Modifier.fillMaxWidth().testTag("reminder_lead_days")
                )
            }
        }
        if (isPinSet) {
            SettingsRow(
                title = stringResource(R.string.lock_now),
                value = "",
                onClick = onLockNow
            )
        }

        if (user.can(Permission.MANAGE_STAFF)) {
            SectionTitle(stringResource(R.string.staff))
            SettingsRow(
                title = stringResource(R.string.staff),
                value = "",
                onClick = onOpenStaff
            )
        }

        if (canManage) {
            SectionTitle(stringResource(R.string.business))
            SettingsRow(
                title = stringResource(R.string.business),
                value = "",
                onClick = onOpenBusinesses
            )
            SettingsRow(
                title = stringResource(R.string.upi_collect),
                value = "",
                onClick = onOpenUpi
            )
            SettingsRow(
                title = stringResource(R.string.backup),
                value = "",
                onClick = onOpenBackup
            )
            SettingsRow(
                title = stringResource(R.string.activity_log),
                value = "",
                onClick = onOpenAuditLog
            )
        }
        SettingsRow(
            title = stringResource(R.string.about),
            value = "",
            onClick = onOpenAbout
        )
    }
}

private fun monthName(month: Int): String {
    val months = DateFormatSymbols.getInstance().months
    return months.getOrNull(month - 1)?.replaceFirstChar { it.uppercase() } ?: month.toString()
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun SettingsRow(
    title: String,
    value: String,
    onClick: () -> Unit,
    testTag: String? = null
) {
    var cardModifier: Modifier = Modifier.fillMaxWidth()
    if (testTag != null) {
        cardModifier = cardModifier.testTag(testTag)
    }
    Card(modifier = cardModifier.clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    onChecked: (Boolean) -> Unit,
    testTag: String? = null
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            var switchModifier: Modifier = Modifier
            if (testTag != null) {
                switchModifier = switchModifier.testTag(testTag)
            }
            Switch(checked = checked, onCheckedChange = onChecked, modifier = switchModifier)
        }
    }
}

@Composable
private fun ThemeButton(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    if (selected) {
        androidx.compose.material3.Button(onClick = onClick, modifier = modifier) {
            Text(label)
        }
    } else {
        androidx.compose.material3.OutlinedButton(onClick = onClick, modifier = modifier) {
            Text(label)
        }
    }
}
