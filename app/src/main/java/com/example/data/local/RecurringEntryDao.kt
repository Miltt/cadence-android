package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.CashFlowType
import com.example.data.model.RecurringEntry
import kotlinx.coroutines.flow.Flow

@Dao
interface RecurringEntryDao {

    @Query(
        """
        SELECT * FROM recurring_entries
        WHERE flowType = :flowType AND isDeleted = 0
        ORDER BY nextBillingDateEpochDay ASC
        """
    )
    fun observeEntriesByFlowType(flowType: CashFlowType): Flow<List<RecurringEntry>>

    @Query(
        """
        SELECT * FROM recurring_entries
        WHERE isDeleted = 0
        ORDER BY nextBillingDateEpochDay ASC
        """
    )
    fun observeAllActiveEntries(): Flow<List<RecurringEntry>>

    @Query("SELECT * FROM recurring_entries WHERE id = :id AND isDeleted = 0 LIMIT 1")
    fun observeEntryById(id: Long): Flow<RecurringEntry?>

    @Query("SELECT * FROM recurring_entries WHERE id = :id LIMIT 1")
    suspend fun getEntryById(id: Long): RecurringEntry?

    @Query("SELECT * FROM recurring_entries WHERE syncId = :syncId LIMIT 1")
    suspend fun getEntryBySyncId(syncId: String): RecurringEntry?

    @Query("SELECT * FROM recurring_entries WHERE isDeleted = 0")
    suspend fun getAllActiveSnapshots(): List<RecurringEntry>

    @Query("SELECT * FROM recurring_entries")
    suspend fun getAllIncludingDeleted(): List<RecurringEntry>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: RecurringEntry): Long

    @Update
    suspend fun update(entry: RecurringEntry)

    @Query("UPDATE recurring_entries SET isDeleted = 1, updatedAtEpochMs = :updatedAt WHERE id = :id")
    suspend fun softDeleteById(id: Long, updatedAt: Long)

    @Query("UPDATE recurring_entries SET isDeleted = 0, updatedAtEpochMs = :updatedAt WHERE id = :id")
    suspend fun restoreById(id: Long, updatedAt: Long)
}
