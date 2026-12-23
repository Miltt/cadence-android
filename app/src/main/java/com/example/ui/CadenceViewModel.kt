package com.example.ui

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.CadenceApplication
import com.example.ai.DiscoveredServiceInfo
import com.example.ai.ServiceLookupRepository
import com.example.data.currency.CurrencyValidationResult
import com.example.data.currency.ExchangeRateRepository
import com.example.data.currency.ExchangeRateSyncResult
import com.example.data.local.ThemeMode
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.data.model.EntryStatus
import com.example.data.model.RecurringEntry
import com.example.data.model.SavedPaymentMethod
import com.example.data.model.SubscriptionCategory
import com.example.data.repository.CashFlowRepository
import com.example.data.sync.DriveAuthOutcome
import com.example.data.sync.DriveSyncManager
import com.example.data.sync.SyncOperationResult
import com.example.domain.CurrencyConverter
import com.example.domain.RenewalCalculator
import com.example.notifications.RenewalAlertWorker
import com.example.notifications.RenewalNotificationHelper
import com.example.security.AppLockManager
import com.example.security.BiometricAvailability
import com.example.ui.screens.PinFlowMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth

enum class SummaryPeriod(val label: String) {
    MONTHLY("Monthly"),
    YEARLY("Yearly"),
    REMAINING_MONTH("Left This Month")
}

enum class FlowFilter(val label: String) {
    ALL("All"),
    EXPENSES("Expenses"),
    INCOME("Income")
}

enum class SubscriptionFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    TRIALS("Trials"),
    PAUSED("Paused")
}

enum class SubscriptionSort(val label: String) {
    NEXT_BILLING("Next Date"),
    HIGHEST_COST("Highest Amount"),
    NAME("Name A–Z")
}

sealed class SyncUiState {
    data object Idle : SyncUiState()
    data class InProgress(val label: String) : SyncUiState()
    data class Feedback(val message: String, val isError: Boolean) : SyncUiState()
}

sealed interface ServiceLookupUiState {
    data object Idle : ServiceLookupUiState
    data class Loading(val query: String) : ServiceLookupUiState
    data class Success(val info: DiscoveredServiceInfo) : ServiceLookupUiState
    data class Error(val message: String) : ServiceLookupUiState
}

data class DashboardUiState(
    val allSubscriptions: List<RecurringEntry> = emptyList(),
    val filteredSubscriptions: List<RecurringEntry> = emptyList(),
    val dueSoonSubscriptions: List<RecurringEntry> = emptyList(),
    val monthlyTotalCents: Long = 0L,
    val yearlyTotalCents: Long = 0L,
    val remainingMonthCents: Long = 0L,
    val hasIncome: Boolean = false,
    val incomeMonthlyCents: Long = 0L,
    val expenseMonthlyCents: Long = 0L,
    val incomeYearlyCents: Long = 0L,
    val expenseYearlyCents: Long = 0L,
    val incomeRemainingMonthCents: Long = 0L,
    val expenseRemainingMonthCents: Long = 0L,
    val netMonthlyCents: Long = 0L,
    val netYearlyCents: Long = 0L,
    val netRemainingMonthCents: Long = 0L,
    val savingsRatePercent: Int? = null,
    val incomeCount: Int = 0,
    val expenseCount: Int = 0,
    val activeCount: Int = 0,
    val trialCount: Int = 0,
    val summaryPeriod: SummaryPeriod = SummaryPeriod.MONTHLY,
    val flowFilter: FlowFilter = FlowFilter.ALL,
    val filter: SubscriptionFilter = SubscriptionFilter.ALL,
    val sort: SubscriptionSort = SubscriptionSort.NEXT_BILLING,
    val searchQuery: String = "",
    val currencyCode: String = "USD",
    val converter: CurrencyConverter = CurrencyConverter(),
    val hasMixedCurrencies: Boolean = false
)

