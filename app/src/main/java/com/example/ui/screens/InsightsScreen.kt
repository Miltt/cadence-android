package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.EntryStatus
import com.example.data.model.IncomeGroup
import com.example.data.model.RecurringEntry
import com.example.data.model.SubscriptionCategory
import com.example.domain.CashFlowMonthForecast
import com.example.domain.CategoryBreakdown
import com.example.domain.CurrencyConverter
import com.example.domain.IncomeGroupBreakdown
import com.example.domain.MonthForecast
import com.example.domain.RenewalCalculator
import com.example.ui.components.CadenceCard
import com.example.ui.components.ServiceAvatarBadge
import com.example.ui.theme.MonoChipTextStyle
import com.example.ui.theme.MonoMetricTextStyle
import java.time.YearMonth
import kotlin.math.roundToInt

@Composable
fun InsightsScreen(
    entries: List<RecurringEntry>,
    selectedCategory: SubscriptionCategory?,
    currencyCode: String,
    converter: CurrencyConverter,
    onSelectCategory: (SubscriptionCategory?) -> Unit,
    onOpenDetail: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentMonth = remember { YearMonth.now() }
    val active = remember(entries) { entries.filter { it.status == EntryStatus.ACTIVE } }
    val activeExpenses = remember(active) { active.filter { !it.isIncome } }
    val activeIncome = remember(active) { active.filter { it.isIncome } }
    val hasIncome = activeIncome.isNotEmpty()

    val categoryBreakdowns = remember(activeExpenses, currencyCode, converter) {
        RenewalCalculator.categoryBreakdown(activeExpenses, currencyCode, converter)
    }
    val cycleBreakdowns = remember(activeExpenses, currencyCode, converter) {
        RenewalCalculator.cycleBreakdown(activeExpenses, currencyCode, converter)
    }
    val incomeBreakdowns = remember(activeIncome, currentMonth, currencyCode, converter) {
        RenewalCalculator.incomeGroupBreakdown(activeIncome, currentMonth, currencyCode, converter)
    }
    val expenseForecast = remember(activeExpenses, currencyCode, converter) {
        RenewalCalculator.sixMonthForecast(
            entries = activeExpenses,
            targetCurrency = currencyCode,
            converter = converter
        )
    }
    val cashFlowForecast = remember(active, currencyCode, converter) {
        RenewalCalculator.sixMonthCashFlowForecast(
            entries = active,
            targetCurrency = currencyCode,
            converter = converter
        )
    }
    val totalMonthlyExpenseCents = remember(activeExpenses, currencyCode, converter) {
        activeExpenses.sumOf { RenewalCalculator.normalizedMonthlyCents(it, currencyCode, converter) }
    }
    val totalMonthlyIncomeCents = remember(activeIncome, currentMonth, currencyCode, converter) {
        activeIncome.sumOf {
            RenewalCalculator.normalizedMonthlyCents(it, currencyCode, converter) +
                RenewalCalculator.oneTimeInMonthCents(it, currentMonth, currencyCode, converter)
        }
    }
    val topSubscriptions = remember(activeExpenses, currencyCode, converter) {
        activeExpenses.sortedByDescending {
            RenewalCalculator.normalizedMonthlyCents(it, currencyCode, converter)
        }.take(5)
    }
    val topIncome = remember(activeIncome, currencyCode, converter) {
        activeIncome.sortedByDescending { entry ->
            if (entry.isOneTime) {
                RenewalCalculator.convertedEntryAmountCents(entry, currencyCode, converter)
            } else {
                RenewalCalculator.normalizedMonthlyCents(entry, currencyCode, converter)
            }
        }.take(5)
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .testTag("insights_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "insights_header") {
                Text(
                    text = stringResource(R.string.insights_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            if (active.isEmpty()) {
                item(key = "insights_empty") {
                    CadenceCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PieChart,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.insights_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                if (hasIncome) {
                    item(key = "cashflow_summary") {
                        CashFlowSummaryCard(
                            incomeCents = totalMonthlyIncomeCents,
                            expenseCents = totalMonthlyExpenseCents,
                            currencyCode = currencyCode
                        )
                    }

                    item(key = "cashflow_forecast_bars") {
                        SixMonthCashFlowForecastCard(
                            forecast = cashFlowForecast,
                            currencyCode = currencyCode
                        )
                    }

                    item(key = "income_group_breakdown") {
                        IncomeGroupBreakdownCard(
                            breakdowns = incomeBreakdowns,
                            currencyCode = currencyCode
                        )
                    }
                }

                if (activeExpenses.isNotEmpty()) {
                    item(key = "category_donut") {
                        CategoryDonutCard(
                            breakdowns = categoryBreakdowns,
                            selectedCategory = selectedCategory,
                            totalMonthlyCents = totalMonthlyExpenseCents,
                            currencyCode = currencyCode,
                            onSelectCategory = onSelectCategory
                        )
                    }

                    if (!hasIncome) {
                        item(key = "forecast_bars") {
                            SixMonthForecastCard(
                                forecast = expenseForecast,
                                currencyCode = currencyCode
                            )
                        }
                    }

                    item(key = "cycle_split") {
                        CadenceCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.insights_cycle_split),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val maxMonthly = totalMonthlyExpenseCents.coerceAtLeast(1L).toFloat()
                                cycleBreakdowns.forEach { item ->
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "${item.cycle.label} (${item.count})",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "${RenewalCalculator.formatCurrency(item.monthlyCents, currencyCode)}/mo",
                                                style = MonoMetricTextStyle,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { (item.monthlyCents / maxMonthly).coerceIn(0f, 1f) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(7.dp)
                                                .clip(RoundedCornerShape(999.dp)),
                                            color = MaterialTheme.colorScheme.secondary,
                                            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "top_header") {
                        Text(
                            text = stringResource(R.string.insights_top_subscriptions),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    items(
                        items = topSubscriptions,
                        key = { "top_${it.id}" }
                    ) { entry ->
                        val originalMonthlyCents = RenewalCalculator.normalizedMonthlyCents(entry)
                        val originalYearlyCents = RenewalCalculator.normalizedYearlyCents(entry)
                        val convertedMonthlyCents = RenewalCalculator.normalizedMonthlyCents(entry, currencyCode, converter)
                        val isForeign = !entry.currencyCode.equals(currencyCode, ignoreCase = true)
                        CadenceCard(
                            onClick = { onOpenDetail(entry.id) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ServiceAvatarBadge(
                                    name = entry.name,
                                    colorHex = entry.colorHex,
                                    size = 40.dp,
                                    logoUrl = entry.logoUrl,
                                    websiteUrl = entry.websiteUrl
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${RenewalCalculator.formatCurrency(originalYearlyCents, entry.currencyCode)} / year",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${RenewalCalculator.formatCurrency(convertedMonthlyCents, currencyCode)}/mo",
                                        style = MonoMetricTextStyle,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    if (isForeign) {
                                        Text(
                                            text = "${RenewalCalculator.formatCurrency(originalMonthlyCents, entry.currencyCode)}/mo",
                                            style = MonoChipTextStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (hasIncome) {
                    item(key = "top_income_header") {
                        Text(
                            text = stringResource(R.string.insights_top_income),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    items(
                        items = topIncome,
                        key = { "top_inc_${it.id}" }
                    ) { entry ->
                        val isForeign = !entry.currencyCode.equals(currencyCode, ignoreCase = true)
                        val displayPrimaryCents = if (entry.isOneTime) {
                            RenewalCalculator.convertedEntryAmountCents(entry, currencyCode, converter)
                        } else {
                            RenewalCalculator.normalizedMonthlyCents(entry, currencyCode, converter)
                        }
                        val displayOriginalCents = if (entry.isOneTime) {
                            entry.amountCents
                        } else {
                            RenewalCalculator.normalizedMonthlyCents(entry)
                        }
                        val suffix = if (entry.isOneTime) " one-off" else "/mo"
                        CadenceCard(
                            onClick = { onOpenDetail(entry.id) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ServiceAvatarBadge(
                                    name = entry.name,
                                    colorHex = entry.colorHex,
                                    size = 40.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = entry.displayCategoryLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "+${RenewalCalculator.formatCurrency(displayPrimaryCents, currencyCode)}$suffix",
                                        style = MonoMetricTextStyle,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (isForeign) {
                                        Text(
                                            text = "+${RenewalCalculator.formatCurrency(displayOriginalCents, entry.currencyCode)}$suffix",
                                            style = MonoChipTextStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CashFlowSummaryCard(
    incomeCents: Long,
    expenseCents: Long,
    currencyCode: String
) {
    val netCents = incomeCents - expenseCents
    val savingsRate = if (incomeCents > 0L) {
        ((netCents.toDouble() / incomeCents.toDouble()) * 100.0).roundToInt().coerceIn(-999, 100)
    } else {
        null
    }
    val expenseShare = if (incomeCents > 0L) {
        (expenseCents.toFloat() / incomeCents.toFloat()).coerceIn(0f, 1f)
    } else if (expenseCents > 0L) 1f else 0f

    CadenceCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.insights_cashflow_summary),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (savingsRate != null) {
                    Text(
                        text = "$savingsRate% saved",
                        style = MonoChipTextStyle,
                        color = if (savingsRate >= 0) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error
                    )
                }
            }

            Text(
                text = RenewalCalculator.formatSignedCurrency(netCents, currencyCode),
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = if (netCents >= 0L) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.error
            )

            LinearProgressIndicator(
                progress = { expenseShare },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = MaterialTheme.colorScheme.secondary,
                trackColor = MaterialTheme.colorScheme.primaryContainer
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Monthly Income (incl. one-offs)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "+${RenewalCalculator.formatCurrency(incomeCents, currencyCode)}",
                        style = MonoMetricTextStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Monthly Expenses",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "-${RenewalCalculator.formatCurrency(expenseCents, currencyCode)}",
                        style = MonoMetricTextStyle,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }
    }
}

@Composable
private fun IncomeGroupBreakdownCard(
    breakdowns: List<IncomeGroupBreakdown>,
    currencyCode: String
) {
    val maxCents = (breakdowns.maxOfOrNull { it.effectiveMonthCents } ?: 1L).coerceAtLeast(1L).toFloat()
    CadenceCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.insights_income_by_group),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            breakdowns.forEach { item ->
                val barColor = when (item.group) {
                    IncomeGroup.EARNED -> Color(0xFF2EE59D)
                    IncomeGroup.PORTFOLIO -> Color(0xFF38BDF8)
                    IncomeGroup.PASSIVE -> Color(0xFFA78BFA)
                    IncomeGroup.TRANSFERS -> Color(0xFFF59E0B)
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(barColor)
                            )
                            Text(
                                text = "${item.group.displayName} (${item.count})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "+${RenewalCalculator.formatCurrency(item.effectiveMonthCents, currencyCode)}",
                            style = MonoMetricTextStyle,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (item.effectiveMonthCents / maxCents).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = barColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                    if (item.oneTimeInMonthCents > 0L) {
                        Text(
                            text = "Includes ${RenewalCalculator.formatCurrency(item.oneTimeInMonthCents, currencyCode)} one-off this month",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SixMonthCashFlowForecastCard(
    forecast: List<CashFlowMonthForecast>,
    currencyCode: String
) {
    val maxCents = (forecast.maxOfOrNull { maxOf(it.incomeCents, it.expenseCents) } ?: 1L).coerceAtLeast(1L)
    val incomeColor = MaterialTheme.colorScheme.primary
    val expenseColor = MaterialTheme.colorScheme.secondary
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh

    CadenceCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.insights_cashflow_forecast),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(incomeColor)
                    )
                    Text(
                        text = "Income",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(expenseColor)
                    )
                    Text(
                        text = "Expenses",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                forecast.forEach { month ->
                    val incFraction = if (month.incomeCents > 0L) {
                        (month.incomeCents.toFloat() / maxCents.toFloat()).coerceIn(0.06f, 1f)
                    } else 0f
                    val expFraction = if (month.expenseCents > 0L) {
                        (month.expenseCents.toFloat() / maxCents.toFloat()).coerceIn(0.06f, 1f)
                    } else 0f

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = RenewalCalculator.formatCompactCurrency(month.netCents, currencyCode),
                            style = MonoChipTextStyle,
                            color = if (month.netCents >= 0L) incomeColor else MaterialTheme.colorScheme.error,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            val gap = 4.dp.toPx()
                            val pairWidth = (size.width * 0.78f).coerceAtMost(38.dp.toPx())
                            val barWidth = (pairWidth - gap) / 2f
                            val startX = (size.width - pairWidth) / 2f
                            val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())

                            // Income bar track + fill
                            drawRoundRect(
                                color = trackColor,
                                topLeft = Offset(startX, 0f),
                                size = Size(barWidth, size.height),
                                cornerRadius = radius
                            )
                            if (incFraction > 0f) {
                                val h = size.height * incFraction
                                drawRoundRect(
                                    color = incomeColor,
                                    topLeft = Offset(startX, size.height - h),
                                    size = Size(barWidth, h),
                                    cornerRadius = radius
                                )
                            }

                            // Expense bar track + fill
                            val expX = startX + barWidth + gap
                            drawRoundRect(
                                color = trackColor,
                                topLeft = Offset(expX, 0f),
                                size = Size(barWidth, size.height),
                                cornerRadius = radius
                            )
                            if (expFraction > 0f) {
                                val h = size.height * expFraction
                                drawRoundRect(
                                    color = expenseColor,
                                    topLeft = Offset(expX, size.height - h),
                                    size = Size(barWidth, h),
                                    cornerRadius = radius
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = month.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryDonutCard(
    breakdowns: List<CategoryBreakdown>,
    selectedCategory: SubscriptionCategory?,
    totalMonthlyCents: Long,
    currencyCode: String,
    onSelectCategory: (SubscriptionCategory?) -> Unit
) {
    val activeItem = breakdowns.firstOrNull { it.category == selectedCategory }
    val centerTitle = activeItem?.category?.displayName ?: "Monthly Total"
    val centerAmount = activeItem?.monthlyCents ?: totalMonthlyCents
    val centerSub = if (activeItem != null) {
        "${(activeItem.shareFraction * 100).roundToInt()}% • ${activeItem.count} plan(s)"
    } else {
        "${breakdowns.sumOf { it.count }} active plan(s)"
    }

    CadenceCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.insights_by_category),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp),
                contentAlignment = Alignment.Center
            ) {
                val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                Canvas(modifier = Modifier.size(184.dp)) {
                    val strokeWidth = 22.dp.toPx()
                    val inset = strokeWidth / 2f
                    val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                    val topLeft = Offset(inset, inset)

                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth)
                    )

                    var startAngle = -90f
                    val gapDegrees = if (breakdowns.size > 1) 4f else 0f
                    breakdowns.forEach { item ->
                        val sweep = (item.shareFraction * 360f - gapDegrees).coerceAtLeast(3f)
                        val isHighlighted = selectedCategory == null || selectedCategory == item.category
                        val sliceColor = Color(item.category.defaultColorHex).copy(
                            alpha = if (isHighlighted) 1f else 0.28f
                        )
                        drawArc(
                            color = sliceColor,
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(
                                width = if (selectedCategory == item.category) strokeWidth + 4.dp.toPx() else strokeWidth,
                                cap = StrokeCap.Round
                            )
                        )
                        startAngle += item.shareFraction * 360f
                    }
                }

                Column(
                    modifier = Modifier.widthIn(max = 124.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = centerTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = RenewalCalculator.formatCurrency(centerAmount, currencyCode),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = centerSub,
                        style = MonoChipTextStyle,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                breakdowns.forEach { item ->
                    val isSelected = selectedCategory == item.category
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.surfaceContainerHigh
                                else Color.Transparent
                            )
                            .clickable { onSelectCategory(item.category) }
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                            .testTag("insight_category_${item.category.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(item.category.defaultColorHex))
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = item.category.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${(item.shareFraction * 100).roundToInt()}%",
                            style = MonoChipTextStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = RenewalCalculator.formatCurrency(item.monthlyCents, currencyCode),
                            style = MonoMetricTextStyle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SixMonthForecastCard(
    forecast: List<MonthForecast>,
    currencyCode: String
) {
    val maxCents = (forecast.maxOfOrNull { it.totalCents } ?: 1L).coerceAtLeast(1L)
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh

    CadenceCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.insights_forecast),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                forecast.forEachIndexed { index, month ->
                    val fraction = (month.totalCents.toFloat() / maxCents.toFloat()).coerceIn(0.06f, 1f)
                    val isPeak = month.totalCents == maxCents && month.totalCents > 0L

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = RenewalCalculator.formatCompactCurrency(month.totalCents, currencyCode),
                            style = MonoChipTextStyle,
                            color = if (isPeak) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            val barWidth = (size.width * 0.62f).coerceAtMost(36.dp.toPx())
                            val left = (size.width - barWidth) / 2f
                            val radius = CornerRadius(10.dp.toPx(), 10.dp.toPx())

                            drawRoundRect(
                                color = trackColor,
                                topLeft = Offset(left, 0f),
                                size = Size(barWidth, size.height),
                                cornerRadius = radius
                            )

                            val fillHeight = size.height * fraction
                            drawRoundRect(
                                color = if (index == 0 || isPeak) primaryColor else secondaryColor.copy(alpha = 0.72f),
                                topLeft = Offset(left, size.height - fillHeight),
                                size = Size(barWidth, fillHeight),
                                cornerRadius = radius
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = month.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
