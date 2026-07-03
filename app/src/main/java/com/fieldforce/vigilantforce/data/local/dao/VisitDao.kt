package com.fieldforce.vigilantforce.data.local.dao

import androidx.room.*
import com.fieldforce.vigilantforce.data.local.entities.VisitEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for the visits table.
 */
@Dao
interface VisitDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVisit(visit: VisitEntity): Long

    @Update
    suspend fun updateVisit(visit: VisitEntity): Int

    @Query("SELECT * FROM visits WHERE merchant_id = :merchantId ORDER BY check_in_time DESC")
    fun getVisitsForMerchant(merchantId: Long): Flow<List<VisitEntity>>

    @Query("SELECT * FROM visits ORDER BY check_in_time DESC")
    fun getAllVisits(): Flow<List<VisitEntity>>

    @Query("SELECT * FROM visits WHERE visit_id = :id")
    suspend fun getVisitById(id: Long): VisitEntity?

    @Query("SELECT * FROM visits WHERE is_synced = 0")
    suspend fun getUnsyncedVisits(): List<VisitEntity>
}
