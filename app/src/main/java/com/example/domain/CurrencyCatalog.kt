package com.example.domain

import java.util.Currency
import java.util.Locale
import kotlin.math.roundToLong

data class CurrencyInfo(
    val code: String,
    val name: String,
    val symbol: String
)

data class CurrencyConverter(
    val ratesFromUsd: Map<String, Double> = CurrencyCatalog.defaultRatesFromUsd,
    val updatedAtEpochMs: Long? = null,
    val isLiveRates: Boolean = false
) {
    fun hasRate(currencyCode: String): Boolean {
        val code = currencyCode.trim().uppercase(Locale.US)
        if (code == "USD") return true
        val rate = ratesFromUsd[code]
        return rate != null && rate.isFinite() && rate > 0.0
    }

    fun rateBetween(fromCurrency: String, toCurrency: String): Double? {
        val from = fromCurrency.trim().uppercase(Locale.US)
        val to = toCurrency.trim().uppercase(Locale.US)
        if (from == to) return 1.0
        val fromRate = if (from == "USD") 1.0 else ratesFromUsd[from]
        val toRate = if (to == "USD") 1.0 else ratesFromUsd[to]
        if (fromRate == null || toRate == null || !fromRate.isFinite() || !toRate.isFinite() || fromRate <= 0.0 || toRate <= 0.0) {
            return null
        }
        return toRate / fromRate
    }

    fun convertCents(amountCents: Long, fromCurrency: String, toCurrency: String): Long {
        val from = fromCurrency.trim().uppercase(Locale.US)
        val to = toCurrency.trim().uppercase(Locale.US)
        if (from == to || amountCents == 0L) return amountCents
        val rate = rateBetween(from, to) ?: return amountCents
        return (amountCents.toDouble() * rate).roundToLong()
    }
}

object CurrencyCatalog {

    val topCurrencyCodes: List<String> = listOf(
        "USD", "EUR", "RUB", "GBP", "JPY", "CAD", "AUD", "CHF", "CNY", "INR"
    )

    private val preferredSymbols: Map<String, String> = mapOf(
        "USD" to "$",
        "EUR" to "€",
        "RUB" to "₽",
        "GBP" to "£",
        "JPY" to "¥",
        "CNY" to "¥",
        "CAD" to "CA$",
        "AUD" to "A$",
        "CHF" to "CHF",
        "INR" to "₹",
        "KZT" to "₸",
        "UAH" to "₴",
        "TRY" to "₺",
        "GEL" to "₾",
        "AMD" to "֏",
        "BYN" to "Br",
        "PLN" to "zł",
        "CZK" to "Kč",
        "BRL" to "R$",
        "MXN" to "MX$",
        "KRW" to "₩",
        "ILS" to "₪",
        "THB" to "฿",
        "VND" to "₫",
        "PHP" to "₱",
        "NGN" to "₦",
        "AED" to "AED",
        "SAR" to "SAR",
        "SEK" to "kr",
        "NOK" to "kr",
        "DKK" to "kr",
        "SGD" to "S$",
        "HKD" to "HK$",
        "NZD" to "NZ$",
        "ZAR" to "R"
    )

    /**
     * Bundled approximate rates relative to 1 USD used strictly as an offline fallback
     * until live exchange rates are fetched and cached locally.
     */
    val defaultRatesFromUsd: Map<String, Double> = mapOf(
        "USD" to 1.0,
        "EUR" to 0.92,
        "RUB" to 92.5,
        "GBP" to 0.79,
        "JPY" to 154.0,
        "CAD" to 1.38,
        "AUD" to 1.53,
        "CHF" to 0.88,
        "CNY" to 7.24,
        "INR" to 84.0,
        "KZT" to 490.0,
        "UAH" to 41.3,
        "TRY" to 34.4,
        "BYN" to 3.28,
        "GEL" to 2.72,
        "AMD" to 388.0,
        "PLN" to 4.02,
        "CZK" to 23.4,
        "SEK" to 10.6,
        "NOK" to 10.9,
        "DKK" to 6.86,
        "BRL" to 5.75,
        "MXN" to 19.9,
        "AED" to 3.67,
        "SAR" to 3.75,
        "ILS" to 3.73,
        "KRW" to 1380.0,
        "SGD" to 1.33,
        "HKD" to 7.78,
        "THB" to 34.2,
        "VND" to 25300.0,
        "IDR" to 15750.0,
        "PHP" to 58.3,
        "ZAR" to 17.8,
        "NZD" to 1.66,
        "TWD" to 32.1,
        "HUF" to 374.0,
        "RON" to 4.58,
        "BGN" to 1.80,
        "RSD" to 108.0,
        "UZS" to 12800.0
    )

