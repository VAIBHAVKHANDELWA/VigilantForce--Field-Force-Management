package com.fieldforce.vigilantforce.utils

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/**
 * Handles corporate admin bulk ingestion of merchant records to Firestore.
 */
object BulkOnboardingManager {

    /**
     * Simulates ingestion from a parsed CSV/Excel array.
     */
    suspend fun ingestMerchantBatch(merchants: List<Map<String, Any>>) {
        val firestore = FirebaseFirestore.getInstance()
        val batch = firestore.batch()

        merchants.forEach { data ->
            val storeId = data["store_id"]?.toString() ?: return@forEach
            val storeRef = firestore.collection("stores").document(storeId)
            
            val payload = hashMapOf(
                "shopName" to (data["store_name"] ?: ""),
                "ownerName" to (data["owner_name"] ?: ""),
                "ownerPhone" to (data["contact_number"] ?: ""),
                "address" to (data["business_address"] ?: ""),
                "outstandingBalance" to (data["outstanding_balance"] ?: 0.0),
                "latitude" to (data["latitude"] ?: 0.0),
                "longitude" to (data["longitude"] ?: 0.0),
                "onboarding_status" to "VERIFIED",
                "status" to "ACTIVE",
                "ingestedAt" to System.currentTimeMillis()
            )
            
            batch.set(storeRef, payload)
        }

        try {
            batch.commit().await()
            Log.d("BulkIngestion", "Successfully ingested ${merchants.size} records to cloud storage")
        } catch (e: Exception) {
            Log.e("BulkIngestion", "Batch transaction failure: ${e.message}")
        }
    }
}
