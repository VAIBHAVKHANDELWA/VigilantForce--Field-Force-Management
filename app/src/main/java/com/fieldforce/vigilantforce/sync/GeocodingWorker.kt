package com.fieldforce.vigilantforce.sync

import android.content.Context
import android.location.Geocoder
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.fieldforce.vigilantforce.data.local.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Background worker to resolve missing coordinates for merchants using their business address.
 */
class GeocodingWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val database = AppDatabase.getDatabase(applicationContext)
        val geocoder = Geocoder(applicationContext, Locale.getDefault())

        try {
            val backlogMerchants = database.merchantDao().getMerchantsWithMissingCoordinates()
            Log.d("GeocodingWorker", "Found ${backlogMerchants.size} merchants requiring geocoding")

            backlogMerchants.forEach { merchant ->
                if (merchant.address.isNotEmpty()) {
                    try {
                        val addresses = geocoder.getFromLocationName(merchant.address, 1)
                        if (!addresses.isNullOrEmpty()) {
                            val resolvedLocation = addresses[0]
                            val updatedMerchant = merchant.copy(
                                latitude = resolvedLocation.latitude,
                                longitude = resolvedLocation.longitude
                            )
                            database.merchantDao().updateMerchant(updatedMerchant)
                            Log.d("GeocodingWorker", "Resolved coordinates for ${merchant.shopName}: ${resolvedLocation.latitude}, ${resolvedLocation.longitude}")
                        }
                    } catch (e: Exception) {
                        Log.e("GeocodingWorker", "Geocoding failed for ${merchant.shopName}: ${e.message}")
                    }
                }
            }
            Result.success()
        } catch (e: Exception) {
            Log.e("GeocodingWorker", "Backlog iteration failed: ${e.message}")
            Result.retry()
        }
    }
}
