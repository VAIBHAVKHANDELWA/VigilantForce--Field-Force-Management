package com.fieldforce.vigilantforce.data.local.dao

import androidx.room.*
import com.fieldforce.vigilantforce.data.local.entities.AllocationEntity

@Dao
interface AllocationDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllocation(allocation: AllocationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllocations(allocations: List<AllocationEntity>)

    @Query("SELECT * FROM allocations WHERE date_string = :dateString AND company_id = :companyId")
    suspend fun getAllocationsForDate(dateString: String, companyId: String): List<AllocationEntity>

    @Query("SELECT * FROM allocations WHERE salesman_id = :userId AND date_string = :dateString AND company_id = :companyId")
    fun getAllocationsForSalesman(userId: String, dateString: String, companyId: String): kotlinx.coroutines.flow.Flow<List<AllocationEntity>>

    @Query("SELECT COUNT(*) FROM allocations")
    suspend fun getAllocationsCount(): Int

    @Query("UPDATE allocations SET status = :status WHERE allocation_id = :allocId")
    suspend fun updateStatus(allocId: String, status: String)

    @Query("UPDATE allocations SET status = :status, order_payload = :payload WHERE allocation_id = :allocId")
    suspend fun updateStatusWithOrder(allocId: String, status: String, payload: String)

    @Query("DELETE FROM allocations")
    suspend fun clearAll()
}
