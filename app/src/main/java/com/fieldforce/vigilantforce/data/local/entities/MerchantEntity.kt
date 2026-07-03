package com.fieldforce.vigilantforce.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Entity representing a Merchant/Shop profile.
 */
@Entity(tableName = "merchants")
data class MerchantEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "merchant_id")
    val id: Long = 0,

    @ColumnInfo(name = "shop_name")
    val shopName: String,

    @ColumnInfo(name = "owner_name")
    val ownerName: String,

    @ColumnInfo(name = "owner_phone")
    val ownerPhone: String,

    @ColumnInfo(name = "latitude")
    val latitude: Double,

    @ColumnInfo(name = "longitude")
    val longitude: Double,

    @ColumnInfo(name = "status")
    val status: String, // PROSPECT, NURTURE, ACTIVE

    @ColumnInfo(name = "outstanding_balance")
    val outstandingBalance: Double = 0.0,

    @ColumnInfo(name = "company_id")
    val companyId: String = "",

    @ColumnInfo(name = "sync_status")
    val syncStatus: String = "SYNCHRONIZED",

    @ColumnInfo(name = "address")
    val address: String = ""
)
