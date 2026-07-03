package com.fieldforce.vigilantforce.data.model

import com.google.firebase.firestore.PropertyName

/**
 * Standardized User model for Firestore '/users' collection.
 */
data class User(
    val uid: String = "",
    val name: String = "",
    val email: String = "",
    @get:PropertyName("userRole")
    @set:PropertyName("userRole")
    var userRole: String = "SALESMAN",
    val companyId: String = "",
    val isActive: Boolean = true
)
