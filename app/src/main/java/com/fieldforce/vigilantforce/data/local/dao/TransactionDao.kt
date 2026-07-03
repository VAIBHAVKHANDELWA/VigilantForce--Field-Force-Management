package com.fieldforce.vigilantforce.data.local.dao

import androidx.room.*
import com.fieldforce.vigilantforce.data.local.entities.TransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(transaction: TransactionEntity): Long

    @Query("SELECT * FROM transactions WHERE merchant_id = :merchantId")
    fun getTransactionsForMerchant(merchantId: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE sync_status = 'PENDING'")
    suspend fun getUnsyncedTransactions(): List<TransactionEntity>

    @Query("UPDATE transactions SET sync_status = 'SYNCHRONIZED' WHERE transaction_id = :id")
    suspend fun markSynced(id: Long)

    @Query("SELECT * FROM transactions")
    fun getAllTransactions(): kotlinx.coroutines.flow.Flow<List<TransactionEntity>>
}
