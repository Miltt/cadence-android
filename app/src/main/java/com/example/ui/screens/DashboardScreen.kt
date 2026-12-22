package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.EntryStatus
import com.example.data.model.RecurringEntry
import com.example.domain.CurrencyConverter
import com.example.domain.RenewalCalculator
import com.example.ui.DashboardUiState
import com.example.ui.FlowFilter
import com.example.ui.SubscriptionFilter
import com.example.ui.SubscriptionSort
import com.example.ui.SummaryPeriod
import com.example.ui.components.CadenceCard
import com.example.ui.components.CountdownPill
import com.example.ui.components.ServiceAvatarBadge
import com.example.ui.theme.MonoChipTextStyle
import com.example.ui.theme.MonoMetricTextStyle

@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    onSelectSummaryPeriod: (SummaryPeriod) -> Unit,
    onSelectFlowFilter: (FlowFilter) -> Unit,
    onSelectFilter: (SubscriptionFilter) -> Unit,
    onSelectSort: (SubscriptionSort) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onOpenDetail: (Long) -> Unit,
    onAddSubscription: () -> Unit,
    onRestoreFromDrive: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchExpanded by remember { mutableStateOf(false) }
    var filterMenuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    val hasActiveFilter = uiState.flowFilter != FlowFilter.ALL || uiState.filter != SubscriptionFilter.ALL

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        if (uiState.allSubscriptions.isEmpty()) {
            EmptyDashboardState(
                onAddSubscription = onAddSubscription,
                onRestoreFromDrive = onRestoreFromDrive,
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize()
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .testTag("subscriptions_list"),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.dashboard_title),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            val headerSubtitle = buildString {
                                if (uiState.hasIncome) {
                                    append("${uiState.expenseCount} expense(s) • ${uiState.incomeCount} income")
                                } else {
                                    append("${uiState.activeCount} active")
                                }
                                if (uiState.trialCount > 0) {
                                    append(" • ${uiState.trialCount} trial(s)")
                                }
                            }
                            Text(
                                text = headerSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    searchExpanded = !searchExpanded
                                    if (!searchExpanded) onSearchQueryChange("")
                                },
                                modifier = Modifier.testTag("toggle_search_button")
                            ) {
                                Icon(
                                    imageVector = if (searchExpanded) Icons.Default.Close else Icons.Default.Search,
                                    contentDescription = "Search subscriptions",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Box {
                                IconButton(
                                    onClick = { filterMenuExpanded = true },
                                    modifier = Modifier.testTag("filter_menu_button")
                                ) {
                                    Box {
                                        Icon(
                                            imageVector = Icons.Default.FilterList,
                                            contentDescription = "Filter entries",
                                            tint = if (hasActiveFilter) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                        if (hasActiveFilter) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .align(Alignment.TopEnd)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary)
                                            )
                                        }
                                    }
                                }
                                DropdownMenu(
                                    expanded = filterMenuExpanded,
                                    onDismissRequest = { filterMenuExpanded = false }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Type",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (hasActiveFilter) {
                                            TextButton(
                                                onClick = {
                                                    onSelectFlowFilter(FlowFilter.ALL)
                                                    onSelectFilter(SubscriptionFilter.ALL)
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                modifier = Modifier.testTag("filter_menu_reset_button")
                                            ) {
                                                Text(
                                                    text = "Reset",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        }
                                    }
                                    FlowFilter.entries.forEach { flow ->
                                        val selected = uiState.flowFilter == flow
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = flow.label,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (selected) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    }
                                                )
                                            },
                                            trailingIcon = if (selected) {
                                                {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            } else null,
                                            onClick = { onSelectFlowFilter(flow) },
                                            modifier = Modifier.testTag("flow_filter_chip_${flow.name.lowercase()}")
                                        )
                                    }

                                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                                    Text(
                                        text = "Status",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                    )
                                    val statusFilters = remember(uiState.flowFilter) {
                                        if (uiState.flowFilter == FlowFilter.INCOME) {
                                            SubscriptionFilter.entries.filter { it != SubscriptionFilter.TRIALS }
                                        } else {
                                            SubscriptionFilter.entries
                                        }
                                    }
                                    statusFilters.forEach { filter ->
                                        val selected = uiState.filter == filter
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = filter.label,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (selected) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    }
                                                )
                                            },
                                            trailingIcon = if (selected) {
                                                {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            } else null,
                                            onClick = { onSelectFilter(filter) },
                                            modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}")
                                        )
                                    }
                                }
                            }
                            Box {
                                IconButton(
                                    onClick = { sortMenuExpanded = true },
                                    modifier = Modifier.testTag("sort_menu_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Sort,
                                        contentDescription = "Sort subscriptions",
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                DropdownMenu(
                                    expanded = sortMenuExpanded,
                                    onDismissRequest = { sortMenuExpanded = false }
                                ) {
                                    SubscriptionSort.entries.forEach { sortOption ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = sortOption.label,
                                                    fontWeight = if (sortOption == uiState.sort) {
                                                        FontWeight.Bold
                                                    } else {
                                                        FontWeight.Normal
                                                    }
                                                )
                                            },
                                            onClick = {
                                                onSelectSort(sortOption)
                                                sortMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "search_bar") {
                    AnimatedVisibility(visible = searchExpanded) {
                        OutlinedTextField(
                            value = uiState.searchQuery,
                            onValueChange = onSearchQueryChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("search_subscriptions_input"),
                            placeholder = { Text(stringResource(R.string.dashboard_search_hint)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null
                                )
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                            )
                        )
                    }
                }

                item(key = "hero_summary") {
                    HeroSpendingCard(
                        uiState = uiState,
                        onSelectSummaryPeriod = onSelectSummaryPeriod
                    )
                }

                if (uiState.dueSoonSubscriptions.isNotEmpty()) {
                    item(key = "due_soon_section") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.dashboard_due_soon),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(
                                    items = uiState.dueSoonSubscriptions,
                                    key = { "due_${it.id}" }
                                ) { entry ->
                                    DueSoonMiniCard(
                                        entry = entry,
                                        mainCurrency = uiState.currencyCode,
                                        converter = uiState.converter,
                                        onClick = { onOpenDetail(entry.id) }
                                    )
                                }
                            }
                        }
                    }
                }

                if (uiState.filteredSubscriptions.isEmpty()) {
                    item(key = "no_filter_matches") {
                        CadenceCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.EventRepeat,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = when (uiState.flowFilter) {
                                        FlowFilter.INCOME -> "No income entries match this filter"
                                        FlowFilter.EXPENSES -> "No subscriptions match this filter"
                                        FlowFilter.ALL -> "No entries match this filter"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (hasActiveFilter) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    TextButton(
                                        onClick = {
                                            onSelectFlowFilter(FlowFilter.ALL)
                                            onSelectFilter(SubscriptionFilter.ALL)
                                        },
                                        modifier = Modifier.testTag("clear_filters_button")
                                    ) {
                                        Text("Clear filters")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(
                        items = uiState.filteredSubscriptions,
                        key = { it.id }
                    ) { entry ->
                        SubscriptionListCard(
                            entry = entry,
                            mainCurrency = uiState.currencyCode,
                            converter = uiState.converter,
                            onClick = { onOpenDetail(entry.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroSpendingCard(
    uiState: DashboardUiState,
    onSelectSummaryPeriod: (SummaryPeriod) -> Unit
) {
    val primaryGlow = MaterialTheme.colorScheme.primary
    val secondaryGlow = MaterialTheme.colorScheme.secondary
    val baseCard = MaterialTheme.colorScheme.surfaceContainer

    val showNetMode = uiState.hasIncome && uiState.flowFilter == FlowFilter.ALL
    val showIncomeMode = uiState.flowFilter == FlowFilter.INCOME

    val displayedAmountCents = when {
        showNetMode -> when (uiState.summaryPeriod) {
            SummaryPeriod.MONTHLY -> uiState.netMonthlyCents
            SummaryPeriod.YEARLY -> uiState.netYearlyCents
            SummaryPeriod.REMAINING_MONTH -> uiState.netRemainingMonthCents
        }
        showIncomeMode -> when (uiState.summaryPeriod) {
            SummaryPeriod.MONTHLY -> uiState.incomeMonthlyCents
            SummaryPeriod.YEARLY -> uiState.incomeYearlyCents
            SummaryPeriod.REMAINING_MONTH -> uiState.incomeRemainingMonthCents
        }
        else -> when (uiState.summaryPeriod) {
            SummaryPeriod.MONTHLY -> uiState.expenseMonthlyCents
            SummaryPeriod.YEARLY -> uiState.expenseYearlyCents
            SummaryPeriod.REMAINING_MONTH -> uiState.expenseRemainingMonthCents
        }
    }

    val periodIncomeCents = when (uiState.summaryPeriod) {
        SummaryPeriod.MONTHLY -> uiState.incomeMonthlyCents
        SummaryPeriod.YEARLY -> uiState.incomeYearlyCents
        SummaryPeriod.REMAINING_MONTH -> uiState.incomeRemainingMonthCents
    }
    val periodExpenseCents = when (uiState.summaryPeriod) {
        SummaryPeriod.MONTHLY -> uiState.expenseMonthlyCents
        SummaryPeriod.YEARLY -> uiState.expenseYearlyCents
        SummaryPeriod.REMAINING_MONTH -> uiState.expenseRemainingMonthCents
    }

    val baseCaption = when {
        showNetMode -> when (uiState.summaryPeriod) {
            SummaryPeriod.MONTHLY -> "Net monthly cash flow (incl. one-offs)"
            SummaryPeriod.YEARLY -> "Projected net cash flow this year"
            SummaryPeriod.REMAINING_MONTH -> "Net cash flow left this month"
        }
        showIncomeMode -> when (uiState.summaryPeriod) {
            SummaryPeriod.MONTHLY -> "Monthly income (incl. this month's payouts)"
            SummaryPeriod.YEARLY -> "Projected income this year"
            SummaryPeriod.REMAINING_MONTH -> "Income expected through month end"
        }
        else -> when (uiState.summaryPeriod) {
            SummaryPeriod.MONTHLY -> "Normalized monthly commitment"
            SummaryPeriod.YEARLY -> "Projected 12-month total"
            SummaryPeriod.REMAINING_MONTH -> "Due from today to month end"
        }
    }
    val caption = if (uiState.hasMixedCurrencies) {
        "$baseCaption • Converted to ${uiState.currencyCode}"
    } else {
        baseCaption
    }

    val heroAmountColor = when {
        showNetMode && displayedAmountCents > 0L -> MaterialTheme.colorScheme.primary
        showNetMode && displayedAmountCents < 0L -> MaterialTheme.colorScheme.error
        showIncomeMode && displayedAmountCents > 0L -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large),
        color = baseCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(primaryGlow.copy(alpha = 0.18f), Color.Transparent),
                            center = Offset(size.width * 0.88f, size.height * 0.12f),
                            radius = size.width * 0.72f
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(secondaryGlow.copy(alpha = 0.12f), Color.Transparent),
                            center = Offset(size.width * 0.12f, size.height * 0.92f),
                            radius = size.width * 0.65f
                        )
                    )
                }
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SummaryPeriod.entries.forEach { period ->
                    val selected = period == uiState.summaryPeriod
                    Surface(
                        onClick = { onSelectSummaryPeriod(period) },
                        modifier = Modifier.testTag("period_toggle_${period.name.lowercase()}"),
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                    ) {
                        Text(
                            text = period.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            AnimatedContent(
                targetState = Triple(displayedAmountCents, showNetMode, showIncomeMode),
                label = "hero_total_anim"
            ) { (cents, netMode, incomeMode) ->
                val text = when {
                    netMode -> RenewalCalculator.formatSignedCurrency(cents, uiState.currencyCode)
                    incomeMode && cents > 0L -> "+${RenewalCalculator.formatCurrency(cents, uiState.currencyCode)}"
                    else -> RenewalCalculator.formatCurrency(cents, uiState.currencyCode)
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.displayMedium,
                    color = heroAmountColor,
                    modifier = Modifier.testTag("hero_total_amount")
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (showNetMode) {
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Income",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "+${RenewalCalculator.formatCurrency(periodIncomeCents, uiState.currencyCode)}",
                            style = MonoMetricTextStyle.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Expenses",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "-${RenewalCalculator.formatCurrency(periodExpenseCents, uiState.currencyCode)}",
                            style = MonoMetricTextStyle.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (uiState.summaryPeriod == SummaryPeriod.MONTHLY && uiState.savingsRatePercent != null) {
                        val rate = uiState.savingsRatePercent
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Saved",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "$rate%",
                                style = MonoMetricTextStyle.copy(fontWeight = FontWeight.SemiBold),
                                color = if (rate >= 0) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DueSoonMiniCard(
    entry: RecurringEntry,
    mainCurrency: String,
    converter: CurrencyConverter,
    onClick: () -> Unit
) {
    val days = RenewalCalculator.daysUntilNextCharge(entry)
    val countdown = RenewalCalculator.formatCountdownLabel(days, entry.isFreeTrial)
    val isForeignCurrency = !entry.currencyCode.equals(mainCurrency, ignoreCase = true)

    CadenceCard(
        onClick = onClick,
        modifier = Modifier
            .width(184.dp)
            .testTag("due_soon_card_${entry.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                ServiceAvatarBadge(
                    name = entry.name,
                    colorHex = entry.colorHex,
                    size = 36.dp,
                    logoUrl = entry.logoUrl,
                    websiteUrl = entry.websiteUrl
                )
                CountdownPill(
                    label = countdown,
                    daysUntil = days,
                    isTrial = entry.isFreeTrial,
                    isPaused = false
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = entry.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${RenewalCalculator.formatCurrency(entry.amountCents, entry.currencyCode)} ${entry.billingCycle.shortLabel}",
                style = MonoMetricTextStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (isForeignCurrency) {
                val convertedCents = converter.convertCents(entry.amountCents, entry.currencyCode, mainCurrency)
                Text(
                    text = "≈ ${RenewalCalculator.formatCurrency(convertedCents, mainCurrency)}",
                    style = MonoChipTextStyle,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun SubscriptionListCard(
    entry: RecurringEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    mainCurrency: String = entry.currencyCode,
    converter: CurrencyConverter? = null
) {
    val isPaused = entry.status == EntryStatus.PAUSED
    val isIncome = entry.isIncome
    val isOneTime = entry.isOneTime
    val nextDate = RenewalCalculator.nextUpcomingDate(entry)
    val days = RenewalCalculator.daysUntilNextCharge(entry)
    val countdown = RenewalCalculator.formatCountdownLabel(
        daysUntil = days,
        isTrial = entry.isFreeTrial,
        isIncome = isIncome,
        isOneTime = isOneTime
    )

    CadenceCard(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag("subscription_card_${entry.id}")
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
                size = 46.dp,
                logoUrl = entry.logoUrl,
                websiteUrl = entry.websiteUrl
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isPaused) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val meta = buildString {
                    append(entry.displayCategoryLabel)
                    if (entry.paymentMethodLabel.isNotBlank()) {
                        append(" • ")
                        append(entry.paymentMethodLabel)
                    }
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CountdownPill(
                        label = countdown,
                        daysUntil = days,
                        isTrial = entry.isFreeTrial,
                        isPaused = isPaused,
                        isIncome = isIncome
                    )
                    if (!isPaused) {
                        Text(
                            text = RenewalCalculator.formatShortDate(nextDate),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                val amountStr = RenewalCalculator.formatCurrency(entry.amountCents, entry.currencyCode)
                Text(
                    text = if (isIncome) "+$amountStr" else amountStr,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = when {
                        isPaused -> MaterialTheme.colorScheme.onSurfaceVariant
                        isIncome -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                )
                Text(
                    text = if (isOneTime) "One-off" else entry.billingCycle.shortLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (converter != null && !entry.currencyCode.equals(mainCurrency, ignoreCase = true)) {
                    val converted = converter.convertCents(entry.amountCents, entry.currencyCode, mainCurrency)
                    val convPrefix = if (isIncome) "+" else ""
                    Text(
                        text = "≈ $convPrefix${RenewalCalculator.formatCurrency(converted, mainCurrency)}",
                        style = MonoChipTextStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyDashboardState(
    onAddSubscription: () -> Unit,
    onRestoreFromDrive: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        item {
            Image(
                painter = painterResource(id = R.drawable.img_empty_subscriptions_1797525566529),
                contentDescription = "Cadence recurring rhythm artwork",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(MaterialTheme.shapes.large)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large),
                contentScale = ContentScale.Crop
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.dashboard_empty_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.dashboard_empty_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onAddSubscription,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("empty_add_subscription_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.dashboard_empty_cta),
                    style = MaterialTheme.typography.labelLarge
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = onRestoreFromDrive,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("empty_restore_drive_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(imageVector = Icons.Default.CloudDownload, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.dashboard_restore_cta),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