    val allCurrencies: List<CurrencyInfo> by lazy {
        val locale = Locale.getDefault()
        val topRank = topCurrencyCodes.withIndex().associate { it.value to it.index }

        val isoMap = mutableMapOf<String, CurrencyInfo>()
        runCatching {
            Currency.getAvailableCurrencies().forEach { currency ->
                val code = currency.currencyCode.uppercase(Locale.US)
                if (code.length == 3 && code.all { it in 'A'..'Z' }) {
                    val symbol = preferredSymbols[code] ?: currency.getSymbol(locale).ifBlank { code }
                    val displayName = currency.getDisplayName(locale).ifBlank { code }
                    isoMap[code] = CurrencyInfo(
                        code = code,
                        name = displayName,
                        symbol = symbol
                    )
                }
            }
        }

        // Ensure all top and fallback currencies are always present
        (topCurrencyCodes + defaultRatesFromUsd.keys).distinct().forEach { code ->
            if (!isoMap.containsKey(code)) {
                isoMap[code] = resolve(code)
            }
        }

        isoMap.values.sortedWith(
            compareBy<CurrencyInfo> { topRank[it.code] ?: Int.MAX_VALUE }
                .thenBy { it.code }
        )
    }

    fun symbolFor(code: String): String {
        val upper = code.trim().uppercase(Locale.US)
        preferredSymbols[upper]?.let { return it }
        return runCatching {
            Currency.getInstance(upper).getSymbol(Locale.getDefault()).ifBlank { upper }
        }.getOrDefault(upper)
    }

    fun resolve(code: String): CurrencyInfo {
        val upper = code.trim().uppercase(Locale.US)
        val symbol = symbolFor(upper)
        val name = runCatching {
            Currency.getInstance(upper).getDisplayName(Locale.getDefault()).ifBlank { upper }
        }.getOrDefault(upper)
        return CurrencyInfo(code = upper, name = name, symbol = symbol)
    }

    fun quickSelectCodes(selectedCode: String, recentCodes: List<String>): List<String> {
        val normalizedSelected = selectedCode.trim().uppercase(Locale.US)
        val combined = LinkedHashSet<String>()
        if (normalizedSelected.length == 3 && normalizedSelected !in topCurrencyCodes) {
            combined.add(normalizedSelected)
        }
        recentCodes.forEach { code ->
            val upper = code.trim().uppercase(Locale.US)
            if (upper.length == 3 && upper !in topCurrencyCodes) {
                combined.add(upper)
            }
        }
        topCurrencyCodes.forEach { combined.add(it) }
        return combined.toList()
    }

    fun search(query: String, availableRateCodes: Set<String> = emptySet()): List<CurrencyInfo> {
        val trimmed = query.trim()
        val baseList = if (availableRateCodes.isEmpty()) {
            allCurrencies
        } else {
            val existingCodes = allCurrencies.map { it.code }.toSet()
            val extraFromRates = availableRateCodes
                .filter { it.length == 3 && it !in existingCodes }
                .sorted()
                .map { resolve(it) }
            allCurrencies + extraFromRates
        }

        if (trimmed.isEmpty()) return baseList

        val lower = trimmed.lowercase(Locale.US)
        return baseList.filter { info ->
            info.code.lowercase(Locale.US).contains(lower) ||
                info.name.lowercase(Locale.US).contains(lower) ||
                info.symbol.lowercase(Locale.US).contains(lower)
        }.sortedWith(
            compareByDescending<CurrencyInfo> { it.code.equals(trimmed, ignoreCase = true) }
                .thenByDescending { it.code.startsWith(trimmed, ignoreCase = true) }
                .thenByDescending { it.name.startsWith(trimmed, ignoreCase = true) }
                .thenBy { it.code }
        )
    }
}
