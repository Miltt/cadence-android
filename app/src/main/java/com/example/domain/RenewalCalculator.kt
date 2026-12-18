package com.example.domain

import com.example.data.model.BillingCycle
import com.example.data.model.EntryStatus
import com.example.data.model.RecurringEntry
import com.example.data.model.SubscriptionCategory
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Currency
import java.util.Locale
import kotlin.math.roundToLong

data class MonthForecast(
    val yearMonth: YearMonth,
    val label: String,
    val totalCents: Long,
    val renewalCount: Int
)

data class CategoryBreakdown(
    val category: SubscriptionCategory,
    val monthlyCents: Long,
    val yearlyCents: Long,
    val count: Int,
    val shareFraction: Float
)

data class CycleBreakdown(
    val cycle: BillingCycle,
    val monthlyCents: Long,
    val count: Int
)

object RenewalCalculator {

    private val shortDateFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
    private val fullDateFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())
    private val monthShortFormatter = DateTimeFormatter.ofPattern("MMM", Locale.getDefault())

    fun normalizedMonthlyCents(
        entry: RecurringEntry,
        targetCurrency: String? = null,
        converter: CurrencyConverter? = null
    ): Long {
        if (entry.status != EntryStatus.ACTIVE) return 0L
        val rawMonthly = when (entry.billingCycle) {
            BillingCycle.WEEKLY -> (entry.amountCents * 52.0 / 12.0).roundToLong()
            BillingCycle.MONTHLY -> entry.amountCents
            BillingCycle.QUARTERLY -> (entry.amountCents / 3.0).roundToLong()
            BillingCycle.YEARLY -> (entry.amountCents / 12.0).roundToLong()
            BillingCycle.CUSTOM_DAYS -> {
                val days = entry.customCycleDays.coerceAtLeast(1)
                (entry.amountCents * 30.4375 / days).roundToLong()
            }
        }
        return if (targetCurrency != null && converter != null) {
            converter.convertCents(rawMonthly, entry.currencyCode, targetCurrency)
        } else {
            rawMonthly
        }
    }

    fun normalizedYearlyCents(
        entry: RecurringEntry,
        targetCurrency: String? = null,
        converter: CurrencyConverter? = null
    ): Long {
        if (entry.status != EntryStatus.ACTIVE) return 0L
        val rawYearly = when (entry.billingCycle) {
            BillingCycle.WEEKLY -> entry.amountCents * 52L
            BillingCycle.MONTHLY -> entry.amountCents * 12L
            BillingCycle.QUARTERLY -> entry.amountCents * 4L
            BillingCycle.YEARLY -> entry.amountCents
            BillingCycle.CUSTOM_DAYS -> {
                val days = entry.customCycleDays.coerceAtLeast(1)
                (entry.amountCents * 365.25 / days).roundToLong()
            }
        }
        return if (targetCurrency != null && converter != null) {
            converter.convertCents(rawYearly, entry.currencyCode, targetCurrency)
        } else {
            rawYearly
        }
    }

    fun convertedEntryAmountCents(
        entry: RecurringEntry,
        targetCurrency: String,
        converter: CurrencyConverter
    ): Long = converter.convertCents(entry.amountCents, entry.currencyCode, targetCurrency)

    fun advanceOneCycle(date: LocalDate, cycle: BillingCycle, customDays: Int): LocalDate {
        return when (cycle) {
            BillingCycle.WEEKLY -> date.plusWeeks(1)
            BillingCycle.MONTHLY -> date.plusMonths(1)
            BillingCycle.QUARTERLY -> date.plusMonths(3)
            BillingCycle.YEARLY -> date.plusYears(1)
            BillingCycle.CUSTOM_DAYS -> date.plusDays(customDays.coerceAtLeast(1).toLong())
        }
    }

    fun stepBackOneCycle(date: LocalDate, cycle: BillingCycle, customDays: Int): LocalDate {
        return when (cycle) {
            BillingCycle.WEEKLY -> date.minusWeeks(1)
            BillingCycle.MONTHLY -> date.minusMonths(1)
            BillingCycle.QUARTERLY -> date.minusMonths(3)
            BillingCycle.YEARLY -> date.minusYears(1)
            BillingCycle.CUSTOM_DAYS -> date.minusDays(customDays.coerceAtLeast(1).toLong())
        }
    }

    fun nextUpcomingDate(entry: RecurringEntry, today: LocalDate = LocalDate.now()): LocalDate {
        val anchor = LocalDate.ofEpochDay(entry.effectiveNextDateEpochDay)
        if (entry.isFreeTrial || entry.status != EntryStatus.ACTIVE) return anchor
        var cursor = anchor
        var guard = 0
        while (cursor.isBefore(today) && guard < 240) {
            cursor = advanceOneCycle(cursor, entry.billingCycle, entry.customCycleDays)
            guard++
        }
        return cursor
    }

    fun daysUntilNextCharge(entry: RecurringEntry, today: LocalDate = LocalDate.now()): Long {
        val target = nextUpcomingDate(entry, today)
        return ChronoUnit.DAYS.between(today, target)
    }

    fun cycleProgressFraction(entry: RecurringEntry, today: LocalDate = LocalDate.now()): Float {
        val next = nextUpcomingDate(entry, today)
        val prev = stepBackOneCycle(next, entry.billingCycle, entry.customCycleDays)
        val totalDays = ChronoUnit.DAYS.between(prev, next).coerceAtLeast(1)
        val elapsedDays = ChronoUnit.DAYS.between(prev, today).coerceIn(0, totalDays)
        return elapsedDays.toFloat() / totalDays.toFloat()
    }

    fun occurrencesInMonth(entry: RecurringEntry, yearMonth: YearMonth): List<LocalDate> {
        if (entry.status != EntryStatus.ACTIVE) return emptyList()
        val monthStart = yearMonth.atDay(1)
        val monthEnd = yearMonth.atEndOfMonth()

        if (entry.isFreeTrial) {
            val trialEnd = LocalDate.ofEpochDay(entry.effectiveNextDateEpochDay)
            return if (!trialEnd.isBefore(monthStart) && !trialEnd.isAfter(monthEnd)) {
                listOf(trialEnd)
            } else {
                emptyList()
            }
        }

        var cursor = LocalDate.ofEpochDay(entry.nextBillingDateEpochDay)
        var guard = 0
        // Rewind if anchor is after monthEnd so past months still project cleanly
        while (cursor.isAfter(monthEnd) && guard < 120) {
            val prev = stepBackOneCycle(cursor, entry.billingCycle, entry.customCycleDays)
            if (!prev.isBefore(cursor)) break
            cursor = prev
            guard++
        }
        // Advance until at or after monthStart
        guard = 0
        while (cursor.isBefore(monthStart) && guard < 240) {
            val next = advanceOneCycle(cursor, entry.billingCycle, entry.customCycleDays)
            if (!next.isAfter(cursor)) break
            cursor = next
            guard++
        }

        val result = mutableListOf<LocalDate>()
        guard = 0
        while (!cursor.isAfter(monthEnd) && guard < 35) {
            if (!cursor.isBefore(monthStart)) {
                result.add(cursor)
            }
            val next = advanceOneCycle(cursor, entry.billingCycle, entry.customCycleDays)
            if (!next.isAfter(cursor)) break
            cursor = next
            guard++
        }
        return result
    }

    fun remainingInCurrentMonthCents(
        entries: List<RecurringEntry>,
        today: LocalDate = LocalDate.now(),
        targetCurrency: String? = null,
        converter: CurrencyConverter? = null
    ): Long {
        val currentMonth = YearMonth.from(today)
        return entries.sumOf { entry ->
            val hits = occurrencesInMonth(entry, currentMonth).count { !it.isBefore(today) }
            val unitCents = if (targetCurrency != null && converter != null) {
                converter.convertCents(entry.amountCents, entry.currencyCode, targetCurrency)
            } else {
                entry.amountCents
            }
            hits * unitCents
        }
    }

    fun sixMonthForecast(
        entries: List<RecurringEntry>,
        startMonth: YearMonth = YearMonth.now(),
        targetCurrency: String? = null,
        converter: CurrencyConverter? = null
    ): List<MonthForecast> {
        val active = entries.filter { it.status == EntryStatus.ACTIVE }
        return (0L until 6L).map { offset ->
            val ym = startMonth.plusMonths(offset)
            var total = 0L
            var count = 0
            active.forEach { entry ->
                val hits = occurrencesInMonth(entry, ym).size
                if (hits > 0) {
                    val unitCents = if (targetCurrency != null && converter != null) {
                        converter.convertCents(entry.amountCents, entry.currencyCode, targetCurrency)
                    } else {
                        entry.amountCents
                    }
                    total += hits * unitCents
                    count += hits
                }
            }
            MonthForecast(
                yearMonth = ym,
                label = ym.atDay(1).format(monthShortFormatter),
                totalCents = total,
                renewalCount = count
            )
        }
    }

    fun categoryBreakdown(
        entries: List<RecurringEntry>,
        targetCurrency: String? = null,
        converter: CurrencyConverter? = null
    ): List<CategoryBreakdown> {
        val active = entries.filter { it.status == EntryStatus.ACTIVE }
        val grandTotalMonthly = active.sumOf {
            normalizedMonthlyCents(it, targetCurrency, converter)
        }.coerceAtLeast(1L)
        return active.groupBy { it.category }
            .map { (category, list) ->
                val monthly = list.sumOf { normalizedMonthlyCents(it, targetCurrency, converter) }
                val yearly = list.sumOf { normalizedYearlyCents(it, targetCurrency, converter) }
                CategoryBreakdown(
                    category = category,
                    monthlyCents = monthly,
                    yearlyCents = yearly,
                    count = list.size,
                    shareFraction = monthly.toFloat() / grandTotalMonthly.toFloat()
                )
            }
            .sortedByDescending { it.monthlyCents }
    }

    fun cycleBreakdown(
        entries: List<RecurringEntry>,
        targetCurrency: String? = null,
        converter: CurrencyConverter? = null
    ): List<CycleBreakdown> {
        val active = entries.filter { it.status == EntryStatus.ACTIVE }
        return active.groupBy { it.billingCycle }
            .map { (cycle, list) ->
                CycleBreakdown(
                    cycle = cycle,
                    monthlyCents = list.sumOf { normalizedMonthlyCents(it, targetCurrency, converter) },
                    count = list.size
                )
            }
            .sortedByDescending { it.monthlyCents }
    }

    fun formatCurrency(amountCents: Long, currencyCode: String): String {
        val code = currencyCode.trim().uppercase(Locale.US)
        val amount = amountCents / 100.0
        val symbol = CurrencyCatalog.symbolFor(code)
        val fractionDigits = runCatching {
            Currency.getInstance(code).defaultFractionDigits.coerceIn(0, 2)
        }.getOrDefault(2)

        return try {
            val format = NumberFormat.getNumberInstance(Locale.getDefault()).apply {
                maximumFractionDigits = fractionDigits
                minimumFractionDigits = fractionDigits
            }
            val formattedNumber = format.format(amount)
            when (code) {
                "RUB", "KZT", "UAH", "BYN", "PLN", "CZK", "SEK", "NOK", "DKK" ->
                    "$formattedNumber $symbol"
                else -> if (symbol.length <= 2) "$symbol$formattedNumber" else "$symbol $formattedNumber"
            }
        } catch (_: Exception) {
            "$code ${String.format(Locale.US, "%.2f", amount)}"
        }
    }

    fun formatCompactCurrency(amountCents: Long, currencyCode: String): String {
        val code = currencyCode.trim().uppercase(Locale.US)
        val symbol = CurrencyCatalog.symbolFor(code)
        val whole = amountCents / 100.0
        val valueStr = when {
            whole >= 1_000_000.0 -> String.format(Locale.US, "%.1fM", whole / 1_000_000.0)
            whole >= 10_000.0 -> String.format(Locale.US, "%.0fk", whole / 1_000.0)
            whole >= 1_000.0 -> String.format(Locale.US, "%.1fk", whole / 1_000.0)
            else -> whole.roundToLong().toString()
        }
        return when (code) {
            "RUB", "KZT", "UAH", "BYN", "PLN", "CZK", "SEK", "NOK", "DKK" -> "$valueStr$symbol"
            else -> if (symbol.length <= 2) "$symbol$valueStr" else "$valueStr $code"
        }
    }

    fun formatExchangeRate(rate: Double): String = when {
        rate >= 100.0 -> String.format(Locale.US, "%.2f", rate)
        rate >= 1.0 -> String.format(Locale.US, "%.3f", rate)
        rate >= 0.01 -> String.format(Locale.US, "%.4f", rate)
        else -> String.format(Locale.US, "%.5f", rate)
    }

    fun formatShortDate(date: LocalDate): String = date.format(shortDateFormatter)

    fun formatFullDate(date: LocalDate): String = date.format(fullDateFormatter)

    fun formatCountdownLabel(daysUntil: Long, isTrial: Boolean): String {
        val prefix = if (isTrial) "Trial ends " else ""
        return when {
            daysUntil < 0 -> if (isTrial) "Trial ended" else "Overdue ${-daysUntil}d"
            daysUntil == 0L -> if (isTrial) "Trial ends today" else "Today"
            daysUntil == 1L -> if (isTrial) "Trial ends tomorrow" else "Tomorrow"
            daysUntil <= 14L -> "${prefix}in ${daysUntil}d"
            else -> "${daysUntil}d left"
        }
    }
}
