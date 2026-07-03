package com.fieldforce.vigilantforce.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "allocations")
data class AllocationEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "allocation_id")
    val allocationId: String,

    @ColumnInfo(name = "salesman_id")
    val salesmanId: String,

    @ColumnInfo(name = "salesman_name")
    val salesmanName: String,

    @ColumnInfo(name = "store_id")
    val storeId: String,

    @ColumnInfo(name = "store_name")
    val storeName: String,

    @ColumnInfo(name = "date_string")
    val dateString: String,

    @ColumnInfo(name = "task_type")
    val taskType: String, // PAYMENT, ORDER, PITCH

    @ColumnInfo(name = "status")
    val status: String, // PENDING, COMPLETED

    @ColumnInfo(name = "company_id")
    val companyId: String = "",

    @ColumnInfo(name = "order_payload")
    val orderPayload: String? = null
)
