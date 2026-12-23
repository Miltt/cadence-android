package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ai.configureAppCheck
import com.example.notifications.RenewalNotificationHelper
import com.example.security.AppLockManager
import com.example.security.BiometricAvailability
import com.example.ui.CadenceViewModel
import com.example.ui.navigation.CalendarRoute
import com.example.ui.navigation.DashboardRoute
import com.example.ui.navigation.InsightsRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.navigation.SubscriptionDetailRoute
import com.example.ui.navigation.SubscriptionEditorRoute
import com.example.ui.screens.AppLockScreen
import com.example.ui.screens.CalendarScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.InsightsScreen
import com.example.ui.screens.PinFlowMode
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SubscriptionDetailScreen
import com.example.ui.screens.SubscriptionEditorScreen
import com.example.ui.theme.CadenceTheme
import java.time.LocalDate

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent before any UI, ViewModels, or AI calls.
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        val app = application as CadenceApplication
        setContent {
            val viewModel: CadenceViewModel = viewModel(factory = CadenceViewModel.factory(app))
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            val prefsLoaded by viewModel.preferencesLoaded.collectAsStateWithLifecycle()
            val isAppLocked by viewModel.isAppLocked.collectAsStateWithLifecycle()
            val activePinFlow by viewModel.activePinFlow.collectAsStateWithLifecycle()
            val biometricError by viewModel.biometricError.collectAsStateWithLifecycle()

            // Prevent screenshots and task-switcher previews while App Lock is enabled unless allowed
            val shouldSecureWindow = prefs.appLockEnabled && !prefs.allowScreenshots
            LaunchedEffect(shouldSecureWindow) {
                if (shouldSecureWindow) {
                    window.setFlags(
                        WindowManager.LayoutParams.FLAG_SECURE,
                        WindowManager.LayoutParams.FLAG_SECURE
                    )
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            var biometricAvailability by remember {
                mutableStateOf(AppLockManager.checkBiometricAvailability(this))
            }

            // Re-lock automatically when app moves to background (not on screen rotation)
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_STOP -> {
                            if (!isChangingConfigurations) {
                                viewModel.onAppBackgrounded()
                            }
                        }
                        Lifecycle.Event.ON_RESUME -> {
                            biometricAvailability = AppLockManager.checkBiometricAvailability(this@MainActivity)
                            viewModel.onAppResumed()
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            CadenceTheme(themeMode = prefs.themeMode) {
                val canPromptBiometric = prefs.biometricUnlockEnabled &&
                    biometricAvailability == BiometricAvailability.AVAILABLE

                when {
                    !prefsLoaded -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                        )
                    }
                    isAppLocked && prefs.appLockEnabled -> {
                        AppLockScreen(
                            mode = PinFlowMode.UNLOCK,
                            biometricEnabled = canPromptBiometric,
                            lockoutUntilEpochMs = prefs.lockoutUntilEpochMs,
                            onVerifyPin = { pin -> viewModel.verifyPin(pin, isUnlockAttempt = true) },
                            onSetNewPin = {},
                            onDisablePin = {},
                            onTriggerBiometric = {
                                if (canPromptBiometric) {
                                    AppLockManager.promptBiometricUnlock(
                                        activity = this,
                                        onSuccess = viewModel::onBiometricUnlockSucceeded,
                                        onError = viewModel::onBiometricError
                                    )
                                }
                            },
                            externalError = biometricError,
                            onClearExternalError = viewModel::clearBiometricError
                        )
                    }
                    activePinFlow != null -> {
                        AppLockScreen(
                            mode = activePinFlow!!,
                            biometricEnabled = false,
                            lockoutUntilEpochMs = prefs.lockoutUntilEpochMs,
                            onVerifyPin = { pin -> viewModel.verifyPin(pin, isUnlockAttempt = false) },
                            onSetNewPin = viewModel::saveNewPin,
                            onDisablePin = viewModel::disablePinLock,
                            onTriggerBiometric = {},
                            onCancel = viewModel::cancelPinFlow
                        )
                    }
                    else -> {
                        CadenceApp(
                            viewModel = viewModel,
                            biometricAvailability = biometricAvailability
                        )
                    }
                }
            }
        }
    }
}

