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
import com.example.data.model.RecurringEntry
import com.example.data.model.SubscriptionCategory
import com.example.domain.CategoryBreakdown
import com.example.domain.CurrencyConverter
import com.example.domain.MonthForecast
import com.example.domain.RenewalCalculator
import com.example.ui.components.CadenceCard
import com.example.ui.components.ServiceAvatarBadge
import com.example.ui.theme.MonoChipTextStyle
import com.example.ui.theme.MonoMetricTextStyle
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
    val active = remember(entries) { entries.filter { it.status == EntryStatus.ACTIVE } }
    val categoryBreakdowns = remember(active, currencyCode, converter) {
        RenewalCalculator.categoryBreakdown(active, currencyCode, converter)
    }
    val cycleBreakdowns = remember(active, currencyCode, converter) {
        RenewalCalculator.cycleBreakdown(active, currencyCode, converter)
    }
    val forecast = remember(active, currencyCode, converter) {
        RenewalCalculator.sixMonthForecast(
            entries = active,
            targetCurrency = currencyCode,
            converter = converter
        )
    }
    val totalMonthlyCents = remember(active, currencyCode, converter) {
        active.sumOf { RenewalCalculator.normalizedMonthlyCents(it, currencyCode, converter) }
    }
    val topSubscriptions = remember(active, currencyCode, converter) {
        active.sortedByDescending {
            RenewalCalculator.normalizedMonthlyCents(it, currencyCode, converter)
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
                item(key = "category_donut") {
                    CategoryDonutCard(
                        breakdowns = categoryBreakdowns,
                        selectedCategory = selectedCategory,
                        totalMonthlyCents = totalMonthlyCents,
                        currencyCode = currencyCode,
                        onSelectCategory = onSelectCategory
                    )
                }

                item(key = "forecast_bars") {
                    SixMonthForecastCard(
                        forecast = forecast,
                        currencyCode = currencyCode
                    )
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
                            val maxMonthly = totalMonthlyCents.coerceAtLeast(1L).toFloat()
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
                                    color = MaterialTheme.colorScheme.primary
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
