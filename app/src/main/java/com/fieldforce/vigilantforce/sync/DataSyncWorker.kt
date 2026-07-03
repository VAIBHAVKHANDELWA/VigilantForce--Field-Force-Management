package com.fieldforce.vigilantforce.sync

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.fieldforce.vigilantforce.data.local.AppDatabase
import com.fieldforce.vigilantforce.data.model.Transaction
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID

class DataSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    private val firestore = FirebaseFirestore.getInstance()
    private val database = AppDatabase.getDatabase(appContext)

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            Log.d("DataSyncWorker", "Starting background synchronization...")

            // 1. Sync Offline Transactions
            val unsyncedTransactions = database.transactionDao().getUnsyncedTransactions()
            unsyncedTransactions.forEach { local ->
                try {
                    val merchant = database.merchantDao().getMerchantByIdSync(local.merchantId)
                    val transactionData = Transaction(
                        transactionId = UUID.randomUUID().toString(),
                        storeId = local.merchantId.toString(),
                        storeName = merchant?.shopName ?: "Unknown Store",
                        amount = local.amount,
                        timestamp = local.timestamp,
                        type = local.type,
                        reconciliationStatus = local.reconciliationStatus
                    )

                    // Upload to Firestore
                    firestore.collection("transactions")
                        .document(transactionData.transactionId)
                        .set(transactionData)
                        .await()

                    // Flag local cache as synced
                    database.transactionDao().markSynced(local.id)
                } catch (e: Exception) {
                    Log.e("DataSyncWorker", "Failed to sync transaction ${local.id}: ${e.message}")
                }
            }

            // 2. Sync Offline Pitches (New Leads)
            val unsyncedPitches = database.merchantDao().getUnsyncedPitches()
            unsyncedPitches.forEach { pitch ->
                try {
                    // UNIFIED FIRESTORE KEY SCHEMA
                    val pitchData = hashMapOf(
                        "name" to pitch.shopName,
                        "ownerName" to pitch.ownerName,
                        "phone" to pitch.ownerPhone,
                        "latitude" to pitch.latitude,
                        "longitude" to pitch.longitude,
                        "companyId" to pitch.companyId,
                        "onboarding_status" to "VERIFIED"
                    )

                    firestore.collection("stores")
                        .add(pitchData)
                        .await()

                    database.merchantDao().markSynced(pitch.id)
                } catch (e: Exception) {
                    Log.e("DataSyncWorker", "Failed to sync pitch ${pitch.id}: ${e.message}")
                }
            }

            Log.d("DataSyncWorker", "Synchronization complete.")
            Result.success()
        } catch (e: Exception) {
            Log.e("DataSyncWorker", "Critical sync failure: ${e.message}")
            Result.retry()
        }
    }
}
