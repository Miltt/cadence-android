package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.DiscoveredPlan
import com.example.ai.DiscoveredServiceInfo
import com.example.data.catalog.PopularServiceCatalog
import com.example.data.catalog.ServiceLogoHelper
import com.example.data.catalog.ServicePreset
import com.example.data.currency.CurrencyValidationResult
import com.example.data.model.BillingCycle
import com.example.data.model.CashFlowType
import com.example.data.model.EntryStatus
import com.example.data.model.EntrySubtype
import com.example.data.model.IncomeGroup
import com.example.data.model.RecurringEntry
import com.example.data.model.SavedPaymentMethod
import com.example.data.model.SubscriptionCategory
import com.example.domain.CurrencyCatalog
import com.example.domain.CurrencyConverter
import com.example.domain.RenewalCalculator
import com.example.ui.ServiceLookupUiState
import com.example.ui.components.CadenceCard
import com.example.ui.components.CurrencyPickerDialog
import com.example.ui.components.ServiceAvatarBadge
import com.example.ui.components.categoryIcon
import com.example.ui.components.incomeSubtypeIcon
import com.example.ui.components.paymentMethodIcon
import com.example.ui.theme.MonoChipTextStyle
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionEditorScreen(
    existingEntry: RecurringEntry?,
    defaultCurrency: String,
    recentCurrencies: List<String>,
    savedPaymentMethods: List<SavedPaymentMethod> = emptyList(),
    converter: CurrencyConverter,
    defaultReminderDays: Int,
    serviceLookupState: ServiceLookupUiState,
    onLookupServiceOnline: (String) -> Unit,
    onLookupDirectWebsite: (String) -> Unit,
    onClearServiceLookup: () -> Unit,
    onValidateCurrencyOnline: suspend (String) -> CurrencyValidationResult,
    onDismiss: () -> Unit,
    onSave: (RecurringEntry) -> Unit
) {
    val isEditing = existingEntry != null

    var flowType by remember { mutableStateOf(CashFlowType.EXPENSE) }
    var incomeSubtype by remember { mutableStateOf(EntrySubtype.SALARY) }
    var name by remember { mutableStateOf("") }
    var catalogKey by remember { mutableStateOf<String?>(null) }
    var amountText by remember { mutableStateOf("") }
    var currencyCode by remember { mutableStateOf(defaultCurrency) }
    var billingCycle by remember { mutableStateOf(BillingCycle.MONTHLY) }
    var customCycleDaysText by remember { mutableStateOf("30") }
    var nextBillingDate by remember { mutableStateOf(LocalDate.now().plusDays(7)) }
    var category by remember { mutableStateOf(SubscriptionCategory.SOFTWARE_SAAS) }
    var paymentMethod by remember { mutableStateOf("") }
    var websiteUrl by remember { mutableStateOf("") }
    var logoUrl by remember { mutableStateOf("") }
    var isFreeTrial by remember { mutableStateOf(false) }
    var trialEndDate by remember { mutableStateOf(LocalDate.now().plusDays(7)) }
    var remindersEnabled by remember { mutableStateOf(true) }
    var reminderDaysBefore by remember { mutableIntStateOf(defaultReminderDays) }
    var colorHex by remember { mutableLongStateOf(PopularServiceCatalog.accentPalette.first()) }
    var userPickedColor by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }

    var catalogSearch by remember { mutableStateOf("") }
    var showBillingDatePicker by remember { mutableStateOf(false) }
    var showTrialDatePicker by remember { mutableStateOf(false) }
    var showCurrencyPicker by remember { mutableStateOf(false) }
    var nameError by remember { mutableStateOf(false) }
    var amountError by remember { mutableStateOf(false) }
    var initialized by remember { mutableStateOf(false) }
    var appliedLookupRef by remember { mutableStateOf<DiscoveredServiceInfo?>(null) }
    var selectedPlanIndex by remember { mutableIntStateOf(0) }

    val isIncome = flowType == CashFlowType.INCOME

    val quickCurrencyCodes = remember(currencyCode, recentCurrencies) {
        CurrencyCatalog.quickSelectCodes(currencyCode, recentCurrencies)
    }

    DisposableEffect(Unit) {
        onDispose { onClearServiceLookup() }
    }

    LaunchedEffect(existingEntry) {
        if (existingEntry != null && !initialized) {
            flowType = existingEntry.flowType
            if (existingEntry.entrySubtype.isIncomeType) {
                incomeSubtype = existingEntry.entrySubtype
            }
            name = existingEntry.name
            catalogKey = existingEntry.catalogKey
            amountText = String.format(Locale.US, "%.2f", existingEntry.amountCents / 100.0)
            currencyCode = existingEntry.currencyCode
            billingCycle = existingEntry.billingCycle
            customCycleDaysText = existingEntry.customCycleDays.toString()
            nextBillingDate = LocalDate.ofEpochDay(existingEntry.nextBillingDateEpochDay)
            category = existingEntry.category
            paymentMethod = existingEntry.paymentMethodLabel
            websiteUrl = existingEntry.websiteUrl
            logoUrl = existingEntry.logoUrl
            isFreeTrial = existingEntry.isFreeTrial
            trialEndDate = existingEntry.trialEndDateEpochDay?.let { LocalDate.ofEpochDay(it) }
                ?: LocalDate.now().plusDays(7)
            remindersEnabled = existingEntry.remindersEnabled
            reminderDaysBefore = existingEntry.reminderDaysBefore
            colorHex = existingEntry.colorHex
            userPickedColor = true
            notes = existingEntry.notes
            initialized = true
        }
    }

    fun applyDiscoveredPlan(plan: DiscoveredPlan, index: Int) {
        selectedPlanIndex = index
        amountText = String.format(Locale.US, "%.2f", plan.amountCents / 100.0)
        currencyCode = plan.currencyCode
        billingCycle = plan.billingCycle
        amountError = false
    }

    // Automatically apply newly discovered online service details to the form
    LaunchedEffect(serviceLookupState) {
        if (serviceLookupState is ServiceLookupUiState.Success &&
            serviceLookupState.info !== appliedLookupRef
        ) {
            val info = serviceLookupState.info
            appliedLookupRef = info
            name = info.officialName
            catalogKey = null
            category = info.category
            colorHex = info.accentColorHex
            if (info.websiteUrl.isNotBlank()) {
                websiteUrl = info.websiteUrl
                logoUrl = info.logoUrl
            }
            if (info.plans.isNotEmpty()) {
                applyDiscoveredPlan(info.plans.first(), 0)
            }
            if (info.hasFreeTrial && info.typicalTrialDays > 0 && !isEditing) {
                trialEndDate = LocalDate.now().plusDays(info.typicalTrialDays.toLong())
            }
            nameError = false
        }
    }

    val filteredCatalog = remember(catalogSearch) {
        PopularServiceCatalog.search(catalogSearch)
    }

    fun applyPreset(preset: ServicePreset) {
        name = preset.name
        catalogKey = preset.key
        val convertedCents = converter.convertCents(preset.suggestedAmountCents, "USD", currencyCode)
        amountText = String.format(Locale.US, "%.2f", convertedCents / 100.0)
        billingCycle = preset.defaultCycle
        category = preset.category
        colorHex = preset.colorHex
        websiteUrl = preset.websiteUrl
        logoUrl = preset.logoUrl
        nameError = false
        amountError = false
        onClearServiceLookup()
    }

    fun triggerOnlineSearch() {
        val query = catalogSearch.trim().ifEmpty { name.trim() }.ifEmpty { websiteUrl.trim() }
        if (query.isNotEmpty()) {
            onLookupServiceOnline(query)
        }
    }

    fun submit() {
        val trimmedName = name.trim()
        val parsedAmount = amountText.replace(",", ".").toDoubleOrNull()
        nameError = trimmedName.isEmpty()
        amountError = parsedAmount == null || parsedAmount <= 0.0
        if (nameError || amountError) return

        val cents = (parsedAmount!! * 100.0).roundToLong()
        val customDays = customCycleDaysText.toIntOrNull()?.coerceIn(1, 3650) ?: 30
        val normalizedSite = if (isIncome) "" else ServiceLogoHelper.normalizeWebsiteUrl(websiteUrl)
        val resolvedLogo = if (isIncome) "" else ServiceLogoHelper.resolveLogoUrl(logoUrl, normalizedSite)
        val resolvedSubtype = when {
            isIncome -> incomeSubtype
            isFreeTrial -> EntrySubtype.FREE_TRIAL
            else -> EntrySubtype.SUBSCRIPTION
        }
        val resolvedCycle = if (!isIncome && billingCycle == BillingCycle.ONE_TIME) {
            BillingCycle.MONTHLY
        } else {
            billingCycle
        }

        val updated = (existingEntry ?: RecurringEntry(
            name = trimmedName,
            amountCents = cents,
            nextBillingDateEpochDay = nextBillingDate.toEpochDay()
        )).copy(
            flowType = flowType,
            entrySubtype = resolvedSubtype,
            name = trimmedName,
            catalogKey = if (isIncome) null else catalogKey,
            category = category,
            amountCents = cents,
            currencyCode = currencyCode,
            billingCycle = resolvedCycle,
            customCycleDays = customDays,
            nextBillingDateEpochDay = nextBillingDate.toEpochDay(),
            trialEndDateEpochDay = if (!isIncome && isFreeTrial) trialEndDate.toEpochDay() else null,
            reminderDaysBefore = reminderDaysBefore,
            remindersEnabled = if (isIncome) false else remindersEnabled,
            status = existingEntry?.status ?: EntryStatus.ACTIVE,
            paymentMethodLabel = paymentMethod.trim(),
            colorHex = colorHex,
            websiteUrl = normalizedSite,
            logoUrl = resolvedLogo,
            notes = notes.trim()
        )
        onSave(updated)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val titleRes = when {
                        isIncome && isEditing -> R.string.editor_edit_income_title
                        isIncome -> R.string.editor_add_income_title
                        isEditing -> R.string.editor_edit_title
                        else -> R.string.editor_add_title
                    }
                    Text(
                        text = stringResource(titleRes),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("editor_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close editor"
                        )
                    }
                },
                actions = {
                    TextButton(
                        onClick = { submit() },
                        modifier = Modifier.testTag("editor_top_save_button")
                    ) {
                        Text(
                            text = "Save",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item(key = "flow_type_toggle") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(14.dp)
                            )
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            CashFlowType.EXPENSE to "Expense",
                            CashFlowType.INCOME to "Income"
                        ).forEach { (type, label) ->
                            val selected = flowType == type
                            Surface(
                                onClick = {
                                    flowType = type
                                    nameError = false
                                    if (type == CashFlowType.INCOME) {
                                        onClearServiceLookup()
                                        if (!userPickedColor) {
                                            colorHex = incomeSubtype.defaultColorHex
                                        }
                                    } else {
                                        if (billingCycle == BillingCycle.ONE_TIME) {
                                            billingCycle = BillingCycle.MONTHLY
                                        }
                                        if (!userPickedColor) {
                                            colorHex = PopularServiceCatalog.accentPalette.first()
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("editor_flow_${type.name.lowercase()}"),
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) {
                                    if (type == CashFlowType.INCOME) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.secondary
                                    }
                                } else {
                                    Color.Transparent
                                }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) {
                                            if (type == CashFlowType.INCOME) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSecondary
                                            }
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                if (!isIncome) {
                    item(key = "catalog_and_web_lookup") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = stringResource(R.string.editor_popular_services),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = catalogSearch,
                                onValueChange = { catalogSearch = it },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("catalog_search_input"),
                                placeholder = {
                                    Text(
                                        text = "Service or URL…",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                singleLine = true,
                                maxLines = 1,
                                shape = RoundedCornerShape(14.dp),
                                leadingIcon = {
                                    Icon(Icons.Default.Search, contentDescription = null)
                                },
                                trailingIcon = if (catalogSearch.isNotEmpty()) {
                                    {
                                        IconButton(onClick = { catalogSearch = "" }) {
                                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                                        }
                                    }
                                } else null,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { triggerOnlineSearch() })
                            )

                            FilledTonalButton(
                                onClick = { triggerOnlineSearch() },
                                enabled = serviceLookupState !is ServiceLookupUiState.Loading &&
                                    (catalogSearch.isNotBlank() || name.isNotBlank() || websiteUrl.isNotBlank()),
                                modifier = Modifier
                                    .height(56.dp)
                                    .testTag("online_search_button"),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = stringResource(R.string.editor_search_online),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.editor_search_online),
                                    maxLines = 1
                                )
                            }
                        }

                        // Proactive online search prompt when typed service isn't in built-in catalog
                        if (catalogSearch.isNotBlank() &&
                            filteredCatalog.isEmpty() &&
                            serviceLookupState is ServiceLookupUiState.Idle
                        ) {
                            OutlinedButton(
                                onClick = { triggerOnlineSearch() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("proactive_web_search_cta"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Search the web for \"${catalogSearch.trim()}\"")
                            }
                        }

                        // Online lookup status / discovery result card
                        when (val state = serviceLookupState) {
                            is ServiceLookupUiState.Idle -> Unit
                            is ServiceLookupUiState.Loading -> {
                                CadenceCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.5.dp
                                        )
                                        Column {
                                            Text(
                                                text = "Searching online for \"${state.query}\"…",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "Finding logo, website, category, and current plans",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                            is ServiceLookupUiState.Error -> {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = state.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(onClick = { triggerOnlineSearch() }) {
                                            Text("Retry")
                                        }
                                    }
                                }
                            }
                            is ServiceLookupUiState.Success -> {
                                DiscoveredServiceCard(
                                    info = state.info,
                                    selectedPlanIndex = selectedPlanIndex,
                                    onSelectPlan = ::applyDiscoveredPlan,
                                    onDismiss = onClearServiceLookup
                                )
                            }
                        }

                        if (!isEditing && filteredCatalog.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(filteredCatalog, key = { it.key }) { preset ->
                                    val selected = catalogKey == preset.key
                                    Surface(
                                        onClick = { applyPreset(preset) },
                                        modifier = Modifier.testTag("catalog_chip_${preset.key}"),
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) {
                                            Color(preset.colorHex).copy(alpha = 0.22f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainer
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) Color(preset.colorHex)
                                            else MaterialTheme.colorScheme.outlineVariant
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            ServiceAvatarBadge(
                                                name = preset.name,
                                                colorHex = preset.colorHex,
                                                size = 34.dp,
                                                logoUrl = preset.logoUrl,
                                                websiteUrl = preset.websiteUrl
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column {
                                                Text(
                                                    text = preset.name,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                val suggestedInCurrent = converter.convertCents(
                                                    preset.suggestedAmountCents,
                                                    "USD",
                                                    currencyCode
                                                )
                                                Text(
                                                    text = "${
                                                        RenewalCalculator.formatCurrency(
                                                            suggestedInCurrent,
                                                            currencyCode
                                                        )
                                                    }${preset.defaultCycle.shortLabel}",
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

                item(key = "core_fields") {
                    CadenceCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ServiceAvatarBadge(
                                    name = name.ifBlank { if (isIncome) "I" else "S" },
                                    colorHex = colorHex,
                                    size = 52.dp,
                                    logoUrl = if (isIncome) "" else logoUrl,
                                    websiteUrl = if (isIncome) "" else websiteUrl
                                )
                                OutlinedTextField(
                                    value = name,
                                    onValueChange = {
                                        name = it
                                        nameError = false
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("editor_name_input"),
                                    label = {
                                        Text(
                                            stringResource(
                                                if (isIncome) R.string.editor_income_name
                                                else R.string.editor_service_name
                                            )
                                        )
                                    },
                                    isError = nameError,
                                    supportingText = if (nameError) {
                                        {
                                            Text(
                                                stringResource(
                                                    if (isIncome) R.string.editor_error_income_name
                                                    else R.string.editor_error_name
                                                )
                                            )
                                        }
                                    } else null,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                                    shape = RoundedCornerShape(14.dp)
                                )
                            }

                            if (!isIncome) {
                                OutlinedTextField(
                                    value = websiteUrl,
                                    onValueChange = { input ->
                                        websiteUrl = input
                                        logoUrl = ServiceLogoHelper.faviconUrlForWebsite(input).orEmpty()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("editor_website_input"),
                                    label = { Text(stringResource(R.string.editor_website_url)) },
                                    placeholder = { Text(stringResource(R.string.editor_website_hint)) },
                                    leadingIcon = {
                                        Icon(Icons.Default.Language, contentDescription = null)
                                    },
                                    trailingIcon = if (websiteUrl.isNotBlank() && serviceLookupState !is ServiceLookupUiState.Loading) {
                                        {
                                            TextButton(
                                                onClick = { onLookupDirectWebsite(websiteUrl) },
                                                modifier = Modifier.testTag("fetch_url_metadata_button")
                                            ) {
                                                Text("Fetch")
                                            }
                                        }
                                    } else null,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                                    shape = RoundedCornerShape(14.dp)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                OutlinedTextField(
                                    value = amountText,
                                    onValueChange = {
                                        amountText = it
                                        amountError = false
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("editor_amount_input"),
                                    label = { Text("${stringResource(R.string.editor_amount)} ($currencyCode)") },
                                    prefix = {
                                        Text(
                                            text = "${CurrencyCatalog.symbolFor(currencyCode)} ",
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    isError = amountError,
                                    supportingText = if (amountError) {
                                        { Text(stringResource(R.string.editor_error_amount)) }
                                    } else null,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(14.dp)
                                )

                                Surface(
                                    onClick = { showCurrencyPicker = true },
                                    modifier = Modifier
                                        .padding(top = 8.dp)
                                        .height(56.dp)
                                        .testTag("editor_currency_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = currencyCode,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Icon(
                                            imageVector = Icons.Default.ArrowDropDown,
                                            contentDescription = "Choose currency",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(quickCurrencyCodes, key = { "ed_cur_$it" }) { code ->
                                        FilterChip(
                                            selected = currencyCode.equals(code, ignoreCase = true),
                                            onClick = { currencyCode = code },
                                            label = { Text("$code ${CurrencyCatalog.symbolFor(code)}") },
                                            modifier = Modifier.testTag("editor_currency_chip_${code.lowercase()}")
                                        )
                                    }
                                    item(key = "ed_cur_more") {
                                        FilterChip(
                                            selected = false,
                                            onClick = { showCurrencyPicker = true },
                                            label = { Text(stringResource(R.string.settings_currency_more)) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Default.Search,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            modifier = Modifier.testTag("editor_currency_more_chip")
                                        )
                                    }
                                }

                                val parsedPreview = amountText.replace(",", ".").toDoubleOrNull()
                                if (!currencyCode.equals(defaultCurrency, ignoreCase = true) &&
                                    parsedPreview != null &&
                                    parsedPreview > 0.0
                                ) {
                                    val rawCents = (parsedPreview * 100.0).roundToLong()
                                    val convertedCents = converter.convertCents(rawCents, currencyCode, defaultCurrency)
                                    val rate = converter.rateBetween(currencyCode, defaultCurrency)
                                    val rateText = rate?.let {
                                        " • 1 $currencyCode ≈ ${RenewalCalculator.formatExchangeRate(it)} $defaultCurrency"
                                    }.orEmpty()
                                    val cycleSuffix = if (billingCycle == BillingCycle.ONE_TIME) {
                                        " (one-off)"
                                    } else {
                                        billingCycle.shortLabel
                                    }
                                    Text(
                                        text = "≈ ${RenewalCalculator.formatCurrency(convertedCents, defaultCurrency)}$cycleSuffix in $defaultCurrency$rateText",
                                        style = MonoChipTextStyle,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(
                                        if (isIncome) R.string.editor_income_schedule
                                        else R.string.editor_billing_cycle
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val availableCycles = remember(isIncome) {
                                    if (isIncome) {
                                        listOf(
                                            BillingCycle.ONE_TIME,
                                            BillingCycle.MONTHLY,
                                            BillingCycle.WEEKLY,
                                            BillingCycle.QUARTERLY,
                                            BillingCycle.YEARLY,
                                            BillingCycle.CUSTOM_DAYS
                                        )
                                    } else {
                                        BillingCycle.entries.filter { it != BillingCycle.ONE_TIME }
                                    }
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(availableCycles) { cycle ->
                                        FilterChip(
                                            selected = billingCycle == cycle,
                                            onClick = { billingCycle = cycle },
                                            label = { Text(cycle.label) },
                                            modifier = Modifier.testTag("cycle_chip_${cycle.name.lowercase()}")
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(visible = billingCycle == BillingCycle.CUSTOM_DAYS) {
                                OutlinedTextField(
                                    value = customCycleDaysText,
                                    onValueChange = { customCycleDaysText = it.filter { ch -> ch.isDigit() } },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text(stringResource(R.string.editor_custom_days)) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    shape = RoundedCornerShape(14.dp)
                                )
                            }

                            val dateLabelRes = when {
                                isIncome && billingCycle == BillingCycle.ONE_TIME -> R.string.editor_payout_date
                                isIncome -> R.string.editor_next_payday
                                else -> R.string.editor_next_billing_date
                            }
                            DateSelectorRow(
                                label = stringResource(dateLabelRes),
                                date = nextBillingDate,
                                onClick = { showBillingDatePicker = true },
                                modifier = Modifier.testTag("editor_billing_date_row")
                            )
                        }
                    }
                }

                if (!isIncome) {
                    item(key = "trial_and_alerts") {
                        CadenceCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.editor_free_trial),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.editor_free_trial_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = isFreeTrial,
                                    onCheckedChange = {
                                        isFreeTrial = it
                                        if (it && reminderDaysBefore < 2) reminderDaysBefore = 2
                                    },
                                    modifier = Modifier.testTag("editor_trial_switch")
                                )
                            }

                            AnimatedVisibility(visible = isFreeTrial) {
                                DateSelectorRow(
                                    label = stringResource(R.string.editor_trial_end_date),
                                    date = trialEndDate,
                                    onClick = { showTrialDatePicker = true },
                                    modifier = Modifier.testTag("editor_trial_date_row")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.editor_reminders_enabled),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Switch(
                                    checked = remindersEnabled,
                                    onCheckedChange = { remindersEnabled = it },
                                    modifier = Modifier.testTag("editor_reminder_switch")
                                )
                            }

                            AnimatedVisibility(visible = remindersEnabled) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = stringResource(R.string.editor_reminder_lead_time),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    val leadOptions = listOf(
                                        0 to "Same day",
                                        1 to "1 day before",
                                        3 to "3 days before",
                                        7 to "7 days before",
                                        14 to "14 days before"
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(leadOptions) { (days, label) ->
                                            FilterChip(
                                                selected = reminderDaysBefore == days,
                                                onClick = { reminderDaysBefore = days },
                                                label = { Text(label) },
                                                modifier = Modifier.testTag("reminder_days_$days")
                                            )
                                        }
                                    }
                                }
                            }
                            }
                        }
                    }
                }

                item(key = "category_and_meta") {
                    CadenceCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            if (isIncome) {
                                Text(
                                    text = stringResource(R.string.editor_income_type),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                IncomeGroup.entries.forEach { group ->
                                    val groupTypes = remember(group) {
                                        EntrySubtype.incomeTypes.filter { it.incomeGroup == group }
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = group.displayName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(groupTypes, key = { it.name }) { subtype ->
                                                FilterChip(
                                                    selected = incomeSubtype == subtype,
                                                    onClick = {
                                                        incomeSubtype = subtype
                                                        if (!userPickedColor) {
                                                            colorHex = subtype.defaultColorHex
                                                        }
                                                    },
                                                    label = { Text(subtype.displayName) },
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = incomeSubtypeIcon(subtype),
                                                            contentDescription = null,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    },
                                                    modifier = Modifier.testTag("income_type_chip_${subtype.name.lowercase()}")
                                                )
                                            }
                                        }
                                    }
                                }
                                Text(
                                    text = incomeSubtype.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.editor_category),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(SubscriptionCategory.entries) { cat ->
                                        FilterChip(
                                            selected = category == cat,
                                            onClick = { category = cat },
                                            label = { Text(cat.displayName) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = categoryIcon(cat),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            modifier = Modifier.testTag("category_chip_${cat.name.lowercase()}")
                                        )
                                    }
                                }
                                Text(
                                    text = category.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Text(
                                text = stringResource(R.string.editor_accent_color),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                items(PopularServiceCatalog.accentPalette) { hex ->
                                    val selected = colorHex == hex
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(Color(hex))
                                            .then(
                                                if (selected) {
                                                    Modifier.border(
                                                        2.5.dp,
                                                        MaterialTheme.colorScheme.onSurface,
                                                        CircleShape
                                                    )
                                                } else Modifier
                                            )
                                            .clickable {
                                                colorHex = hex
                                                userPickedColor = true
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "Selected color",
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            val matchingSavedMethods = remember(savedPaymentMethods, isIncome) {
                                savedPaymentMethods.filter { it.type.matchesFlow(isIncome) }
                            }
                            if (matchingSavedMethods.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = stringResource(
                                            if (isIncome) R.string.editor_saved_accounts
                                            else R.string.editor_saved_methods
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(matchingSavedMethods, key = { it.id }) { method ->
                                            val label = method.formattedLabel
                                            val selected = paymentMethod.trim().equals(label, ignoreCase = true)
                                            FilterChip(
                                                selected = selected,
                                                onClick = {
                                                    paymentMethod = if (selected) "" else label
                                                },
                                                label = { Text(label) },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = paymentMethodIcon(method.type),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                },
                                                modifier = Modifier.testTag("editor_saved_pm_${method.id}")
                                            )
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = paymentMethod,
                                onValueChange = { paymentMethod = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("editor_payment_input"),
                                label = {
                                    Text(
                                        stringResource(
                                            if (isIncome) R.string.editor_deposit_account
                                            else R.string.editor_payment_method
                                        )
                                    )
                                },
                                placeholder = {
                                    Text(
                                        stringResource(
                                            if (isIncome) R.string.editor_deposit_account_hint
                                            else R.string.editor_payment_method_hint
                                        )
                                    )
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp)
                            )

                            OutlinedTextField(
                                value = notes,
                                onValueChange = { notes = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("editor_notes_input"),
                                label = { Text(stringResource(R.string.editor_notes)) },
                                minLines = 2,
                                maxLines = 4,
                                shape = RoundedCornerShape(14.dp)
                            )
                        }
                    }
                }

                item(key = "save_cta") {
                    Button(
                        onClick = { submit() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("editor_save_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(
                            text = stringResource(
                                if (isIncome) R.string.editor_save_income
                                else R.string.editor_save
                            ),
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }

    if (showBillingDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = nextBillingDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showBillingDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            nextBillingDate = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                        }
                        showBillingDatePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showBillingDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showTrialDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = trialEndDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showTrialDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            trialEndDate = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                        }
                        showTrialDatePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showTrialDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showCurrencyPicker) {
        CurrencyPickerDialog(
            title = if (isIncome) "Income Currency" else "Subscription Currency",
            selectedCode = currencyCode,
            mainCurrencyCode = defaultCurrency,
            converter = converter,
            onValidateOnline = onValidateCurrencyOnline,
            onSelectCurrency = { selected -> currencyCode = selected },
            onDismiss = { showCurrencyPicker = false }
        )
    }
}

@Composable
private fun DiscoveredServiceCard(
    info: DiscoveredServiceInfo,
    selectedPlanIndex: Int,
    onSelectPlan: (DiscoveredPlan, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val host = remember(info.websiteUrl) { ServiceLogoHelper.extractHost(info.websiteUrl) }

    CadenceCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("discovered_service_card"),
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ServiceAvatarBadge(
                    name = info.officialName,
                    colorHex = info.accentColorHex,
                    size = 44.dp,
                    logoUrl = info.logoUrl,
                    websiteUrl = info.websiteUrl
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = info.officialName,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = buildString {
                            append(info.category.displayName)
                            if (!host.isNullOrBlank()) {
                                append(" • ")
                                append(host)
                            }
                        },
                        style = MonoChipTextStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss search result"
                    )
                }
            }

            if (info.summary.isNotBlank()) {
                Text(
                    text = info.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!info.sourceNote.isNullOrBlank()) {
                Text(
                    text = info.sourceNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }

            if (info.plans.isNotEmpty()) {
                Text(
                    text = "Tap a plan to prefill pricing:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(info.plans.size) { index ->
                        val plan = info.plans[index]
                        val selected = index == selectedPlanIndex
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectPlan(plan, index) },
                            label = {
                                Text(
                                    "${plan.planName} · ${
                                        RenewalCalculator.formatCurrency(plan.amountCents, plan.currencyCode)
                                    }${plan.billingCycle.shortLabel}"
                                )
                            },
                            modifier = Modifier.testTag("discovered_plan_$index")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DateSelectorRow(
    label: String,
    date: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = RenewalCalculator.formatFullDate(date),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Icon(
                imageVector = Icons.Default.CalendarToday,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}
