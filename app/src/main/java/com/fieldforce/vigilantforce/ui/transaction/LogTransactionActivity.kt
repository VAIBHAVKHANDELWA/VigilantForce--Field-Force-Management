package com.fieldforce.vigilantforce.ui.transaction

import android.annotation.SuppressLint
import android.location.Location
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.fieldforce.vigilantforce.data.local.AppDatabase
import com.fieldforce.vigilantforce.data.local.entities.MerchantEntity
import com.fieldforce.vigilantforce.data.local.entities.TransactionEntity
import com.fieldforce.vigilantforce.databinding.ActivityLogTransactionBinding
import com.fieldforce.vigilantforce.utils.LocationValidator
import com.fieldforce.vigilantforce.utils.MockLocationException
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class LogTransactionActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLogTransactionBinding
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var merchantId: Long = -1
    private var currentMerchant: MerchantEntity? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLogTransactionBinding.inflate(layoutInflater)
        setContentView(binding.root)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(applicationContext)
        merchantId = intent.getLongExtra(EXTRA_MERCHANT_ID, -1)

        if (merchantId == -1L) {
            Toast.makeText(this, "Invalid Merchant", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        loadMerchant()

        binding.btnSubmitTransaction.setOnClickListener {
            validateAndSubmit()
        }
    }

    private fun loadMerchant() {
        val database = AppDatabase.getDatabase(this)
        lifecycleScope.launch {
            currentMerchant = database.merchantDao().getMerchantById(merchantId).first()
        }
    }

    private fun validateAndSubmit() {
        val amountStr = binding.editAmount.text.toString().trim()
        if (amountStr.isEmpty()) {
            Toast.makeText(this, "Please enter an amount or quantity", Toast.LENGTH_SHORT).show()
            return
        }

        val amount = amountStr.toDoubleOrNull() ?: 0.0
        val type = if (binding.radioCash.isChecked) "CASH" else "BULK"

        checkLocationAndSave(amount, type)
    }

    @SuppressLint("MissingPermission")
    private fun checkLocationAndSave(amount: Double, type: String) {
        fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
            .addOnSuccessListener { location: Location? ->
                if (location != null) {
                    try {
                        // 1. Final Anti-Fraud Location Validation
                        LocationValidator.validateLocationAuthenticity(location)

                        currentMerchant?.let { merchant ->
                            val distance = LocationValidator.calculateDistance(
                                location.latitude, location.longitude,
                                merchant.latitude, merchant.longitude
                            )

                            if (distance <= 50.0) {
                                saveTransaction(amount, type)
                            } else {
                                Toast.makeText(this, "Security Error: You must be at the shop to log a transaction.", Toast.LENGTH_LONG).show()
                            }
                        }
                    } catch (e: MockLocationException) {
                        Toast.makeText(this, "SECURITY ALERT: Fake GPS detected. Transaction blocked.", Toast.LENGTH_LONG).show()
                        finish()
                    }
                } else {
                    Toast.makeText(this, "Unable to verify location. Please try again.", Toast.LENGTH_SHORT).show()
                }
            }
    }

    private fun saveTransaction(amount: Double, type: String) {
        val database = AppDatabase.getDatabase(this)
        lifecycleScope.launch(Dispatchers.IO) {
            // 2. Create and Save Transaction
            val transaction = TransactionEntity(
                merchantId = merchantId,
                type = type,
                amount = amount
            )
            database.transactionDao().insertTransaction(transaction)

            // 3. Update Merchant Status
            currentMerchant?.let {
                val updatedMerchant = it.copy(status = "VISITED")
                database.merchantDao().updateMerchant(updatedMerchant)
            }

            // 4. Prepare JSON Payload for Sync
            val payload = JSONObject().apply {
                put("merchant_id", merchantId)
                put("type", type)
                put("amount", amount)
                put("timestamp", transaction.timestamp)
                put("status", "VISITED")
            }
            Log.d("VigilantForce_Sync", "Prepared Payload: $payload")

            withContext(Dispatchers.Main) {
                Toast.makeText(this@LogTransactionActivity, "Transaction Successful!", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    companion object {
        const val EXTRA_MERCHANT_ID = "extra_merchant_id"
    }
}
