package com.fieldforce.vigilantforce.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Entity representing a task verification or visit log.
 */
@Entity(tableName = "visits")
data class VisitEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "visit_id")
    val id: Long = 0,

    @ColumnInfo(name = "merchant_id")
    val merchantId: Long,

    @ColumnInfo(name = "agent_id")
    val agentId: Int,

    @ColumnInfo(name = "task_type")
    val taskType: String, // COLD_CALL, SALES_PITCH, DELIVERY_COLLECTION

    @ColumnInfo(name = "status")
    val status: String, // PENDING, COMPLETED, FAILED

    @ColumnInfo(name = "check_in_time")
    val checkInTime: Long,

    @ColumnInfo(name = "check_out_time")
    val checkOutTime: Long? = null,

    @ColumnInfo(name = "latitude")
    val latitude: Double,

    @ColumnInfo(name = "longitude")
    val longitude: Double,

    @ColumnInfo(name = "distance_meters")
    val distanceMeters: Double,

    @ColumnInfo(name = "is_pitch_compliant")
    val isPitchCompliant: Boolean = true,

    @ColumnInfo(name = "photo_url")
    val photoUrl: String? = null,

    @ColumnInfo(name = "amount_collected")
    val amountCollected: Double = 0.0,

    @ColumnInfo(name = "is_reconciled")
    val isReconciled: Boolean = false,

    @ColumnInfo(name = "is_synced")
    val isSynced: Boolean = false
)
