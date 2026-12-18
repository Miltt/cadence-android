package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.catalog.ServiceLogoHelper
import com.example.data.model.EntryStatus
import com.example.data.model.RecurringEntry
import com.example.domain.CurrencyCatalog
import com.example.domain.CurrencyConverter
import com.example.domain.RenewalCalculator
import com.example.ui.components.CadenceCard
import com.example.ui.components.CountdownPill
import com.example.ui.components.ServiceAvatarBadge
import com.example.ui.theme.MonoChipTextStyle
import com.example.ui.theme.MonoMetricTextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionDetailScreen(
    entry: RecurringEntry?,
    mainCurrency: String,
    converter: CurrencyConverter,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onMarkPaid: (RecurringEntry) -> Unit,
    onConvertTrial: (RecurringEntry) -> Unit,
    onTogglePause: (RecurringEntry) -> Unit,
    onDelete: (RecurringEntry) -> Unit
) {
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.detail_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Navigate back"
                        )
                    }
                },
                actions = {
                    if (entry != null) {
                        IconButton(
                            onClick = { onEdit(entry.id) },
                            modifier = Modifier.testTag("detail_edit_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = stringResource(R.string.detail_edit)
                            )
                        }
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.testTag("detail_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = stringResource(R.string.detail_delete),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        if (entry == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Subscription not found",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Scaffold
        }

        val context = LocalContext.current
        val normalizedWebsite = remember(entry.websiteUrl) {
            ServiceLogoHelper.normalizeWebsiteUrl(entry.websiteUrl)
        }
        val websiteHost = remember(normalizedWebsite) {
            ServiceLogoHelper.extractHost(normalizedWebsite)
        }
        val openWebsite: () -> Unit = {
            if (normalizedWebsite.isNotEmpty()) {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(normalizedWebsite)))
                }
            }
        }

        val isPaused = entry.status == EntryStatus.PAUSED
        val isForeignCurrency = !entry.currencyCode.equals(mainCurrency, ignoreCase = true)
        val nextDate = RenewalCalculator.nextUpcomingDate(entry)
        val daysUntil = RenewalCalculator.daysUntilNextCharge(entry)
        val countdown = RenewalCalculator.formatCountdownLabel(daysUntil, entry.isFreeTrial)
        val cycleProgress = RenewalCalculator.cycleProgressFraction(entry)
        val monthlyEquiv = RenewalCalculator.normalizedMonthlyCents(entry)
        val yearlyImpact = RenewalCalculator.normalizedYearlyCents(entry)
        val convertedAmount = converter.convertCents(entry.amountCents, entry.currencyCode, mainCurrency)
        val convertedMonthly = RenewalCalculator.normalizedMonthlyCents(entry, mainCurrency, converter)
        val convertedYearly = RenewalCalculator.normalizedYearlyCents(entry, mainCurrency, converter)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item(key = "hero") {
                    CadenceCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier.size(112.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                val accent = Color(entry.colorHex)
                                val track = MaterialTheme.colorScheme.surfaceContainerHigh
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val stroke = 8.dp.toPx()
                                    drawArc(
                                        color = track,
                                        startAngle = 0f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        style = Stroke(width = stroke)
                                    )
                                    if (!isPaused) {
                                        drawArc(
                                            color = accent,
                                            startAngle = -90f,
                                            sweepAngle = (cycleProgress * 360f).coerceIn(12f, 360f),
                                            useCenter = false,
                                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                                        )
                                    }
                                }
                                ServiceAvatarBadge(
                                    name = entry.name,
                                    colorHex = entry.colorHex,
                                    size = 64.dp,
                                    logoUrl = entry.logoUrl,
                                    websiteUrl = entry.websiteUrl
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Text(
                                text = entry.name,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = entry.category.displayName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = "${RenewalCalculator.formatCurrency(entry.amountCents, entry.currencyCode)} ${entry.billingCycle.shortLabel}",
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (isForeignCurrency) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "≈ ${RenewalCalculator.formatCurrency(convertedAmount, mainCurrency)} ${entry.billingCycle.shortLabel} in $mainCurrency",
                                    style = MonoMetricTextStyle,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            CountdownPill(
                                label = countdown,
                                daysUntil = daysUntil,
                                isTrial = entry.isFreeTrial,
                                isPaused = isPaused
                            )
                        }
                    }
                }

                item(key = "impact_metrics") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CadenceCard(modifier = Modifier.weight(1f)) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = stringResource(R.string.detail_monthly_equiv),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = RenewalCalculator.formatCurrency(monthlyEquiv, entry.currencyCode),
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (isForeignCurrency) {
                                    Text(
                                        text = "≈ ${RenewalCalculator.formatCurrency(convertedMonthly, mainCurrency)}",
                                        style = MonoChipTextStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        CadenceCard(modifier = Modifier.weight(1f)) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = stringResource(R.string.detail_annual_impact),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = RenewalCalculator.formatCurrency(yearlyImpact, entry.currencyCode),
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (isForeignCurrency) {
                                    Text(
                                        text = "≈ ${RenewalCalculator.formatCurrency(convertedYearly, mainCurrency)}",
                                        style = MonoChipTextStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "actions") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                if (entry.isFreeTrial) onConvertTrial(entry) else onMarkPaid(entry)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("detail_primary_action_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(imageVector = Icons.Default.CheckCircle, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(
                                    if (entry.isFreeTrial) R.string.detail_convert_trial
                                    else R.string.detail_mark_paid
                                )
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onTogglePause(entry) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("detail_pause_resume_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPaused) Icons.Default.PlayCircleOutline
                                    else Icons.Default.PauseCircleOutline,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(
                                        if (isPaused) R.string.detail_resume else R.string.detail_pause
                                    )
                                )
                            }

                            if (normalizedWebsite.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = openWebsite,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("detail_open_website_button"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = null
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.detail_open_website),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "metadata_card") {
                    CadenceCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            DetailKeyValueRow(
                                label = stringResource(
                                    if (entry.isFreeTrial) R.string.detail_trial_ends
                                    else R.string.detail_next_charge
                                ),
                                value = RenewalCalculator.formatFullDate(nextDate)
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DetailKeyValueRow(
                                label = stringResource(R.string.editor_billing_cycle),
                                value = if (entry.billingCycle.name == "CUSTOM_DAYS") {
                                    "Every ${entry.customCycleDays} days"
                                } else {
                                    entry.billingCycle.label
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DetailKeyValueRow(
                                label = stringResource(R.string.detail_currency),
                                value = buildString {
                                    append("${entry.currencyCode} (${CurrencyCatalog.symbolFor(entry.currencyCode)})")
                                    if (isForeignCurrency) {
                                        converter.rateBetween(entry.currencyCode, mainCurrency)?.let { rate ->
                                            append(" • 1 = ${RenewalCalculator.formatExchangeRate(rate)} $mainCurrency")
                                        }
                                    }
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DetailKeyValueRow(
                                label = stringResource(R.string.detail_reminder),
                                value = if (!entry.remindersEnabled) {
                                    "Alerts off"
                                } else if (entry.reminderDaysBefore == 0) {
                                    "On renewal day"
                                } else {
                                    "${entry.reminderDaysBefore} day(s) before"
                                }
                            )
                            if (normalizedWebsite.isNotEmpty()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = openWebsite)
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.detail_website),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = websiteHost ?: normalizedWebsite,
                                            style = MonoMetricTextStyle,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                            contentDescription = stringResource(R.string.detail_open_website),
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                            if (entry.paymentMethodLabel.isNotBlank()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                DetailKeyValueRow(
                                    label = stringResource(R.string.detail_payment),
                                    value = entry.paymentMethodLabel
                                )
                            }
                            if (entry.notes.isNotBlank()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = stringResource(R.string.detail_notes),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = entry.notes,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && entry != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Remove ${entry.name}?") },
            text = { Text("This removes ${entry.name} from your active commitments and syncs the removal on your next Drive backup.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(entry)
                    }
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DetailKeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MonoMetricTextStyle,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
