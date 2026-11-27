package com.bahikhata.app.core.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.bahikhata.app.R
import com.bahikhata.app.core.util.CurrencyFormatter
import com.bahikhata.app.core.util.DateUtils
import com.bahikhata.app.core.util.Money

@Composable
fun AmountText(
    paise: Long,
    modifier: Modifier = Modifier,
    positiveIsGood: Boolean = false,
    color: Color? = null,
    currencyCode: String = "INR"
) {
    val resolved = color ?: when {
        paise == 0L -> MaterialTheme.colorScheme.onSurfaceVariant
        paise > 0L && positiveIsGood -> BahiEmerald
        paise > 0L -> MaterialTheme.colorScheme.primary
        else -> BahiError
    }
    Text(
        text = CurrencyFormatter.format(paise, currencyCode),
        modifier = modifier,
        color = resolved,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
fun MoneyAmountText(
    money: Money,
    modifier: Modifier = Modifier
) {
    AmountText(paise = money.paise, modifier = modifier)
}

@Composable
fun SummaryCard(
    title: String,
    amountPaise: Long,
    modifier: Modifier = Modifier,
    currencyCode: String = "INR"
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AmountText(paise = amountPaise, currencyCode = currencyCode)
        }
    }
}

@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CircularProgressIndicator()
        Text(text = stringResource(R.string.loading))
    }
}

@Composable
fun EmptyState(
    message: String = stringResource(R.string.no_data),
    modifier: Modifier = Modifier
) {
    Text(
        text = message,
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
fun ErrorState(
    message: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = message,
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.error
    )
}

/** Date picker field: read-only text with a native DatePickerDialog. */
@Composable
fun DateField(
    label: String,
    millis: Long,
    onPick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    pattern: String = "dd MMM yyyy"
) {
    val context = LocalContext.current
    val calendar = remember(millis) {
        java.util.Calendar.getInstance().apply { timeInMillis = millis }
    }
    OutlinedTextField(
        value = DateUtils.formatDay(millis, pattern = pattern),
        onValueChange = {},
        readOnly = true,
        label = { Text(label) },
        trailingIcon = {
            IconButton(onClick = {
                android.app.DatePickerDialog(
                    context,
                    { _, year, month, day ->
                        calendar.set(
                            year, month, day,
                            calendar.get(java.util.Calendar.HOUR_OF_DAY),
                            calendar.get(java.util.Calendar.MINUTE)
                        )
                        onPick(calendar.timeInMillis)
                    },
                    calendar.get(java.util.Calendar.YEAR),
                    calendar.get(java.util.Calendar.MONTH),
                    calendar.get(java.util.Calendar.DAY_OF_MONTH)
                ).show()
            }) {
                Icon(Icons.Filled.DateRange, contentDescription = null)
            }
        },
        modifier = modifier.fillMaxWidth()
    )
}

/** Read-only text field with a stable DropdownMenu (works across M3 versions). */
@Composable
fun <T> DropDownField(
    value: String,
    label: String,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    supportingText: String? = null
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            enabled = enabled,
            supportingText = supportingText?.let { { Text(it) } },
            trailingIcon = {
                IconButton(onClick = { expanded = !expanded }, enabled = enabled) {
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = label)
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        DropdownMenu(
            expanded = expanded && enabled,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    }
                )
            }
        }
    }
}
