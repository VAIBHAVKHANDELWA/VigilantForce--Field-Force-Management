package com.fieldforce.vigilantforce.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "transaction_id")
    val id: Long = 0,

    @ColumnInfo(name = "merchant_id")
    val merchantId: Long,

    @ColumnInfo(name = "type")
    val type: String, // CASH, BULK

    @ColumnInfo(name = "amount")
    val amount: Double,

    @ColumnInfo(name = "reconciliation_status")
    val reconciliationStatus: String = "PENDING_VERIFICATION",

    @ColumnInfo(name = "sync_status")
    val syncStatus: String = "PENDING", // PENDING, SYNCHRONIZED

    @ColumnInfo(name = "timestamp")
    val timestamp: Long = System.currentTimeMillis()
)
