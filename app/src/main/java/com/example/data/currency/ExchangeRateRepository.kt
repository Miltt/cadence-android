package com.example.data.currency

import android.util.Log
import com.example.data.local.UserPreferencesRepository
import com.example.domain.CurrencyCatalog
import com.example.domain.CurrencyInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed interface ExchangeRateSyncResult {
    data class Success(
        val currencyCount: Int,
        val updatedAtEpochMs: Long,
        val sourceName: String
    ) : ExchangeRateSyncResult

    data class Failure(val message: String) : ExchangeRateSyncResult
}

sealed interface CurrencyValidationResult {
    data class Valid(
        val currency: CurrencyInfo,
        val ratePerUsd: Double
    ) : CurrencyValidationResult

    data class Invalid(val reason: String) : CurrencyValidationResult
}

class ExchangeRateRepository(
    private val preferencesRepository: UserPreferencesRepository
) {
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun refreshIfStale(): ExchangeRateSyncResult? {
        val prefs = preferencesRepository.preferencesFlow.first()
        val lastUpdated = prefs.exchangeRatesUpdatedAtMs
        val now = System.currentTimeMillis()
        if (lastUpdated != null &&
            prefs.exchangeRatesFromUsd.size > 10 &&
            (now - lastUpdated) < STALE_THRESHOLD_MS
        ) {
            return null
        }
        return refreshRatesNow()
    }

    suspend fun refreshRatesNow(): ExchangeRateSyncResult = withContext(Dispatchers.IO) {
        val primary = fetchFromOpenErApi()
        if (primary != null && primary.size >= 10) {
            val now = System.currentTimeMillis()
            preferencesRepository.saveExchangeRates(primary, now)
            return@withContext ExchangeRateSyncResult.Success(
                currencyCount = primary.size,
                updatedAtEpochMs = now,
                sourceName = "Open ExchangeRate-API"
            )
        }

        val fallback = fetchFromJsDelivrCurrencyApi()
        if (fallback != null && fallback.size >= 10) {
            val now = System.currentTimeMillis()
            preferencesRepository.saveExchangeRates(fallback, now)
            return@withContext ExchangeRateSyncResult.Success(
                currencyCount = fallback.size,
                updatedAtEpochMs = now,
                sourceName = "Currency API"
            )
        }

        ExchangeRateSyncResult.Failure(
            "Couldn't fetch live exchange rates right now. Using cached rates."
        )
    }

    suspend fun validateCurrencyOnline(rawCode: String): CurrencyValidationResult {
        val code = rawCode.trim().uppercase(Locale.US)
        if (code.length != 3 || !code.all { it in 'A'..'Z' }) {
            return CurrencyValidationResult.Invalid(
                "Enter a 3-letter currency code (e.g. RUB, EUR, KZT, TRY)."
            )
        }

        var prefs = preferencesRepository.preferencesFlow.first()
        val cachedRate = prefs.exchangeRatesFromUsd[code]
        if (cachedRate != null && cachedRate.isFinite() && cachedRate > 0.0 && prefs.exchangeRatesUpdatedAtMs != null) {
            return CurrencyValidationResult.Valid(
                currency = CurrencyCatalog.resolve(code),
                ratePerUsd = cachedRate
            )
        }

        // Refresh live rates from the internet to validate the requested code
        val refreshResult = refreshRatesNow()
        prefs = preferencesRepository.preferencesFlow.first()
        val liveRate = prefs.exchangeRatesFromUsd[code]
        if (liveRate != null && liveRate.isFinite() && liveRate > 0.0) {
            return CurrencyValidationResult.Valid(
                currency = CurrencyCatalog.resolve(code),
                ratePerUsd = liveRate
            )
        }

        val fallbackRate = CurrencyCatalog.defaultRatesFromUsd[code]
        if (refreshResult is ExchangeRateSyncResult.Failure && fallbackRate != null) {
            return CurrencyValidationResult.Valid(
                currency = CurrencyCatalog.resolve(code),
                ratePerUsd = fallbackRate
            )
        }

        return if (refreshResult is ExchangeRateSyncResult.Failure) {
            CurrencyValidationResult.Invalid(
                "No internet connection to verify \"$code\". Connect and try again."
            )
        } else {
            CurrencyValidationResult.Invalid(
                "\"$code\" wasn't found in live exchange rates. Check the 3-letter ISO code."
            )
        }
    }

    private fun fetchFromOpenErApi(): Map<String, Double>? {
        return runCatching {
            val body = executeGet(PRIMARY_URL) ?: return null
            val json = JSONObject(body)
            if (json.optString("result") != "success") return null
            val ratesObj = json.optJSONObject("rates") ?: return null
            parseRatesObject(ratesObj)
        }.onFailure { err ->
            Log.w(TAG, "Primary exchange rate fetch failed: ${err.message}")
        }.getOrNull()
    }

    private fun fetchFromJsDelivrCurrencyApi(): Map<String, Double>? {
        return runCatching {
            val body = executeGet(FALLBACK_URL) ?: return null
            val json = JSONObject(body)
            val usdObj = json.optJSONObject("usd") ?: return null
            parseRatesObject(usdObj)
        }.onFailure { err ->
            Log.w(TAG, "Fallback exchange rate fetch failed: ${err.message}")
        }.getOrNull()
    }

    private fun executeGet(url: String): String? {
        if (!url.startsWith("https://")) return null
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "CadenceAndroid/1.0")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body ?: return null
            val bytes = body.source().use { source ->
                source.request(MAX_RESPONSE_BYTES.toLong())
                val buffer = source.buffer
                if (buffer.size > MAX_RESPONSE_BYTES) return null
                buffer.readByteArray()
            }
            return bytes.toString(Charsets.UTF_8)
        }
    }

    private fun parseRatesObject(ratesObj: JSONObject): Map<String, Double> {
        val map = LinkedHashMap<String, Double>()
        map["USD"] = 1.0
        val keys = ratesObj.keys()
        while (keys.hasNext()) {
            val rawKey = keys.next()
            val code = rawKey.trim().uppercase(Locale.US)
            if (code.length == 3 && code.all { it in 'A'..'Z' }) {
                val value = ratesObj.optDouble(rawKey, Double.NaN)
                if (value.isFinite() && value > 0.0) {
                    map[code] = value
                }
            }
        }
        return map
    }

    companion object {
        private const val TAG = "ExchangeRateRepo"
        private const val PRIMARY_URL = "https://open.er-api.com/v6/latest/USD"
        private const val FALLBACK_URL =
            "https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/usd.json"
        private const val STALE_THRESHOLD_MS = 12L * 60L * 60L * 1000L
        private const val MAX_RESPONSE_BYTES = 512 * 1024
    }
}
