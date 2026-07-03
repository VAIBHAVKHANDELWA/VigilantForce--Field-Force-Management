package com.fieldforce.vigilantforce.data.local.dao

import androidx.room.*
import com.fieldforce.vigilantforce.data.local.entities.MerchantEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MerchantDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMerchant(merchant: MerchantEntity): Long

    @Update
    suspend fun updateMerchant(merchant: MerchantEntity)

    @Delete
    suspend fun deleteMerchant(merchant: MerchantEntity): Int

    @Query("SELECT * FROM merchants WHERE company_id = :companyId ORDER BY shop_name ASC")
    fun getAllMerchantsFlow(companyId: String): Flow<List<MerchantEntity>>

    @Query("SELECT * FROM merchants WHERE company_id = :companyId")
    suspend fun getAllMerchants(companyId: String): List<MerchantEntity>

    @Query("SELECT * FROM merchants WHERE merchant_id = :id")
    fun getMerchantById(id: Long): Flow<MerchantEntity?>

    @Query("SELECT * FROM merchants WHERE merchant_id = :id")
    suspend fun getMerchantByIdSync(id: Long): MerchantEntity?

    @Query("SELECT * FROM merchants WHERE status = 'PROSPECT' AND sync_status = 'PENDING'")
    suspend fun getUnsyncedPitches(): List<MerchantEntity>

    @Query("UPDATE merchants SET sync_status = 'SYNCHRONIZED' WHERE merchant_id = :id")
    suspend fun markSynced(id: Long)

    @Query("SELECT * FROM merchants WHERE latitude = 0.0 OR longitude = 0.0")
    suspend fun getMerchantsWithMissingCoordinates(): List<MerchantEntity>
}
