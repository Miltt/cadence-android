package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.SavedPaymentMethod
import com.example.domain.CurrencyCatalog
import com.example.domain.CurrencyConverter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.util.Locale

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val defaultCurrency: String = "USD",
    val defaultReminderDays: Int = 3,
    val reminderHour: Int = 9,
    val lastDriveSyncEpochMs: Long? = null,
    val connectedAccountEmail: String? = null,
    val appLockEnabled: Boolean = false,
    val pinHash: String? = null,
    val pinSalt: String? = null,
    val biometricUnlockEnabled: Boolean = false,
    val allowScreenshots: Boolean = false,
    val failedPinAttempts: Int = 0,
    val lockoutUntilEpochMs: Long = 0L,
    val exchangeRatesFromUsd: Map<String, Double> = CurrencyCatalog.defaultRatesFromUsd,
    val exchangeRatesUpdatedAtMs: Long? = null,
    val recentCurrencies: List<String> = emptyList(),
    val paymentMethods: List<SavedPaymentMethod> = emptyList()
) {
    val activePaymentMethods: List<SavedPaymentMethod>
        get() = paymentMethods.filter { !it.isDeleted }

    fun toCurrencyConverter(): CurrencyConverter = CurrencyConverter(
        ratesFromUsd = exchangeRatesFromUsd,
        updatedAtEpochMs = exchangeRatesUpdatedAtMs,
        isLiveRates = exchangeRatesUpdatedAtMs != null
    )
}

