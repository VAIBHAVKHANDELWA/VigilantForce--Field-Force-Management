package com.fieldforce.vigilantforce.data.model

data class Allocation(
    var allocationId: String = "",
    val salesmanId: String = "",
    val salesmanName: String = "",
    val salesmanEmail: String = "",
    val storeId: String = "",
    val storeName: String = "",
    val dateString: String = "",
    val status: String = "PENDING",
    val taskType: String = "PAYMENT", // PAYMENT, ORDER, PITCH
    val targetVerificationOtp: String = "",
    val companyId: String = ""
)
