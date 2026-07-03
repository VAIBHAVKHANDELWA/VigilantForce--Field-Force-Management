package com.fieldforce.vigilantforce.data.model

data class Transaction(
    val transactionId: String = "",
    val storeId: String = "",
    val storeName: String = "",
    val salesmanId: String = "",
    val salesmanName: String = "",
    val amount: Double = 0.0,
    val timestamp: Long = 0,
    val type: String = "CASH",
    val reconciliationStatus: String = "PENDING_VERIFICATION"
)