class CadenceViewModel(
    private val appContext: Context,
    private val cashFlowRepository: CashFlowRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val driveSyncManager: DriveSyncManager,
    private val serviceLookupRepository: ServiceLookupRepository,
    private val exchangeRateRepository: ExchangeRateRepository
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = UserPreferences()
        )

    val allEntries: StateFlow<List<RecurringEntry>> = cashFlowRepository.allEntriesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _summaryPeriod = MutableStateFlow(SummaryPeriod.MONTHLY)
    private val _flowFilter = MutableStateFlow(FlowFilter.ALL)
    private val _filter = MutableStateFlow(SubscriptionFilter.ALL)
    private val _sort = MutableStateFlow(SubscriptionSort.NEXT_BILLING)
    private val _searchQuery = MutableStateFlow("")

    private val _calendarMonth = MutableStateFlow(YearMonth.now())
    val calendarMonth: StateFlow<YearMonth> = _calendarMonth.asStateFlow()

    private val _selectedCalendarDate = MutableStateFlow(LocalDate.now())
    val selectedCalendarDate: StateFlow<LocalDate> = _selectedCalendarDate.asStateFlow()

    private val _selectedInsightCategory = MutableStateFlow<SubscriptionCategory?>(null)
    val selectedInsightCategory: StateFlow<SubscriptionCategory?> = _selectedInsightCategory.asStateFlow()

    private val _syncUiState = MutableStateFlow<SyncUiState>(SyncUiState.Idle)
    val syncUiState: StateFlow<SyncUiState> = _syncUiState.asStateFlow()

    private val _serviceLookupState = MutableStateFlow<ServiceLookupUiState>(ServiceLookupUiState.Idle)
    val serviceLookupState: StateFlow<ServiceLookupUiState> = _serviceLookupState.asStateFlow()

    private val _pendingConsentIntent = MutableStateFlow<PendingIntent?>(null)
    val pendingConsentIntent: StateFlow<PendingIntent?> = _pendingConsentIntent.asStateFlow()

    private var pendingRestoreOnly: Boolean = false

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _lastDeletedId = MutableStateFlow<Long?>(null)
    val lastDeletedId: StateFlow<Long?> = _lastDeletedId.asStateFlow()

    private val _preferencesLoaded = MutableStateFlow(false)
    val preferencesLoaded: StateFlow<Boolean> = _preferencesLoaded.asStateFlow()

    private val _isAppLocked = MutableStateFlow(false)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    private val _activePinFlow = MutableStateFlow<PinFlowMode?>(null)
    val activePinFlow: StateFlow<PinFlowMode?> = _activePinFlow.asStateFlow()

    private val _biometricError = MutableStateFlow<String?>(null)
    val biometricError: StateFlow<String?> = _biometricError.asStateFlow()

    private val _isRefreshingRates = MutableStateFlow(false)
    val isRefreshingRates: StateFlow<Boolean> = _isRefreshingRates.asStateFlow()

    private var suppressNextAutoLock = false

    init {
        viewModelScope.launch {
            val initialPrefs = preferencesRepository.preferencesFlow.first()
            _isAppLocked.value = initialPrefs.appLockEnabled
            _preferencesLoaded.value = true
        }
        viewModelScope.launch {
            runCatching { exchangeRateRepository.refreshIfStale() }
        }
    }

    private val filterControlsFlow = combine(
        _summaryPeriod,
        _flowFilter,
        _filter,
        _sort,
        _searchQuery
    ) { period, flowFilter, filter, sort, query ->
        FilterControls(period, flowFilter, filter, sort, query)
    }

    val dashboardUiState: StateFlow<DashboardUiState> = combine(
        allEntries,
        preferences,
        filterControlsFlow
    ) { entries, prefs, controls ->
        val today = LocalDate.now()
        val currentMonth = YearMonth.from(today)
        val currentYear = today.year
        val mainCurrency = prefs.defaultCurrency
        val converter = prefs.toCurrencyConverter()
        val activeEntries = entries.filter { it.status == EntryStatus.ACTIVE }
        val activeExpenses = activeEntries.filter { !it.isIncome }
        val activeIncome = activeEntries.filter { it.isIncome }
        val hasIncome = entries.any { it.isIncome }

        val expenseMonthly = activeExpenses.sumOf {
            RenewalCalculator.normalizedMonthlyCents(it, mainCurrency, converter) +
                RenewalCalculator.oneTimeInMonthCents(it, currentMonth, mainCurrency, converter)
        }
        val incomeMonthly = activeIncome.sumOf {
            RenewalCalculator.normalizedMonthlyCents(it, mainCurrency, converter) +
                RenewalCalculator.oneTimeInMonthCents(it, currentMonth, mainCurrency, converter)
        }
        val expenseYearly = activeExpenses.sumOf {
            RenewalCalculator.normalizedYearlyCents(it, mainCurrency, converter) +
                RenewalCalculator.oneTimeInYearCents(it, currentYear, mainCurrency, converter)
        }
        val incomeYearly = activeIncome.sumOf {
            RenewalCalculator.normalizedYearlyCents(it, mainCurrency, converter) +
                RenewalCalculator.oneTimeInYearCents(it, currentYear, mainCurrency, converter)
        }
        val expenseRemainingMonth = RenewalCalculator.remainingInCurrentMonthCents(
            entries = activeExpenses,
            today = today,
            targetCurrency = mainCurrency,
            converter = converter
        )
        val incomeRemainingMonth = RenewalCalculator.remainingInCurrentMonthCents(
            entries = activeIncome,
            today = today,
            targetCurrency = mainCurrency,
            converter = converter
        )
        val netMonthly = incomeMonthly - expenseMonthly
        val netYearly = incomeYearly - expenseYearly
        val netRemainingMonth = incomeRemainingMonth - expenseRemainingMonth
        val savingsRate = if (incomeMonthly > 0L) {
            ((netMonthly.toDouble() / incomeMonthly.toDouble()) * 100.0).toInt().coerceIn(-999, 100)
        } else {
            null
        }
        val hasMixed = activeEntries.any { !it.currencyCode.equals(mainCurrency, ignoreCase = true) }

        val dueSoon = activeExpenses
            .filter { entry ->
                val days = RenewalCalculator.daysUntilNextCharge(entry, today)
                days in 0L..7L || (entry.isFreeTrial && days <= 10L)
            }
            .sortedBy { RenewalCalculator.daysUntilNextCharge(it, today) }

        val effectiveFilter = if (controls.flowFilter == FlowFilter.INCOME && controls.filter == SubscriptionFilter.TRIALS) {
            SubscriptionFilter.ALL
        } else {
            controls.filter
        }

        val queryTrimmed = controls.query.trim()
        val filtered = entries
            .filter { entry ->
                when (controls.flowFilter) {
                    FlowFilter.ALL -> true
                    FlowFilter.EXPENSES -> !entry.isIncome
                    FlowFilter.INCOME -> entry.isIncome
                }
            }
            .filter { entry ->
                when (effectiveFilter) {
                    SubscriptionFilter.ALL -> true
                    SubscriptionFilter.ACTIVE -> entry.status == EntryStatus.ACTIVE
                    SubscriptionFilter.TRIALS -> entry.isFreeTrial && entry.status == EntryStatus.ACTIVE
                    SubscriptionFilter.PAUSED -> entry.status == EntryStatus.PAUSED
                }
            }
            .filter { entry ->
                queryTrimmed.isEmpty() ||
                    entry.name.contains(queryTrimmed, ignoreCase = true) ||
                    entry.displayCategoryLabel.contains(queryTrimmed, ignoreCase = true) ||
                    entry.paymentMethodLabel.contains(queryTrimmed, ignoreCase = true) ||
                    entry.currencyCode.contains(queryTrimmed, ignoreCase = true)
            }
            .let { list ->
                when (controls.sort) {
                    SubscriptionSort.NEXT_BILLING -> list.sortedWith(
                        compareBy<RecurringEntry> {
                            when {
                                it.status == EntryStatus.PAUSED -> 2
                                it.isOneTime && RenewalCalculator.daysUntilNextCharge(it, today) < 0L -> 1
                                else -> 0
                            }
                        }.thenBy { entry ->
                            val days = RenewalCalculator.daysUntilNextCharge(entry, today)
                            if (entry.isOneTime && days < 0L) -days else days
                        }
                    )
                    SubscriptionSort.HIGHEST_COST -> list.sortedByDescending { entry ->
                        if (entry.isOneTime) {
                            RenewalCalculator.convertedEntryAmountCents(entry, mainCurrency, converter)
                        } else {
                            RenewalCalculator.normalizedMonthlyCents(entry, mainCurrency, converter)
                        }
                    }
                    SubscriptionSort.NAME -> list.sortedBy { it.name.lowercase() }
                }
            }

        DashboardUiState(
            allSubscriptions = entries,
            filteredSubscriptions = filtered,
            dueSoonSubscriptions = dueSoon,
            monthlyTotalCents = expenseMonthly,
            yearlyTotalCents = expenseYearly,
            remainingMonthCents = expenseRemainingMonth,
            hasIncome = hasIncome,
            incomeMonthlyCents = incomeMonthly,
            expenseMonthlyCents = expenseMonthly,
            incomeYearlyCents = incomeYearly,
            expenseYearlyCents = expenseYearly,
            incomeRemainingMonthCents = incomeRemainingMonth,
            expenseRemainingMonthCents = expenseRemainingMonth,
            netMonthlyCents = netMonthly,
            netYearlyCents = netYearly,
            netRemainingMonthCents = netRemainingMonth,
            savingsRatePercent = savingsRate,
            incomeCount = activeIncome.size,
            expenseCount = activeExpenses.size,
            activeCount = activeEntries.size,
            trialCount = activeExpenses.count { it.isFreeTrial },
            summaryPeriod = controls.period,
            flowFilter = controls.flowFilter,
            filter = effectiveFilter,
            sort = controls.sort,
            searchQuery = controls.query,
            currencyCode = mainCurrency,
            converter = converter,
            hasMixedCurrencies = hasMixed
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DashboardUiState()
    )

    fun observeSubscription(id: Long): StateFlow<RecurringEntry?> =
        cashFlowRepository.observeEntryById(id)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = null
            )

    fun setSummaryPeriod(period: SummaryPeriod) {
        _summaryPeriod.value = period
    }

    fun setFlowFilter(flowFilter: FlowFilter) {
        _flowFilter.value = flowFilter
        if (flowFilter == FlowFilter.INCOME && _filter.value == SubscriptionFilter.TRIALS) {
            _filter.value = SubscriptionFilter.ALL
        }
    }

    fun setFilter(filter: SubscriptionFilter) {
        _filter.value = filter
    }

    fun setSort(sort: SubscriptionSort) {
        _sort.value = sort
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun previousCalendarMonth() {
        val prev = _calendarMonth.value.minusMonths(1)
        _calendarMonth.value = prev
        _selectedCalendarDate.value = prev.atDay(1)
    }

    fun nextCalendarMonth() {
        val next = _calendarMonth.value.plusMonths(1)
        _calendarMonth.value = next
        _selectedCalendarDate.value = next.atDay(1)
    }

    fun jumpCalendarToday() {
        val today = LocalDate.now()
        _calendarMonth.value = YearMonth.from(today)
        _selectedCalendarDate.value = today
    }

    fun selectCalendarDate(date: LocalDate) {
        _selectedCalendarDate.value = date
        if (YearMonth.from(date) != _calendarMonth.value) {
            _calendarMonth.value = YearMonth.from(date)
        }
    }

    fun selectInsightCategory(category: SubscriptionCategory?) {
        _selectedInsightCategory.value =
            if (_selectedInsightCategory.value == category) null else category
    }

    fun saveSubscription(entry: RecurringEntry, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            cashFlowRepository.saveEntry(entry)
            preferencesRepository.recordRecentCurrency(entry.currencyCode)
            RenewalAlertWorker.runImmediateCheck(appContext)
            _snackbarMessage.value = if (entry.id == 0L) {
                "Added ${entry.name}"
            } else {
                "Updated ${entry.name}"
            }
            onSaved()
        }
    }

    fun deleteSubscription(entry: RecurringEntry, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            cashFlowRepository.softDelete(entry.id)
            _lastDeletedId.value = entry.id
            _snackbarMessage.value = "Removed ${entry.name}"
            onDeleted()
        }
    }

    fun undoLastDelete() {
        val deletedId = _lastDeletedId.value ?: return
        viewModelScope.launch {
            cashFlowRepository.restoreDeleted(deletedId)
            _lastDeletedId.value = null
            RenewalAlertWorker.runImmediateCheck(appContext)
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
        _lastDeletedId.value = null
    }

    fun togglePause(entry: RecurringEntry) {
        viewModelScope.launch {
            cashFlowRepository.togglePause(entry)
            val paused = entry.status != EntryStatus.PAUSED
            _snackbarMessage.value = if (paused) "Paused ${entry.name}" else "Resumed ${entry.name}"
            if (!paused) {
                RenewalAlertWorker.runImmediateCheck(appContext)
            }
        }
    }

    fun markPaidAndAdvance(entry: RecurringEntry) {
        if (entry.isOneTime) return
        viewModelScope.launch {
            cashFlowRepository.markPaidAndAdvance(entry)
            if (!entry.isIncome) {
                RenewalAlertWorker.runImmediateCheck(appContext)
            }
            _snackbarMessage.value = if (entry.isIncome) {
                "Marked ${entry.name} received and advanced next payday"
            } else {
                "Marked ${entry.name} paid and advanced next billing date"
            }
        }
    }

    fun convertTrialToPaid(entry: RecurringEntry) {
        viewModelScope.launch {
            cashFlowRepository.convertTrialToPaid(entry)
            RenewalAlertWorker.runImmediateCheck(appContext)
            _snackbarMessage.value = "Converted ${entry.name} to an active paid subscription"
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setDefaultCurrency(currencyCode: String) {
        viewModelScope.launch { preferencesRepository.setDefaultCurrency(currencyCode) }
    }

    fun savePaymentMethod(method: SavedPaymentMethod) {
        val isNew = preferences.value.activePaymentMethods.none { it.id == method.id }
        viewModelScope.launch {
            preferencesRepository.savePaymentMethod(method)
            _snackbarMessage.value = if (isNew) {
                "Saved ${method.formattedLabel}"
            } else {
                "Updated ${method.formattedLabel}"
            }
        }
    }

    fun deletePaymentMethod(id: String) {
        val label = preferences.value.activePaymentMethods.firstOrNull { it.id == id }?.formattedLabel
        viewModelScope.launch {
            preferencesRepository.deletePaymentMethod(id)
            _snackbarMessage.value = label?.let { "Removed $it" } ?: "Payment method removed"
        }
    }

    fun refreshExchangeRates() {
        if (_isRefreshingRates.value) return
        viewModelScope.launch {
            _isRefreshingRates.value = true
            when (val result = exchangeRateRepository.refreshRatesNow()) {
                is ExchangeRateSyncResult.Success -> {
                    _snackbarMessage.value =
                        "Updated live exchange rates for ${result.currencyCount} currencies"
                }
                is ExchangeRateSyncResult.Failure -> {
                    _snackbarMessage.value = result.message
                }
            }
            _isRefreshingRates.value = false
        }
    }

    suspend fun validateCurrencyOnline(rawCode: String): CurrencyValidationResult {
        return exchangeRateRepository.validateCurrencyOnline(rawCode)
    }

    fun setDefaultReminderDays(days: Int) {
        viewModelScope.launch {
            preferencesRepository.setDefaultReminderDays(days)
            RenewalAlertWorker.runImmediateCheck(appContext)
        }
    }

    fun startDriveSync(restoreOnly: Boolean = false) {
        pendingRestoreOnly = restoreOnly
        _syncUiState.value = SyncUiState.InProgress(
            if (restoreOnly) "Connecting to Google Drive…" else "Authorizing Google Drive…"
        )
        viewModelScope.launch {
            when (val auth = driveSyncManager.requestDriveAuthorization()) {
                is DriveAuthOutcome.Authorized -> {
                    executeDriveSync(auth.accessToken, restoreOnly)
                }
                is DriveAuthOutcome.NeedsConsent -> {
                    _pendingConsentIntent.value = auth.pendingIntent
                }
                is DriveAuthOutcome.Error -> {
                    _syncUiState.value = SyncUiState.Feedback(auth.message, isError = true)
                }
            }
        }
    }

    fun consumePendingConsentIntent() {
        _pendingConsentIntent.value = null
    }

    fun onDriveConsentResult(resultCode: Int, resultIntent: Intent?) {
        when (val outcome = driveSyncManager.extractAuthorizationFromConsentResult(resultCode, resultIntent)) {
            is DriveAuthOutcome.Authorized -> {
                viewModelScope.launch {
                    executeDriveSync(outcome.accessToken, pendingRestoreOnly)
                }
            }
            is DriveAuthOutcome.Error -> {
                _syncUiState.value = SyncUiState.Feedback(outcome.message, isError = true)
            }
            is DriveAuthOutcome.NeedsConsent -> {
                _pendingConsentIntent.value = outcome.pendingIntent
            }
        }
    }

    fun onDriveConsentLaunchFailed(reason: String?) {
        _syncUiState.value = SyncUiState.Feedback(
            reason?.takeIf { it.isNotBlank() }
                ?: "Could not open Google Drive authorization dialog.",
            isError = true
        )
    }

    private suspend fun executeDriveSync(accessToken: String, restoreOnly: Boolean) {
        _syncUiState.value = SyncUiState.InProgress(
            if (restoreOnly) "Restoring backup from Drive…" else "Syncing with Google Drive…"
        )
        when (val result = driveSyncManager.syncWithDrive(accessToken, restoreOnly)) {
            is SyncOperationResult.Success -> {
                _syncUiState.value = SyncUiState.Feedback(result.message, isError = false)
                RenewalAlertWorker.runImmediateCheck(appContext)
            }
            is SyncOperationResult.Error -> {
                _syncUiState.value = SyncUiState.Feedback(result.message, isError = true)
            }
        }
    }

    fun disconnectDrive() {
        viewModelScope.launch {
            driveSyncManager.disconnectDrive()
            _syncUiState.value = SyncUiState.Feedback("Disconnected Google Drive sync.", isError = false)
        }
    }

    fun exportBackupJson(uri: Uri) {
        _syncUiState.value = SyncUiState.InProgress("Exporting JSON backup…")
        viewModelScope.launch {
            driveSyncManager.exportBackupToUri(uri)
                .onSuccess { count ->
                    _syncUiState.value = SyncUiState.Feedback(
                        "Exported $count subscription(s) to JSON backup.",
                        isError = false
                    )
                }
                .onFailure { err ->
                    _syncUiState.value = SyncUiState.Feedback(
                        err.localizedMessage ?: "Failed to export backup.",
                        isError = true
                    )
                }
        }
    }

    fun importBackupJson(uri: Uri) {
        _syncUiState.value = SyncUiState.InProgress("Importing JSON backup…")
        viewModelScope.launch {
            driveSyncManager.importBackupFromUri(uri)
                .onSuccess { count ->
                    RenewalAlertWorker.runImmediateCheck(appContext)
                    _syncUiState.value = SyncUiState.Feedback(
                        "Imported $count updated record(s) from backup.",
                        isError = false
                    )
                }
                .onFailure { err ->
                    _syncUiState.value = SyncUiState.Feedback(
                        err.localizedMessage ?: "Failed to import backup file.",
                        isError = true
                    )
                }
        }
    }

    fun lookupServiceOnline(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _serviceLookupState.value = ServiceLookupUiState.Error(
                "Enter a service name or website URL first."
            )
            return
        }
        viewModelScope.launch {
            _serviceLookupState.value = ServiceLookupUiState.Loading(trimmed)
            try {
                val info = serviceLookupRepository.lookupService(
                    query = trimmed,
                    preferredCurrency = preferences.value.defaultCurrency
                )
                _serviceLookupState.value = ServiceLookupUiState.Success(info)
            } catch (e: TimeoutCancellationException) {
                Log.e("CadenceViewModel", "Online service lookup timed out", e)
                _serviceLookupState.value = ServiceLookupUiState.Error(
                    "Search timed out. Check your connection and try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("CadenceViewModel", "Online service lookup failed", e)
                _serviceLookupState.value = ServiceLookupUiState.Error(
                    e.localizedMessage ?: "Couldn't look up \"$trimmed\" right now."
                )
            }
        }
    }

    fun lookupDirectWebsite(urlOrDomain: String) {
        val trimmed = urlOrDomain.trim()
        if (trimmed.isEmpty()) {
            _serviceLookupState.value = ServiceLookupUiState.Error(
                "Enter a website URL like https://nextdns.io first."
            )
            return
        }
        viewModelScope.launch {
            _serviceLookupState.value = ServiceLookupUiState.Loading(trimmed)
            try {
                val info = serviceLookupRepository.lookupDirectWebsite(trimmed)
                _serviceLookupState.value = ServiceLookupUiState.Success(info)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("CadenceViewModel", "Direct website lookup failed", e)
                _serviceLookupState.value = ServiceLookupUiState.Error(
                    e.localizedMessage ?: "Couldn't fetch website info for \"$trimmed\"."
                )
            }
        }
    }

    fun clearServiceLookup() {
        _serviceLookupState.value = ServiceLookupUiState.Idle
    }

    fun suppressNextAutoLockOnce() {
        suppressNextAutoLock = true
    }

    fun onAppBackgrounded() {
        if (suppressNextAutoLock) {
            return
        }
        if (preferences.value.appLockEnabled) {
            _activePinFlow.value = null
            _biometricError.value = null
            _isAppLocked.value = true
        }
    }

    fun onAppResumed() {
        suppressNextAutoLock = false
    }

    fun lockNow() {
        if (preferences.value.appLockEnabled) {
            _activePinFlow.value = null
            _biometricError.value = null
            _isAppLocked.value = true
        }
    }

    fun startPinFlow(mode: PinFlowMode) {
        _biometricError.value = null
        _activePinFlow.value = mode
    }

    fun cancelPinFlow() {
        _activePinFlow.value = null
    }

    fun onBiometricUnlockSucceeded() {
        _biometricError.value = null
        _isAppLocked.value = false
        viewModelScope.launch {
            preferencesRepository.updatePinAttemptState(failedAttempts = 0, lockoutUntilEpochMs = 0L)
        }
    }

    fun onBiometricError(message: String) {
        _biometricError.value = message
    }

    fun clearBiometricError() {
        _biometricError.value = null
    }

    suspend fun verifyPin(pin: String, isUnlockAttempt: Boolean): Boolean {
        val prefs = preferences.value
        val now = System.currentTimeMillis()
        if (now < prefs.lockoutUntilEpochMs) {
            return false
        }

        val matches = withContext(Dispatchers.Default) {
            AppLockManager.verifyPin(pin, prefs.pinHash, prefs.pinSalt)
        }

        if (matches) {
            preferencesRepository.updatePinAttemptState(failedAttempts = 0, lockoutUntilEpochMs = 0L)
            if (isUnlockAttempt) {
                _biometricError.value = null
                _isAppLocked.value = false
            }
            return true
        }

        val nextFailures = prefs.failedPinAttempts + 1
        val nextLockout = if (nextFailures >= AppLockManager.MAX_FAILED_ATTEMPTS) {
            now + AppLockManager.LOCKOUT_DURATION_MS
        } else {
            0L
        }
        val storedFailures = if (nextLockout > 0L) 0 else nextFailures
        preferencesRepository.updatePinAttemptState(storedFailures, nextLockout)
        return false
    }

    fun saveNewPin(pin: String) {
        viewModelScope.launch {
            val record = withContext(Dispatchers.Default) {
                AppLockManager.hashPin(pin)
            }
            val isFirstSetup = !preferences.value.appLockEnabled
            val canUseBiometrics = AppLockManager.checkBiometricAvailability(appContext) ==
                BiometricAvailability.AVAILABLE
            preferencesRepository.savePinLock(
                hashBase64 = record.hashBase64,
                saltBase64 = record.saltBase64,
                enableBiometric = if (isFirstSetup) canUseBiometrics else null
            )
            _activePinFlow.value = null
            _isAppLocked.value = false
            _snackbarMessage.value = if (isFirstSetup) {
                if (canUseBiometrics) "PIN lock and biometric unlock enabled"
                else "PIN lock enabled"
            } else {
                "PIN updated successfully"
            }
        }
    }

    fun disablePinLock() {
        viewModelScope.launch {
            preferencesRepository.disablePinLock()
            _activePinFlow.value = null
            _isAppLocked.value = false
            _snackbarMessage.value = "App lock disabled"
        }
    }

    fun setBiometricUnlockEnabled(enabled: Boolean) {
        if (!preferences.value.appLockEnabled) return
        viewModelScope.launch {
            preferencesRepository.setBiometricUnlockEnabled(enabled)
            _snackbarMessage.value = if (enabled) {
                "Biometric unlock enabled"
            } else {
                "Biometric unlock disabled"
            }
        }
    }

    fun setAllowScreenshots(allowed: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAllowScreenshots(allowed)
            _snackbarMessage.value = if (allowed) {
                "Screenshots enabled"
            } else {
                "Screenshots blocked while App Lock is on"
            }
        }
    }

    fun sendTestAlert(): Boolean {
        val sent = RenewalNotificationHelper.postTestNotification(
            appContext,
            preferences.value.defaultCurrency
        )
        _snackbarMessage.value = if (sent) {
            "Test renewal alert sent!"
        } else {
            "Enable notification permission first to receive alerts."
        }
        return sent
    }

    private data class FilterControls(
        val period: SummaryPeriod,
        val flowFilter: FlowFilter,
        val filter: SubscriptionFilter,
        val sort: SubscriptionSort,
        val query: String
    )

    companion object {
        fun factory(application: CadenceApplication): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return CadenceViewModel(
                        appContext = application.applicationContext,
                        cashFlowRepository = application.cashFlowRepository,
                        preferencesRepository = application.preferencesRepository,
                        driveSyncManager = application.driveSyncManager,
                        serviceLookupRepository = application.serviceLookupRepository,
                        exchangeRateRepository = application.exchangeRateRepository
                    ) as T
                }
            }
    }
}