private val Context.cadenceDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "cadence_preferences"
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_CURRENCY = stringPreferencesKey("default_currency")
        val DEFAULT_REMINDER_DAYS = intPreferencesKey("default_reminder_days")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val LAST_DRIVE_SYNC_MS = longPreferencesKey("last_drive_sync_ms")
        val CONNECTED_ACCOUNT_EMAIL = stringPreferencesKey("connected_account_email")
        val NOTIFIED_CYCLE_KEYS = stringSetPreferencesKey("notified_cycle_keys")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val BIOMETRIC_UNLOCK_ENABLED = booleanPreferencesKey("biometric_unlock_enabled")
        val ALLOW_SCREENSHOTS = booleanPreferencesKey("allow_screenshots")
        val FAILED_PIN_ATTEMPTS = intPreferencesKey("failed_pin_attempts")
        val LOCKOUT_UNTIL_MS = longPreferencesKey("lockout_until_ms")
        val EXCHANGE_RATES_JSON = stringPreferencesKey("exchange_rates_json")
        val EXCHANGE_RATES_UPDATED_MS = longPreferencesKey("exchange_rates_updated_ms")
        val RECENT_CURRENCIES = stringSetPreferencesKey("recent_currencies")
        val PAYMENT_METHODS_JSON = stringPreferencesKey("payment_methods_json")
    }

    val preferencesFlow: Flow<UserPreferences> = context.cadenceDataStore.data.map { prefs ->
        val hash = prefs[Keys.PIN_HASH]
        val salt = prefs[Keys.PIN_SALT]
        val lockEnabled = (prefs[Keys.APP_LOCK_ENABLED] ?: false) &&
            !hash.isNullOrBlank() &&
            !salt.isNullOrBlank()

        val cachedRates = parseRatesJson(prefs[Keys.EXCHANGE_RATES_JSON])
        val mergedRates = if (cachedRates.isNotEmpty()) {
            CurrencyCatalog.defaultRatesFromUsd + cachedRates
        } else {
            CurrencyCatalog.defaultRatesFromUsd
        }

        UserPreferences(
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { ThemeMode.valueOf(it) }.getOrNull()
            } ?: ThemeMode.DARK,
            defaultCurrency = (prefs[Keys.DEFAULT_CURRENCY] ?: "USD").uppercase(Locale.US),
            defaultReminderDays = prefs[Keys.DEFAULT_REMINDER_DAYS] ?: 3,
            reminderHour = prefs[Keys.REMINDER_HOUR] ?: 9,
            lastDriveSyncEpochMs = prefs[Keys.LAST_DRIVE_SYNC_MS],
            connectedAccountEmail = prefs[Keys.CONNECTED_ACCOUNT_EMAIL],
            appLockEnabled = lockEnabled,
            pinHash = hash,
            pinSalt = salt,
            biometricUnlockEnabled = lockEnabled && (prefs[Keys.BIOMETRIC_UNLOCK_ENABLED] ?: false),
            allowScreenshots = prefs[Keys.ALLOW_SCREENSHOTS] ?: false,
            failedPinAttempts = prefs[Keys.FAILED_PIN_ATTEMPTS] ?: 0,
            lockoutUntilEpochMs = prefs[Keys.LOCKOUT_UNTIL_MS] ?: 0L,
            exchangeRatesFromUsd = mergedRates,
            exchangeRatesUpdatedAtMs = prefs[Keys.EXCHANGE_RATES_UPDATED_MS],
            recentCurrencies = (prefs[Keys.RECENT_CURRENCIES] ?: emptySet())
                .map { it.uppercase(Locale.US) }
                .sorted(),
            paymentMethods = SavedPaymentMethod.fromJsonArrayString(prefs[Keys.PAYMENT_METHODS_JSON])
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.cadenceDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDefaultCurrency(currencyCode: String) {
        val upper = currencyCode.trim().uppercase(Locale.US)
        if (upper.length != 3) return
        context.cadenceDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_CURRENCY] = upper
            if (upper !in CurrencyCatalog.topCurrencyCodes) {
                val existing = prefs[Keys.RECENT_CURRENCIES] ?: emptySet()
                prefs[Keys.RECENT_CURRENCIES] = (existing + upper).toList().takeLast(6).toSet()
            }
        }
    }

    suspend fun recordRecentCurrency(currencyCode: String) {
        val upper = currencyCode.trim().uppercase(Locale.US)
        if (upper.length != 3 || upper in CurrencyCatalog.topCurrencyCodes) return
        context.cadenceDataStore.edit { prefs ->
            val existing = prefs[Keys.RECENT_CURRENCIES] ?: emptySet()
            prefs[Keys.RECENT_CURRENCIES] = (existing + upper).toList().takeLast(6).toSet()
        }
    }

    suspend fun saveExchangeRates(rates: Map<String, Double>, updatedAtMs: Long) {
        val json = JSONObject()
        rates.forEach { (code, value) ->
            if (code.length == 3 && value.isFinite() && value > 0.0) {
                json.put(code.uppercase(Locale.US), value)
            }
        }
        context.cadenceDataStore.edit { prefs ->
            prefs[Keys.EXCHANGE_RATES_JSON] = json.toString()
            prefs[Keys.EXCHANGE_RATES_UPDATED_MS] = updatedAtMs
        }
    }

    suspend fun setDefaultReminderDays(days: Int) {
        context.cadenceDataStore.edit { it[Keys.DEFAULT_REMINDER_DAYS] = days }
    }

    suspend fun setReminderHour(hour: Int) {
        context.cadenceDataStore.edit { it[Keys.REMINDER_HOUR] = hour.coerceIn(0, 23) }
    }

    suspend fun updateDriveSyncState(email: String?, lastSyncEpochMs: Long?) {
        context.cadenceDataStore.edit { prefs ->
            if (email != null) {
                prefs[Keys.CONNECTED_ACCOUNT_EMAIL] = email
            } else {
                prefs.remove(Keys.CONNECTED_ACCOUNT_EMAIL)
            }
            if (lastSyncEpochMs != null) {
                prefs[Keys.LAST_DRIVE_SYNC_MS] = lastSyncEpochMs
            } else {
                prefs.remove(Keys.LAST_DRIVE_SYNC_MS)
            }
        }
    }

    suspend fun savePinLock(hashBase64: String, saltBase64: String, enableBiometric: Boolean? = null) {
        context.cadenceDataStore.edit { prefs ->
            prefs[Keys.PIN_HASH] = hashBase64
            prefs[Keys.PIN_SALT] = saltBase64
            prefs[Keys.APP_LOCK_ENABLED] = true
            prefs[Keys.FAILED_PIN_ATTEMPTS] = 0
            prefs[Keys.LOCKOUT_UNTIL_MS] = 0L
            if (enableBiometric != null) {
                prefs[Keys.BIOMETRIC_UNLOCK_ENABLED] = enableBiometric
            }
        }
    }

    suspend fun disablePinLock() {
        context.cadenceDataStore.edit { prefs ->
            prefs[Keys.APP_LOCK_ENABLED] = false
            prefs[Keys.BIOMETRIC_UNLOCK_ENABLED] = false
            prefs.remove(Keys.PIN_HASH)
            prefs.remove(Keys.PIN_SALT)
            prefs[Keys.FAILED_PIN_ATTEMPTS] = 0
            prefs[Keys.LOCKOUT_UNTIL_MS] = 0L
        }
    }

    suspend fun setBiometricUnlockEnabled(enabled: Boolean) {
        context.cadenceDataStore.edit { prefs ->
            prefs[Keys.BIOMETRIC_UNLOCK_ENABLED] = enabled
        }
    }

    suspend fun setAllowScreenshots(allowed: Boolean) {
        context.cadenceDataStore.edit { prefs ->
            prefs[Keys.ALLOW_SCREENSHOTS] = allowed
        }
    }

    suspend fun updatePinAttemptState(failedAttempts: Int, lockoutUntilEpochMs: Long) {
        context.cadenceDataStore.edit { prefs ->
            prefs[Keys.FAILED_PIN_ATTEMPTS] = failedAttempts
            prefs[Keys.LOCKOUT_UNTIL_MS] = lockoutUntilEpochMs
        }
    }

    suspend fun getNotifiedCycleKeys(): Set<String> {
        return context.cadenceDataStore.data.first()[Keys.NOTIFIED_CYCLE_KEYS] ?: emptySet()
    }

    suspend fun markCycleNotified(key: String) {
        context.cadenceDataStore.edit { prefs ->
            val current = prefs[Keys.NOTIFIED_CYCLE_KEYS] ?: emptySet()
            val updated = (current + key).toList().takeLast(200).toSet()
            prefs[Keys.NOTIFIED_CYCLE_KEYS] = updated
        }
    }

    suspend fun getAllPaymentMethods(): List<SavedPaymentMethod> {
        val raw = context.cadenceDataStore.data.first()[Keys.PAYMENT_METHODS_JSON]
        return SavedPaymentMethod.fromJsonArrayString(raw)
    }

    suspend fun savePaymentMethod(method: SavedPaymentMethod) {
        val now = System.currentTimeMillis()
        val stamped = method.sanitized().copy(
            updatedAtEpochMs = now,
            isDeleted = false
        )
        context.cadenceDataStore.edit { prefs ->
            val existing = SavedPaymentMethod.fromJsonArrayString(prefs[Keys.PAYMENT_METHODS_JSON])
                .toMutableList()
            val index = existing.indexOfFirst { it.id == stamped.id }
            if (index >= 0) {
                existing[index] = stamped
            } else {
                existing.add(stamped)
            }
            prefs[Keys.PAYMENT_METHODS_JSON] = SavedPaymentMethod.toJsonArrayString(
                existing.sortedWith(
                    compareBy<SavedPaymentMethod> { it.type.ordinal }
                        .thenBy { it.formattedLabel.lowercase(Locale.getDefault()) }
                )
            )
        }
    }

    suspend fun deletePaymentMethod(id: String) {
        val now = System.currentTimeMillis()
        context.cadenceDataStore.edit { prefs ->
            val existing = SavedPaymentMethod.fromJsonArrayString(prefs[Keys.PAYMENT_METHODS_JSON])
                .toMutableList()
            val index = existing.indexOfFirst { it.id == id }
            if (index >= 0) {
                existing[index] = existing[index].copy(
                    isDeleted = true,
                    updatedAtEpochMs = now
                )
                prefs[Keys.PAYMENT_METHODS_JSON] = SavedPaymentMethod.toJsonArrayString(existing)
            }
        }
    }

    suspend fun mergePaymentMethods(
        remoteMethods: List<SavedPaymentMethod>,
        overwriteLocalDeletions: Boolean = false
    ): Int {
        if (remoteMethods.isEmpty()) return 0
        var appliedCount = 0
        context.cadenceDataStore.edit { prefs ->
            val byId = LinkedHashMap<String, SavedPaymentMethod>()
            SavedPaymentMethod.fromJsonArrayString(prefs[Keys.PAYMENT_METHODS_JSON])
                .forEach { byId[it.id] = it }

            for (incomingRaw in remoteMethods) {
                val incoming = incomingRaw.sanitized()
                val existing = byId[incoming.id]
                when {
                    existing == null -> {
                        if (!incoming.isDeleted) {
                            byId[incoming.id] = incoming
                            appliedCount++
                        }
                    }
                    overwriteLocalDeletions && existing.isDeleted && !incoming.isDeleted -> {
                        val restoredTimestamp = maxOf(
                            incoming.updatedAtEpochMs,
                            existing.updatedAtEpochMs + 1L,
                            System.currentTimeMillis()
                        )
                        byId[incoming.id] = incoming.copy(
                            isDeleted = false,
                            updatedAtEpochMs = restoredTimestamp
                        )
                        appliedCount++
                    }
                    incoming.updatedAtEpochMs > existing.updatedAtEpochMs -> {
                        byId[incoming.id] = incoming
                        appliedCount++
                    }
                }
            }

            if (appliedCount > 0) {
                val sorted = byId.values.sortedWith(
                    compareBy<SavedPaymentMethod> { it.type.ordinal }
                        .thenBy { it.formattedLabel.lowercase(Locale.getDefault()) }
                )
                prefs[Keys.PAYMENT_METHODS_JSON] = SavedPaymentMethod.toJsonArrayString(sorted)
            }
        }
        return appliedCount
    }

    private fun parseRatesJson(raw: String?): Map<String, Double> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val json = JSONObject(raw)
            val map = LinkedHashMap<String, Double>()
            val keys = json.keys()
            while (keys.hasNext()) {
                val key = keys.next().uppercase(Locale.US)
                val value = json.optDouble(key, Double.NaN)
                if (key.length == 3 && value.isFinite() && value > 0.0) {
                    map[key] = value
                }
            }
            map
        }.getOrDefault(emptyMap())
    }
}
