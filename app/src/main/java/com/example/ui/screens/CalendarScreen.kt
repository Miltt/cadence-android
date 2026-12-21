package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.EntryStatus
import com.example.data.model.RecurringEntry
import com.example.domain.CurrencyConverter
import com.example.domain.RenewalCalculator
import com.example.ui.components.CadenceCard
import com.example.ui.theme.MonoMetricTextStyle
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun CalendarScreen(
    entries: List<RecurringEntry>,
    currentMonth: YearMonth,
    selectedDate: LocalDate,
    currencyCode: String,
    converter: CurrencyConverter,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToday: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onOpenDetail: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val today = remember { LocalDate.now() }
    val monthFormatter = remember { DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()) }

    val activeEntries = remember(entries) { entries.filter { it.status == EntryStatus.ACTIVE } }

    val dayToEntries: Map<LocalDate, List<RecurringEntry>> = remember(activeEntries, currentMonth) {
        val map = mutableMapOf<LocalDate, MutableList<RecurringEntry>>()
        activeEntries.forEach { entry ->
            RenewalCalculator.occurrencesInMonth(entry, currentMonth).forEach { date ->
                map.getOrPut(date) { mutableListOf() }.add(entry)
            }
        }
        map
    }

    val flatMonthEntries = remember(dayToEntries) { dayToEntries.values.flatten() }
    val monthExpenseCents = remember(flatMonthEntries, currencyCode, converter) {
        flatMonthEntries.filter { !it.isIncome }.sumOf {
            converter.convertCents(it.amountCents, it.currencyCode, currencyCode)
        }
    }
    val monthIncomeCents = remember(flatMonthEntries, currencyCode, converter) {
        flatMonthEntries.filter { it.isIncome }.sumOf {
            converter.convertCents(it.amountCents, it.currencyCode, currencyCode)
        }
    }
    val monthHasIncome = monthIncomeCents > 0L

    val selectedDayEntries = dayToEntries[selectedDate].orEmpty()
    val selectedDayExpense = selectedDayEntries.filter { !it.isIncome }.sumOf {
        converter.convertCents(it.amountCents, it.currencyCode, currencyCode)
    }
    val selectedDayIncome = selectedDayEntries.filter { it.isIncome }.sumOf {
        converter.convertCents(it.amountCents, it.currencyCode, currencyCode)
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .testTag("calendar_screen_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "cal_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.calendar_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        if (monthHasIncome) {
                            val netCents = monthIncomeCents - monthExpenseCents
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(top = 2.dp)
                            ) {
                                Text(
                                    text = "+${RenewalCalculator.formatCompactCurrency(monthIncomeCents, currencyCode)}",
                                    style = MonoMetricTextStyle,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "-${RenewalCalculator.formatCompactCurrency(monthExpenseCents, currencyCode)}",
                                    style = MonoMetricTextStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Net ${RenewalCalculator.formatSignedCurrency(netCents, currencyCode)}",
                                    style = MonoMetricTextStyle.copy(fontWeight = FontWeight.Bold),
                                    color = if (netCents >= 0L) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.error
                                )
                            }
                        } else {
                            Text(
                                text = "${stringResource(R.string.calendar_month_total)}: ${
                                    RenewalCalculator.formatCurrency(monthExpenseCents, currencyCode)
                                }",
                                style = MonoMetricTextStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    TextButton(
                        onClick = onJumpToday,
                        modifier = Modifier.testTag("calendar_today_button")
                    ) {
                        Text(stringResource(R.string.calendar_today))
                    }
                }
            }

            item(key = "cal_grid") {
                CadenceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = onPreviousMonth,
                                modifier = Modifier.testTag("calendar_prev_month")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = stringResource(R.string.calendar_prev_month)
                                )
                            }
                            Text(
                                text = currentMonth.atDay(1).format(monthFormatter),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            IconButton(
                                onClick = onNextMonth,
                                modifier = Modifier.testTag("calendar_next_month")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = stringResource(R.string.calendar_next_month)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        val dayLabels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                        Row(modifier = Modifier.fillMaxWidth()) {
                            dayLabels.forEach { dayName ->
                                Text(
                                    text = dayName,
                                    modifier = Modifier.weight(1f),
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        val firstDay = currentMonth.atDay(1)
                        val leadingEmpty = firstDay.dayOfWeek.value - 1 // Monday = 1 -> 0 leading
                        val daysInMonth = currentMonth.lengthOfMonth()
                        val totalCells = ((leadingEmpty + daysInMonth + 6) / 7) * 7
                        val weeks = totalCells / 7

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (week in 0 until weeks) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    for (col in 0 until 7) {
                                        val cellIndex = week * 7 + col
                                        val dayNumber = cellIndex - leadingEmpty + 1
                                        if (dayNumber in 1..daysInMonth) {
                                            val date = currentMonth.atDay(dayNumber)
                                            val dayItems = dayToEntries[date].orEmpty()
                                            val isSelected = date == selectedDate
                                            val isToday = date == today
                                            val hasTrial = dayItems.any { it.isFreeTrial }

                                            val incomeDotColor = MaterialTheme.colorScheme.primary
                                            CalendarDayCell(
                                                dayNumber = dayNumber,
                                                isSelected = isSelected,
                                                isToday = isToday,
                                                hasTrial = hasTrial,
                                                dotColors = dayItems.take(3).map { item ->
                                                    if (item.isIncome) incomeDotColor else Color(item.colorHex)
                                                },
                                                onClick = { onSelectDate(date) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("calendar_day_$dayNumber")
                                            )
                                        } else {
                                            Spacer(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "selected_day_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = RenewalCalculator.formatFullDate(selectedDate),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (selectedDayIncome > 0L) {
                            Text(
                                text = "+${RenewalCalculator.formatCurrency(selectedDayIncome, currencyCode)}",
                                style = MonoMetricTextStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (selectedDayExpense > 0L) {
                            Text(
                                text = if (selectedDayIncome > 0L) {
                                    "-${RenewalCalculator.formatCurrency(selectedDayExpense, currencyCode)}"
                                } else {
                                    RenewalCalculator.formatCurrency(selectedDayExpense, currencyCode)
                                },
                                style = MonoMetricTextStyle,
                                color = if (selectedDayIncome > 0L) MaterialTheme.colorScheme.onSurfaceVariant
                                else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (selectedDayEntries.isEmpty()) {
                item(key = "empty_day") {
                    CadenceCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.calendar_no_renewals_day),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                items(
                    items = selectedDayEntries,
                    key = { "day_${selectedDate}_${it.id}" }
                ) { entry ->
                    SubscriptionListCard(
                        entry = entry,
                        mainCurrency = currencyCode,
                        converter = converter,
                        onClick = { onOpenDetail(entry.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    dayNumber: Int,
    isSelected: Boolean,
    isToday: Boolean,
    hasTrial: Boolean,
    dotColors: List<Color>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        hasTrial -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)
        else -> Color.Transparent
    }
    val borderColor = when {
        isSelected -> Color.Transparent
        hasTrial -> MaterialTheme.colorScheme.tertiary
        isToday -> MaterialTheme.colorScheme.primary
        else -> Color.Transparent
    }
    val textColor = when {
        isSelected -> MaterialTheme.colorScheme.onPrimary
        isToday -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }

    Column(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .then(
                if (borderColor != Color.Transparent) {
                    Modifier.border(1.dp, borderColor, RoundedCornerShape(12.dp))
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = dayNumber.toString(),
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium
            ),
            color = textColor
        )
        Spacer(modifier = Modifier.height(3.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.height(6.dp)
        ) {
            dotColors.forEach { dotColor ->
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.onPrimary else dotColor
                        )
                )
            }
        }
    }
}
