package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import java.util.UUID

enum class CashFlowType {
    EXPENSE,
    INCOME
}

enum class EntrySubtype {
    SUBSCRIPTION,
    FREE_TRIAL,
    RECURRING_BILL,
    SALARY,
    FREELANCE,
    OTHER_INCOME
}

enum class BillingCycle(val label: String, val shortLabel: String) {
    WEEKLY("Weekly", "/wk"),
    MONTHLY("Monthly", "/mo"),
    QUARTERLY("Quarterly", "/qtr"),
    YEARLY("Yearly", "/yr"),
    CUSTOM_DAYS("Custom", "/cyc")
}

enum class EntryStatus {
    ACTIVE,
    PAUSED,
    CANCELED
}

enum class SubscriptionCategory(
    val displayName: String,
    val description: String,
    val defaultColorHex: Long
) {
    SOFTWARE_SAAS(
        displayName = "Software & Digital Tools (SaaS)",
        description = "Cloud apps, design suites, productivity platforms, APIs, and web hosting",
        defaultColorHex = 0xFF38BDF8
    ),
    MEDIA_CONTENT(
        displayName = "Media, Content & Creator Access",
        description = "Video/music streaming, news, magazines, academic journals, podcasts, and creator memberships",
        defaultColorHex = 0xFFE50914
    ),
    EDUCATION(
        displayName = "Education & Skill Building",
        description = "Language apps, online courses, tutoring, coaching, and professional training libraries",
        defaultColorHex = 0xFF6366F1
    ),
    HEALTH_WELLNESS(
        displayName = "Health, Fitness & Wellness",
        description = "Gyms, studio passes, wellness aggregators, mental-health/therapy packages, and beauty/spa memberships",
        defaultColorHex = 0xFFEC4899
    ),
    FOOD_BEVERAGE(
        displayName = "Food & Beverage Services",
        description = "Meal kits, coffee/tea deliveries, grocery clubs, and curated wine or snack plans",
        defaultColorHex = 0xFFF97316
    ),
    HOME_PROPERTY(
        displayName = "Home, Yard & Property Maintenance",
        description = "Lawn care, snow removal, pest control, cleaning, HVAC/equipment servicing, and repair plans",
        defaultColorHex = 0xFF22C55E
    ),
    MOBILITY_LEASING(
        displayName = "Mobility, Leasing & Equipment-as-a-Service",
        description = "Car subscriptions/leasing, bike/scooter passes, furniture rentals, IT hardware, and machinery plans",
        defaultColorHex = 0xFF06B6D4
    ),
    TELECOMS_UTILITIES(
        displayName = "Telecoms & Utilities",
        description = "Mobile plans, fiber/internet, email hosting, and recurring energy or connectivity bundles",
        defaultColorHex = 0xFF14B8A6
    ),
    COMMERCE_PERKS(
        displayName = "Commerce Perks & Replenishment",
        description = "Priority shipping/delivery passes, auto-refill consumables, and curated boxes",
        defaultColorHex = 0xFFF59E0B
    ),
    PROFESSIONAL_B2B(
        displayName = "Professional & B2B Services",
        description = "Fixed-fee accounting, bookkeeping, legal retainers, marketing/design retainers, and ongoing IT support",
        defaultColorHex = 0xFF8B5CF6
    ),
    CULTURE_VENUES(
        displayName = "Culture, Venues & Clubs",
        description = "Season passes for theater/opera, museum memberships, car-wash clubs, and coworking spaces",
        defaultColorHex = 0xFFA855F7
    ),
    OTHER(
        displayName = "Other",
        description = "Other recurring memberships and custom subscriptions",
        defaultColorHex = 0xFF94A3B8
    );

    companion object {
        fun fromStoredName(raw: String?): SubscriptionCategory {
            val key = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == key } ?: when (key) {
                "PRODUCTIVITY", "CLOUD", "AI_TOOLS" -> SOFTWARE_SAAS
                "ENTERTAINMENT", "MUSIC", "NEWS", "GAMING" -> MEDIA_CONTENT
                "FITNESS" -> HEALTH_WELLNESS
                "UTILITIES" -> TELECOMS_UTILITIES
                else -> OTHER
            }
        }
    }
}

@Entity(tableName = "recurring_entries")
data class RecurringEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val syncId: String = UUID.randomUUID().toString(),
    val flowType: CashFlowType = CashFlowType.EXPENSE,
    val entrySubtype: EntrySubtype = EntrySubtype.SUBSCRIPTION,
    val name: String,
    val catalogKey: String? = null,
    val category: SubscriptionCategory = SubscriptionCategory.OTHER,
    val amountCents: Long,
    val currencyCode: String = "USD",
    val billingCycle: BillingCycle = BillingCycle.MONTHLY,
    val customCycleDays: Int = 30,
    val nextBillingDateEpochDay: Long,
    val trialEndDateEpochDay: Long? = null,
    val reminderDaysBefore: Int = 3,
    val remindersEnabled: Boolean = true,
    val status: EntryStatus = EntryStatus.ACTIVE,
    val paymentMethodLabel: String = "",
    val colorHex: Long = 0xFF2EE59D,
    val websiteUrl: String = "",
    val logoUrl: String = "",
    val notes: String = "",
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false
) {
    val isFreeTrial: Boolean
        get() = entrySubtype == EntrySubtype.FREE_TRIAL && trialEndDateEpochDay != null

    val effectiveNextDateEpochDay: Long
        get() = if (isFreeTrial) trialEndDateEpochDay ?: nextBillingDateEpochDay else nextBillingDateEpochDay
}

class CadenceTypeConverters {
    @TypeConverter
    fun fromCashFlowType(value: CashFlowType): String = value.name

    @TypeConverter
    fun toCashFlowType(value: String): CashFlowType =
        runCatching { CashFlowType.valueOf(value) }.getOrDefault(CashFlowType.EXPENSE)

    @TypeConverter
    fun fromEntrySubtype(value: EntrySubtype): String = value.name

    @TypeConverter
    fun toEntrySubtype(value: String): EntrySubtype =
        runCatching { EntrySubtype.valueOf(value) }.getOrDefault(EntrySubtype.SUBSCRIPTION)

    @TypeConverter
    fun fromBillingCycle(value: BillingCycle): String = value.name

    @TypeConverter
    fun toBillingCycle(value: String): BillingCycle =
        runCatching { BillingCycle.valueOf(value) }.getOrDefault(BillingCycle.MONTHLY)

    @TypeConverter
    fun fromEntryStatus(value: EntryStatus): String = value.name

    @TypeConverter
    fun toEntryStatus(value: String): EntryStatus =
        runCatching { EntryStatus.valueOf(value) }.getOrDefault(EntryStatus.ACTIVE)

    @TypeConverter
    fun fromSubscriptionCategory(value: SubscriptionCategory): String = value.name

    @TypeConverter
    fun toSubscriptionCategory(value: String): SubscriptionCategory =
        SubscriptionCategory.fromStoredName(value)
}