private data class TopLevelTab(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

@Composable
fun CadenceApp(
    viewModel: CadenceViewModel,
    biometricAvailability: BiometricAvailability
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val dashboardState by viewModel.dashboardUiState.collectAsStateWithLifecycle()
    val allEntries by viewModel.allEntries.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val calendarMonth by viewModel.calendarMonth.collectAsStateWithLifecycle()
    val selectedCalendarDate by viewModel.selectedCalendarDate.collectAsStateWithLifecycle()
    val selectedInsightCategory by viewModel.selectedInsightCategory.collectAsStateWithLifecycle()
    val syncUiState by viewModel.syncUiState.collectAsStateWithLifecycle()
    val serviceLookupState by viewModel.serviceLookupState.collectAsStateWithLifecycle()
    val isRefreshingRates by viewModel.isRefreshingRates.collectAsStateWithLifecycle()
    val pendingConsent by viewModel.pendingConsentIntent.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val lastDeletedId by viewModel.lastDeletedId.collectAsStateWithLifecycle()

    val currencyConverter = remember(
        preferences.exchangeRatesFromUsd,
        preferences.exchangeRatesUpdatedAtMs
    ) {
        preferences.toCurrencyConverter()
    }

    var hasNotifPermission by remember {
        mutableStateOf(RenewalNotificationHelper.hasNotificationPermission(context))
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted || RenewalNotificationHelper.hasNotificationPermission(context)
    }

    val driveConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onDriveConsentResult(result.resultCode, result.data)
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackupJson(uri)
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importBackupJson(uri)
        }
    }

    LaunchedEffect(pendingConsent) {
        val intent = pendingConsent ?: return@LaunchedEffect
        viewModel.consumePendingConsentIntent()
        viewModel.suppressNextAutoLockOnce()
        runCatching {
            driveConsentLauncher.launch(IntentSenderRequest.Builder(intent.intentSender).build())
        }.onFailure { err ->
            viewModel.onDriveConsentLaunchFailed(err.localizedMessage)
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = msg,
            actionLabel = if (lastDeletedId != null) "Undo" else null,
            duration = SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed) {
            viewModel.undoLastDelete()
        }
        viewModel.clearSnackbar()
    }

    val tabs = remember {
        listOf(
            TopLevelTab(
                route = DashboardRoute,
                labelRes = R.string.nav_subscriptions,
                selectedIcon = Icons.Filled.CreditCard,
                unselectedIcon = Icons.Outlined.CreditCard,
                tag = "nav_tab_subscriptions"
            ),
            TopLevelTab(
                route = CalendarRoute,
                labelRes = R.string.nav_calendar,
                selectedIcon = Icons.Filled.CalendarMonth,
                unselectedIcon = Icons.Outlined.CalendarMonth,
                tag = "nav_tab_calendar"
            ),
            TopLevelTab(
                route = InsightsRoute,
                labelRes = R.string.nav_insights,
                selectedIcon = Icons.Filled.PieChart,
                unselectedIcon = Icons.Outlined.PieChart,
                tag = "nav_tab_insights"
            ),
            TopLevelTab(
                route = SettingsRoute,
                labelRes = R.string.nav_settings,
                selectedIcon = Icons.Filled.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                tag = "nav_tab_settings"
            )
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isTopLevel = currentDestination == null ||
        currentDestination.hasRoute<DashboardRoute>() ||
        currentDestination.hasRoute<CalendarRoute>() ||
        currentDestination.hasRoute<InsightsRoute>() ||
        currentDestination.hasRoute<SettingsRoute>()

    val showFab = currentDestination == null ||
        currentDestination.hasRoute<DashboardRoute>() ||
        currentDestination.hasRoute<CalendarRoute>()

    fun navigateTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavRail && isTopLevel) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    tabs.forEach { tab ->
                        val selected = currentDestination?.hasRoute(tab.route::class) == true
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTopLevel(tab.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = stringResource(tab.labelRes)
                                )
                            },
                            label = { Text(stringResource(tab.labelRes)) },
                            modifier = Modifier.testTag(tab.tag)
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                floatingActionButton = {
                    if (showFab && dashboardState.allSubscriptions.isNotEmpty()) {
                        FloatingActionButton(
                            onClick = { navController.navigate(SubscriptionEditorRoute(entryId = null)) },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("add_subscription_fab")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = stringResource(R.string.dashboard_add_subscription)
                            )
                        }
                    }
                },
                bottomBar = {
                    if (!useNavRail && isTopLevel) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            tabs.forEach { tab ->
                                val selected = currentDestination?.hasRoute(tab.route::class) == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    modifier = Modifier.testTag(tab.tag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = DashboardRoute,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    composable<DashboardRoute> {
                        DashboardScreen(
                            uiState = dashboardState,
                            onSelectSummaryPeriod = viewModel::setSummaryPeriod,
                            onSelectFlowFilter = viewModel::setFlowFilter,
                            onSelectFilter = viewModel::setFilter,
                            onSelectSort = viewModel::setSort,
                            onSearchQueryChange = viewModel::setSearchQuery,
                            onOpenDetail = { id ->
                                navController.navigate(SubscriptionDetailRoute(entryId = id))
                            },
                            onAddSubscription = {
                                navController.navigate(SubscriptionEditorRoute(entryId = null))
                            },
                            onRestoreFromDrive = {
                                viewModel.startDriveSync(restoreOnly = true)
                                navigateTopLevel(SettingsRoute)
                            }
                        )
                    }

                    composable<CalendarRoute> {
                        CalendarScreen(
                            entries = allEntries,
                            currentMonth = calendarMonth,
                            selectedDate = selectedCalendarDate,
                            currencyCode = preferences.defaultCurrency,
                            converter = currencyConverter,
                            onPreviousMonth = viewModel::previousCalendarMonth,
                            onNextMonth = viewModel::nextCalendarMonth,
                            onJumpToday = viewModel::jumpCalendarToday,
                            onSelectDate = viewModel::selectCalendarDate,
                            onOpenDetail = { id ->
                                navController.navigate(SubscriptionDetailRoute(entryId = id))
                            }
                        )
                    }

                    composable<InsightsRoute> {
                        InsightsScreen(
                            entries = allEntries,
                            selectedCategory = selectedInsightCategory,
                            currencyCode = preferences.defaultCurrency,
                            converter = currencyConverter,
                            onSelectCategory = viewModel::selectInsightCategory,
                            onOpenDetail = { id ->
                                navController.navigate(SubscriptionDetailRoute(entryId = id))
                            }
                        )
                    }

                    composable<SettingsRoute> {
                        SettingsScreen(
                            preferences = preferences,
                            syncUiState = syncUiState,
                            hasNotificationPermission = hasNotifPermission,
                            biometricAvailability = biometricAvailability,
                            onTogglePinLock = { enabled ->
                                if (enabled) {
                                    viewModel.startPinFlow(PinFlowMode.SETUP)
                                } else {
                                    viewModel.startPinFlow(PinFlowMode.DISABLE)
                                }
                            },
                            onChangePin = { viewModel.startPinFlow(PinFlowMode.CHANGE) },
                            onToggleBiometricUnlock = viewModel::setBiometricUnlockEnabled,
                            onToggleAllowScreenshots = viewModel::setAllowScreenshots,
                            onLockNow = viewModel::lockNow,
                            onSyncNow = { viewModel.startDriveSync(restoreOnly = false) },
                            onRestoreFromDrive = { viewModel.startDriveSync(restoreOnly = true) },
                            onDisconnectDrive = viewModel::disconnectDrive,
                            onExportJson = {
                                viewModel.suppressNextAutoLockOnce()
                                exportBackupLauncher.launch("cadence_backup_${LocalDate.now()}.json")
                            },
                            onImportJson = {
                                viewModel.suppressNextAutoLockOnce()
                                importBackupLauncher.launch(arrayOf("application/json", "*/*"))
                            },
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    viewModel.suppressNextAutoLockOnce()
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    hasNotifPermission = true
                                }
                            },
                            onSelectDefaultReminderDays = viewModel::setDefaultReminderDays,
                            onSendTestAlert = {
                                if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    viewModel.suppressNextAutoLockOnce()
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.sendTestAlert()
                                }
                            },
                            onSelectThemeMode = viewModel::setThemeMode,
                            onSelectCurrency = viewModel::setDefaultCurrency,
                            isRefreshingRates = isRefreshingRates,
                            onRefreshExchangeRates = viewModel::refreshExchangeRates,
                            onValidateCurrencyOnline = viewModel::validateCurrencyOnline,
                            onSavePaymentMethod = viewModel::savePaymentMethod,
                            onDeletePaymentMethod = viewModel::deletePaymentMethod
                        )
                    }

                    composable<SubscriptionEditorRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<SubscriptionEditorRoute>()
                        val existingEntry by remember(route.entryId) {
                            if (route.entryId != null) viewModel.observeSubscription(route.entryId)
                            else kotlinx.coroutines.flow.MutableStateFlow(null)
                        }.collectAsStateWithLifecycle()

                        SubscriptionEditorScreen(
                            existingEntry = existingEntry,
                            defaultCurrency = preferences.defaultCurrency,
                            recentCurrencies = preferences.recentCurrencies,
                            savedPaymentMethods = preferences.activePaymentMethods,
                            converter = currencyConverter,
                            defaultReminderDays = preferences.defaultReminderDays,
                            serviceLookupState = serviceLookupState,
                            onLookupServiceOnline = viewModel::lookupServiceOnline,
                            onLookupDirectWebsite = viewModel::lookupDirectWebsite,
                            onClearServiceLookup = viewModel::clearServiceLookup,
                            onValidateCurrencyOnline = viewModel::validateCurrencyOnline,
                            onDismiss = { navController.popBackStack() },
                            onSave = { entry ->
                                if (!hasNotifPermission &&
                                    entry.remindersEnabled &&
                                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                                ) {
                                    viewModel.suppressNextAutoLockOnce()
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                viewModel.saveSubscription(entry) {
                                    navController.popBackStack()
                                }
                            }
                        )
                    }

                    composable<SubscriptionDetailRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<SubscriptionDetailRoute>()
                        val entry by remember(route.entryId) {
                            viewModel.observeSubscription(route.entryId)
                        }.collectAsStateWithLifecycle()

                        SubscriptionDetailScreen(
                            entry = entry,
                            mainCurrency = preferences.defaultCurrency,
                            converter = currencyConverter,
                            onBack = { navController.popBackStack() },
                            onEdit = { id ->
                                navController.navigate(SubscriptionEditorRoute(entryId = id))
                            },
                            onMarkPaid = viewModel::markPaidAndAdvance,
                            onConvertTrial = viewModel::convertTrialToPaid,
                            onTogglePause = viewModel::togglePause,
                            onDelete = { toDelete ->
                                viewModel.deleteSubscription(toDelete) {
                                    navController.popBackStack()
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
