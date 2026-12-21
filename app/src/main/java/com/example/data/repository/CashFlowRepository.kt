package com.example.data.repository

import com.example.data.local.RecurringEntryDao
import com.example.data.model.BillingCycle
import com.example.data.model.CashFlowType
import com.example.data.model.EntryStatus
import com.example.data.model.EntrySubtype
import com.example.data.model.RecurringEntry
import com.example.data.model.SubscriptionCategory
import com.example.data.sync.SyncEntryDto
import com.example.data.sync.SyncSnapshot
import com.example.domain.RenewalCalculator
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

class CashFlowRepository(
    private val dao: RecurringEntryDao
) {
    /**
     * All active non-deleted entries (both EXPENSE and INCOME) for unified cashflow tracking.
     */
    val allEntriesFlow: Flow<List<RecurringEntry>> =
        dao.observeAllActiveEntries()

    val expensesFlow: Flow<List<RecurringEntry>> =
        dao.observeEntriesByFlowType(CashFlowType.EXPENSE)

    val incomeFlow: Flow<List<RecurringEntry>> =
        dao.observeEntriesByFlowType(CashFlowType.INCOME)

    fun observeEntryById(id: Long): Flow<RecurringEntry?> = dao.observeEntryById(id)

    suspend fun getEntryById(id: Long): RecurringEntry? = dao.getEntryById(id)

    suspend fun getAllActiveEntries(): List<RecurringEntry> = dao.getAllActiveSnapshots()

    suspend fun saveEntry(entry: RecurringEntry): Long {
        val sanitized = if (entry.isIncome) {
            entry.copy(remindersEnabled = false, trialEndDateEpochDay = null)
        } else {
            entry
        }
        val stamped = sanitized.copy(updatedAtEpochMs = System.currentTimeMillis())
        return if (stamped.id == 0L) {
            dao.insert(stamped)
        } else {
            dao.update(stamped)
            stamped.id
        }
    }

    suspend fun softDelete(id: Long) {
        dao.softDeleteById(id, System.currentTimeMillis())
    }

    suspend fun restoreDeleted(id: Long) {
        dao.restoreById(id, System.currentTimeMillis())
    }

    suspend fun togglePause(entry: RecurringEntry) {
        val nextStatus = if (entry.status == EntryStatus.PAUSED) EntryStatus.ACTIVE else EntryStatus.PAUSED
        dao.update(
            entry.copy(
                status = nextStatus,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun markPaidAndAdvance(entry: RecurringEntry) {
        if (entry.isOneTime) return
        val currentNext = RenewalCalculator.nextUpcomingDate(entry)
        val advanced = RenewalCalculator.advanceOneCycle(
            date = currentNext,
            cycle = entry.billingCycle,
            customDays = entry.customCycleDays
        )
        dao.update(
            entry.copy(
                entrySubtype = if (entry.isFreeTrial) EntrySubtype.SUBSCRIPTION else entry.entrySubtype,
                trialEndDateEpochDay = null,
                nextBillingDateEpochDay = advanced.toEpochDay(),
                status = EntryStatus.ACTIVE,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun convertTrialToPaid(entry: RecurringEntry) {
        val baseDate = entry.trialEndDateEpochDay?.let { LocalDate.ofEpochDay(it) } ?: LocalDate.now()
        val nextBilling = RenewalCalculator.advanceOneCycle(
            date = baseDate,
            cycle = entry.billingCycle,
            customDays = entry.customCycleDays
        )
        dao.update(
            entry.copy(
                entrySubtype = EntrySubtype.SUBSCRIPTION,
                trialEndDateEpochDay = null,
                nextBillingDateEpochDay = nextBilling.toEpochDay(),
                status = EntryStatus.ACTIVE,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun buildSyncSnapshot(): SyncSnapshot {
        val allEntries = dao.getAllIncludingDeleted()
        return SyncSnapshot(
            schemaVersion = 1,
            exportedAtEpochMs = System.currentTimeMillis(),
            entries = allEntries.map { it.toDto() }
        )
    }

    /**
     * Deterministic Last-Write-Wins merge by syncId and updatedAtEpochMs.
     * Preserves both EXPENSE and future INCOME records transparently.
     */
    suspend fun mergeSnapshot(
        snapshot: SyncSnapshot,
        overwriteLocalDeletions: Boolean = false
    ): Int {
        var appliedCount = 0
        for (dto in snapshot.entries) {
            val existing = dao.getEntryBySyncId(dto.syncId)
            val incoming = dto.toEntity(existingId = existing?.id ?: 0L)
            if (existing == null) {
                if (!incoming.isDeleted) {
                    dao.insert(incoming)
                    appliedCount++
                }
            } else if (overwriteLocalDeletions && existing.isDeleted && !incoming.isDeleted) {
                // Bump updatedAtEpochMs above the local deletion tombstone so a future Sync Now keeps the restored item.
                val restoredTimestamp = maxOf(
                    incoming.updatedAtEpochMs,
                    existing.updatedAtEpochMs + 1L,
                    System.currentTimeMillis()
                )
                dao.update(incoming.copy(isDeleted = false, updatedAtEpochMs = restoredTimestamp))
                appliedCount++
            } else if (incoming.updatedAtEpochMs > existing.updatedAtEpochMs) {
                dao.update(incoming)
                appliedCount++
            }
        }
        return appliedCount
    }

    private fun RecurringEntry.toDto(): SyncEntryDto = SyncEntryDto(
        syncId = syncId,
        flowType = flowType.name,
        entrySubtype = entrySubtype.name,
        name = name,
        catalogKey = catalogKey,
        category = category.name,
        amountCents = amountCents,
        currencyCode = currencyCode,
        billingCycle = billingCycle.name,
        customCycleDays = customCycleDays,
        nextBillingDateEpochDay = nextBillingDateEpochDay,
        trialEndDateEpochDay = trialEndDateEpochDay,
        reminderDaysBefore = reminderDaysBefore,
        remindersEnabled = remindersEnabled,
        status = status.name,
        paymentMethodLabel = paymentMethodLabel,
        colorHex = colorHex,
        websiteUrl = websiteUrl,
        logoUrl = logoUrl,
        notes = notes,
        updatedAtEpochMs = updatedAtEpochMs,
        isDeleted = isDeleted
    )

    private fun SyncEntryDto.toEntity(existingId: Long): RecurringEntry = RecurringEntry(
        id = existingId,
        syncId = syncId,
        flowType = runCatching { CashFlowType.valueOf(flowType) }.getOrDefault(CashFlowType.EXPENSE),
        entrySubtype = runCatching { EntrySubtype.valueOf(entrySubtype) }.getOrDefault(EntrySubtype.SUBSCRIPTION),
        name = name,
        catalogKey = catalogKey,
        category = SubscriptionCategory.fromStoredName(category),
        amountCents = amountCents,
        currencyCode = currencyCode,
        billingCycle = runCatching { BillingCycle.valueOf(billingCycle) }.getOrDefault(BillingCycle.MONTHLY),
        customCycleDays = customCycleDays,
        nextBillingDateEpochDay = nextBillingDateEpochDay,
        trialEndDateEpochDay = trialEndDateEpochDay,
        reminderDaysBefore = reminderDaysBefore,
        remindersEnabled = remindersEnabled,
        status = runCatching { EntryStatus.valueOf(status) }.getOrDefault(EntryStatus.ACTIVE),
        paymentMethodLabel = paymentMethodLabel,
        colorHex = colorHex,
        websiteUrl = websiteUrl,
        logoUrl = logoUrl,
        notes = notes,
        updatedAtEpochMs = updatedAtEpochMs,
        isDeleted = isDeleted
    )
}
