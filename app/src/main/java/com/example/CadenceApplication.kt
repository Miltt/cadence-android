package com.example

import android.app.Application
import com.example.ai.ServiceLookupRepository
import com.example.data.currency.ExchangeRateRepository
import com.example.data.local.CadenceDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.repository.CashFlowRepository
import com.example.data.sync.DriveSyncManager
import com.example.notifications.RenewalAlertWorker
import com.example.notifications.RenewalNotificationHelper

class CadenceApplication : Application() {

    lateinit var database: CadenceDatabase
        private set
    lateinit var preferencesRepository: UserPreferencesRepository
        private set
    lateinit var cashFlowRepository: CashFlowRepository
        private set
    lateinit var driveSyncManager: DriveSyncManager
        private set
    lateinit var exchangeRateRepository: ExchangeRateRepository
        private set
    val serviceLookupRepository: ServiceLookupRepository by lazy {
        ServiceLookupRepository()
    }

    override fun onCreate() {
        super.onCreate()
        database = CadenceDatabase.getInstance(this)
        preferencesRepository = UserPreferencesRepository(this)
        cashFlowRepository = CashFlowRepository(database.recurringEntryDao())
        driveSyncManager = DriveSyncManager(
            context = this,
            cashFlowRepository = cashFlowRepository,
            preferencesRepository = preferencesRepository
        )
        exchangeRateRepository = ExchangeRateRepository(preferencesRepository)

        RenewalNotificationHelper.ensureChannels(this)
        runCatching {
            RenewalAlertWorker.schedulePeriodicChecks(this)
        }
    }
}
