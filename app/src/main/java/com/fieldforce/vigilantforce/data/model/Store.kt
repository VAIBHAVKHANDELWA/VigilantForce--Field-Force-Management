package com.fieldforce.vigilantforce.data.model

data class Store(
    val storeId: String = "",
    val storeName: String = "",
    val address: String = "",
    val outstandingBalance: Double = 0.0,
    val companyId: String = "",
    val onboarding_status: String = "",
    var isSelected: Boolean = false
)
