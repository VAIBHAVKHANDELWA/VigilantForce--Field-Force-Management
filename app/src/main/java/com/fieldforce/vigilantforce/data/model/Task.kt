package com.fieldforce.vigilantforce.data.model

import com.google.firebase.firestore.PropertyName

data class Task(
    @get:PropertyName("taskId") @set:PropertyName("taskId")
    var taskId: String = "",
    
    @get:PropertyName("salesmanEmail") @set:PropertyName("salesmanEmail")
    var salesmanEmail: String = "",
    
    @get:PropertyName("storeId") @set:PropertyName("storeId")
    var storeId: String = "",
    
    @get:PropertyName("storeName") @set:PropertyName("storeName")
    var storeName: String = "",
    
    @get:PropertyName("taskType") @set:PropertyName("taskType")
    var taskType: String = "", // PAYMENT, ORDER, DELIVERY
    
    @get:PropertyName("allocationDate") @set:PropertyName("allocationDate")
    var allocationDate: String = "", // yyyy-MM-dd
    
    @get:PropertyName("status") @set:PropertyName("status")
    var status: String = "PENDING", // PENDING, COMPLETED
    
    @get:PropertyName("collectedAmount") @set:PropertyName("collectedAmount")
    var collectedAmount: Double = 0.0,
    
    @get:PropertyName("photoUrl") @set:PropertyName("photoUrl")
    var photoUrl: String = "",
    
    @get:PropertyName("completionTimestamp") @set:PropertyName("completionTimestamp")
    var completionTimestamp: Long = 0,
    
    @get:PropertyName("companyId") @set:PropertyName("companyId")
    var companyId: String = ""
)
