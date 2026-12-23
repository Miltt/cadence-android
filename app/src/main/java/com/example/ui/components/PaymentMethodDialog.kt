package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.PaymentMethodType
import com.example.data.model.SavedPaymentMethod
import com.example.ui.theme.MonoChipTextStyle

fun paymentMethodIcon(type: PaymentMethodType): ImageVector = when (type) {
    PaymentMethodType.CARD -> Icons.Default.CreditCard
    PaymentMethodType.IBAN_SEPA -> Icons.Default.AccountBalance
    PaymentMethodType.DIGITAL_WALLET -> Icons.Default.AccountBalanceWallet
    PaymentMethodType.BNPL_INVOICE -> Icons.Default.ReceiptLong
    PaymentMethodType.CASH -> Icons.Default.Payments
    PaymentMethodType.DEPOSIT_ACCOUNT -> Icons.Default.Savings
    PaymentMethodType.BROKERAGE -> Icons.Default.ShowChart
    PaymentMethodType.OTHER -> Icons.Default.Wallet
}

@Composable
fun PaymentMethodDialog(
    existing: SavedPaymentMethod?,
    onSave: (SavedPaymentMethod) -> Unit,
    onDelete: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val isEditing = existing != null
    var selectedType by remember(existing) { mutableStateOf(existing?.type ?: PaymentMethodType.CARD) }
    var institutionName by remember(existing) { mutableStateOf(existing?.institutionName.orEmpty()) }
    var accountLabel by remember(existing) { mutableStateOf(existing?.accountLabel.orEmpty()) }
    var last4 by remember(existing) { mutableStateOf(existing?.last4.orEmpty()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val previewMethod = remember(selectedType, institutionName, accountLabel, last4, existing) {
        SavedPaymentMethod(
            id = existing?.id ?: "",
            type = selectedType,
            institutionName = institutionName,
            accountLabel = accountLabel,
            last4 = last4
        )
    }

    val primaryFieldLabel = when (selectedType) {
        PaymentMethodType.CARD -> "Bank / issuer name"
        PaymentMethodType.IBAN_SEPA -> "Bank name"
        PaymentMethodType.DIGITAL_WALLET -> "Wallet provider"
        PaymentMethodType.BNPL_INVOICE -> "Provider / label"
        PaymentMethodType.CASH -> "Wallet / label (optional)"
        PaymentMethodType.DEPOSIT_ACCOUNT -> "Bank name"
        PaymentMethodType.BROKERAGE -> "Brokerage name"
        PaymentMethodType.OTHER -> "Name / label"
    }

    val primaryFieldHint = when (selectedType) {
        PaymentMethodType.CARD -> "e.g. ING, DKB, Sparkasse"
        PaymentMethodType.IBAN_SEPA -> "e.g. DKB, N26, Sparkasse"
        PaymentMethodType.DIGITAL_WALLET -> "e.g. PayPal, Apple Pay"
        PaymentMethodType.BNPL_INVOICE -> "e.g. Klarna, Kauf auf Rechnung"
        PaymentMethodType.CASH -> "e.g. Cash, EUR Wallet"
        PaymentMethodType.DEPOSIT_ACCOUNT -> "e.g. N26, ING, Deutsche Bank"
        PaymentMethodType.BROKERAGE -> "e.g. Trade Republic, Scalable Capital"
        PaymentMethodType.OTHER -> "e.g. Voucher, Company card"
    }

    val showSecondaryLabel = selectedType != PaymentMethodType.CASH
    val secondaryLabelTitle = when (selectedType) {
        PaymentMethodType.CARD -> "Card network / nickname (optional)"
        PaymentMethodType.IBAN_SEPA -> "Account label (optional)"
        PaymentMethodType.DIGITAL_WALLET -> "Linked bank or card (optional)"
        PaymentMethodType.BNPL_INVOICE -> "Note / account (optional)"
        PaymentMethodType.DEPOSIT_ACCOUNT -> "Account name (optional)"
        PaymentMethodType.BROKERAGE -> "Portfolio / account (optional)"
        PaymentMethodType.OTHER -> "Details (optional)"
        PaymentMethodType.CASH -> ""
    }

    val secondaryLabelHint = when (selectedType) {
        PaymentMethodType.CARD -> "e.g. Visa, girocard, Travel"
        PaymentMethodType.IBAN_SEPA -> "e.g. Girokonto, Joint"
        PaymentMethodType.DIGITAL_WALLET -> "e.g. ING Visa, Checking"
        PaymentMethodType.BNPL_INVOICE -> "e.g. Pay in 30 days"
        PaymentMethodType.DEPOSIT_ACCOUNT -> "e.g. Checking, Salary"
        PaymentMethodType.BROKERAGE -> "e.g. ETF Portfolio, Depot"
        PaymentMethodType.OTHER -> "Optional short note"
        PaymentMethodType.CASH -> ""
    }

    val showLast4 = selectedType == PaymentMethodType.CARD ||
        selectedType == PaymentMethodType.IBAN_SEPA ||
        selectedType == PaymentMethodType.DEPOSIT_ACCOUNT ||
        selectedType == PaymentMethodType.BROKERAGE

    val last4Label = when (selectedType) {
        PaymentMethodType.CARD -> "Last 4 digits (optional)"
        PaymentMethodType.IBAN_SEPA -> "Last 4 of IBAN (optional)"
        PaymentMethodType.DEPOSIT_ACCOUNT -> "Last 4 digits (optional)"
        PaymentMethodType.BROKERAGE -> "Last 4 of account (optional)"
        else -> ""
    }

    val quickPrimaryPresets = remember(selectedType) {
        when (selectedType) {
            PaymentMethodType.DIGITAL_WALLET -> PaymentMethodType.walletPresets
            PaymentMethodType.BNPL_INVOICE -> PaymentMethodType.bnplPresets
            else -> emptyList()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(
                    if (isEditing) R.string.settings_pm_edit_title
                    else R.string.settings_pm_add_title
                ),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Type",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PaymentMethodType.entries, key = { it.name }) { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = {
                                selectedType = type
                                validationError = null
                            },
                            label = { Text(type.displayName) },
                            leadingIcon = {
                                Icon(
                                    imageVector = paymentMethodIcon(type),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("pm_type_${type.name.lowercase()}")
                        )
                    }
                }

                if (quickPrimaryPresets.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(quickPrimaryPresets, key = { it }) { preset ->
                            FilterChip(
                                selected = institutionName.equals(preset, ignoreCase = true),
                                onClick = {
                                    institutionName = preset
                                    validationError = null
                                },
                                label = { Text(preset) },
                                modifier = Modifier.testTag("pm_preset_${preset.lowercase().replace(" ", "_")}")
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = institutionName,
                    onValueChange = {
                        institutionName = it
                        validationError = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pm_institution_input"),
                    label = { Text(primaryFieldLabel) },
                    placeholder = { Text(primaryFieldHint) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = RoundedCornerShape(12.dp)
                )

                if (selectedType == PaymentMethodType.CARD) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(PaymentMethodType.cardNetworkPresets, key = { it }) { net ->
                            FilterChip(
                                selected = accountLabel.equals(net, ignoreCase = true),
                                onClick = {
                                    accountLabel = if (accountLabel.equals(net, ignoreCase = true)) "" else net
                                },
                                label = { Text(net) },
                                modifier = Modifier.testTag("pm_network_${net.lowercase()}")
                            )
                        }
                    }
                }

                if (showSecondaryLabel) {
                    OutlinedTextField(
                        value = accountLabel,
                        onValueChange = {
                            accountLabel = it
                            validationError = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pm_label_input"),
                        label = { Text(secondaryLabelTitle) },
                        placeholder = { Text(secondaryLabelHint) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        shape = RoundedCornerShape(12.dp)
                    )
                }

                if (showLast4) {
                    OutlinedTextField(
                        value = last4,
                        onValueChange = { input ->
                            last4 = input.filter { it.isDigit() }.take(4)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pm_last4_input"),
                        label = { Text(last4Label) },
                        placeholder = { Text("4242") },
                        prefix = { Text("•• ") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp)
                    )
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = paymentMethodIcon(selectedType),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Saved label preview",
                                style = MonoChipTextStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = previewMethod.formattedLabel,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("pm_preview_label")
                            )
                        }
                    }
                }

                if (isEditing && onDelete != null && existing != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    OutlinedButton(
                        onClick = { onDelete(existing.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pm_delete_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.detail_delete))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val hasAnyInput = institutionName.isNotBlank() ||
                        accountLabel.isNotBlank() ||
                        last4.isNotBlank()
                    if (selectedType != PaymentMethodType.CASH && !hasAnyInput) {
                        validationError = "Enter at least a bank, provider, or label."
                        return@Button
                    }
                    val toSave = if (existing != null) {
                        existing.copy(
                            type = selectedType,
                            institutionName = institutionName.trim(),
                            accountLabel = accountLabel.trim(),
                            last4 = last4
                        )
                    } else {
                        SavedPaymentMethod(
                            type = selectedType,
                            institutionName = institutionName.trim(),
                            accountLabel = accountLabel.trim(),
                            last4 = last4
                        )
                    }
                    onSave(toSave)
                },
                modifier = Modifier.testTag("pm_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("pm_cancel_button")
            ) {
                Text("Cancel")
            }
        }
    )
}
