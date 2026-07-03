package com.fieldforce.vigilantforce.ui.salesman

import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.fieldforce.vigilantforce.AppConfig
import com.fieldforce.vigilantforce.data.model.Store
import com.fieldforce.vigilantforce.databinding.ActivityCollectCashBinding
import com.fieldforce.vigilantforce.utils.UserSessionManager
import com.google.firebase.firestore.BuildConfig
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.*

class CollectCashActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCollectCashBinding
    private val db = FirebaseFirestore.getInstance()
    private lateinit var sessionManager: UserSessionManager
    private var taskListenerRegistration: ListenerRegistration? = null

    // TWILIO API CONFIGURATION
    val properties = Properties().apply {
        val file = File("local.properties")
        if (file.exists()) {
            file.inputStream().use { load(it) }
        }
    }

    private val TWILIO_ACCOUNT_SID = properties.getProperty("TWILIO_ACCOUNT_SID") ?: System.getenv("TWILIO_ACCOUNT_SID")
    private val TWILIO_AUTH_TOKEN = properties.getProperty("TWILIO_AUTH_TOKEN") ?: System.getenv("TWILIO_AUTH_TOKEN")
    private val TWILIO_FROM_NUMBER = properties.getProperty("TWILIO_FROM_NUMBER") ?: System.getenv("TWILIO_FROM_NUMBER")
    private val httpClient = OkHttpClient()

    // 1. DATE & SESSION TOKEN ACQUISITION
    private val currentWorkerEmail by lazy { sessionManager.getUserEmail() ?: "" }
    private val currentDateString by lazy {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        sdf.format(Date())
    }

    private val allocatedMerchantsList = mutableListOf<Pair<String, String>>()
    private lateinit var spinnerAdapter: ArrayAdapter<String>

    private var currentStoreBalance: Double = 0.0
    private var merchantPhone: String = ""
    private var generatedOtp: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCollectCashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sessionManager = UserSessionManager(this)
        setupToolbar()
        
        // 2. DYNAMIC LIVE TASK-TO-MERCHANT FILTERING QUERY
        setupLiveAllocatedMerchantSpinner()

        binding.btnExecuteCollection.setOnClickListener {
            handleCollectionRequest()
        }
    }

    private fun setupToolbar() {
        setSupportActionBar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener { finish() }
    }

    private fun setupLiveAllocatedMerchantSpinner() {
        binding.progressBar.visibility = View.VISIBLE
        
        taskListenerRegistration = db.collection("tasks")
            .whereEqualTo("salesmanEmail", currentWorkerEmail)
            .whereEqualTo("allocationDate", currentDateString)
            .whereEqualTo("status", "PENDING")
            .addSnapshotListener { snapshot, exception ->
                binding.progressBar.visibility = View.GONE
                
                if (exception != null) {
                    Log.e("VigilantForce_Spinner", "Failed to stream daily task collections: ${exception.message}")
                    return@addSnapshotListener
                }

                if (snapshot != null) {
                    allocatedMerchantsList.clear()
                    val dropdownDisplayNames = mutableListOf<String>()
                    dropdownDisplayNames.add("Select Assigned Merchant...")

                    for (document in snapshot.documents) {
                        val storeId = document.getString("storeId") ?: ""
                        val storeName = document.getString("storeName") ?: "Unnamed Store"
                        
                        if (storeId.isNotEmpty()) {
                            allocatedMerchantsList.add(Pair(storeId, storeName))
                            dropdownDisplayNames.add(storeName)
                        }
                    }

                    spinnerAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, dropdownDisplayNames)
                    spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                    binding.spinnerSelectMerchant.adapter = spinnerAdapter
                    
                    if (allocatedMerchantsList.isEmpty()) {
                        Toast.makeText(this, "No payment tasks allocated to you for today!", Toast.LENGTH_SHORT).show()
                        binding.btnExecuteCollection.isEnabled = false
                        binding.cardMerchantDetails.visibility = View.GONE
                    } else {
                        binding.btnExecuteCollection.isEnabled = true
                    }
                }
            }

        // 3. SELECTION EXTRACTION REFACTOR
        binding.spinnerSelectMerchant.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (position > 0) {
                    val (selectedStoreId, _) = allocatedMerchantsList[position - 1]
                    fetchMerchantOutstandingBalance(selectedStoreId)
                } else {
                    binding.cardMerchantDetails.visibility = View.GONE
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun fetchMerchantOutstandingBalance(storeId: String) {
        binding.progressBar.visibility = View.VISIBLE
        lifecycleScope.launch {
            try {
                val doc = db.collection("stores").document(storeId).get().await()
                if (doc.exists()) {
                    currentStoreBalance = doc.getDouble("outstandingBalance") ?: 0.0
                    merchantPhone = doc.getString("phone") ?: ""
                    binding.tvOutstandingBalance.text = "Outstanding Balance Due: ₹$currentStoreBalance"
                    binding.cardMerchantDetails.visibility = View.VISIBLE
                }
            } catch (e: Exception) {
                Log.e("CollectCash", "Balance sync error: ${e.message}")
            } finally {
                binding.progressBar.visibility = View.GONE
            }
        }
    }

    private fun handleCollectionRequest() {
        val enteredPayment = binding.etCollectionAmount.text.toString().toDoubleOrNull() ?: 0.0
        val inputOtp = binding.etMerchantVerificationOtp.text.toString().trim()

        if (enteredPayment <= 0.0) {
            binding.etCollectionAmount.error = "Please input a valid transaction value"
            return
        }

        if (enteredPayment > currentStoreBalance) {
            binding.etCollectionAmount.error = "Collection amount cannot exceed outstanding balance of ₹$currentStoreBalance"
            return
        }

        if (generatedOtp == null) {
            initiateOtpFlow()
        } else {
            if (inputOtp == generatedOtp || (AppConfig.MOCK_NETWORK_MODE && inputOtp == "1234")) {
                executeAtomicCollection(enteredPayment)
            } else {
                binding.etMerchantVerificationOtp.error = "Invalid Verification Code"
            }
        }
    }

    private fun initiateOtpFlow() {
        val position = binding.spinnerSelectMerchant.selectedItemPosition
        if (position <= 0) return
        
        val (storeId, _) = allocatedMerchantsList[position - 1]
        val otp = (1000..9999).random().toString()
        generatedOtp = otp
        
        binding.progressBar.visibility = View.VISIBLE
        lifecycleScope.launch {
            try {
                // 2. SEND OTP SMS METHOD
                sendVerificationOtpSms(merchantPhone, otp)

                db.collection("stores").document(storeId)
                    .update("daily_otp", otp).await()
                
                Toast.makeText(this@CollectCashActivity, "Verification OTP Generated & Sent to Merchant", Toast.LENGTH_LONG).show()
                binding.btnExecuteCollection.text = "VERIFY OTP & EXECUTE CASH COLLECTION"
            } catch (e: Exception) {
                Toast.makeText(this@CollectCashActivity, "OTP Delivery Failed: ${e.message}", Toast.LENGTH_SHORT).show()
                generatedOtp = null
            } finally {
                binding.progressBar.visibility = View.GONE
            }
        }
    }

    private suspend fun sendVerificationOtpSms(phone: String, otp: String) = withContext(Dispatchers.IO) {
        val messageBody = "VigilantForce Alert: Your secure onboarding validation OTP is $otp. Please provide this to our field executive to clear your cash transaction."
        sendSmsViaTwilio(phone, messageBody)
    }

    private suspend fun sendPaymentReceiptSms(phone: String, amount: Double, remaining: Double) = withContext(Dispatchers.IO) {
        val messageBody = "VigilantForce Ledger Update: Thank you! A cash payment collection of ₹$amount has been successfully verified. Your remaining outstanding balance due is now ₹$remaining."
        sendSmsViaTwilio(phone, messageBody)
    }

    private fun sendSmsViaTwilio(toPhone: String, body: String) {
        // Basic Authentication Header for Twilio
        val authString = "$TWILIO_ACCOUNT_SID:$TWILIO_AUTH_TOKEN"
        val basicAuth = "Basic " + android.util.Base64.encodeToString(authString.toByteArray(), android.util.Base64.NO_WRAP)

        val formBody = FormBody.Builder()
            .add("To", toPhone)
            .add("From", TWILIO_FROM_NUMBER)
            .add("Body", body)
            .build()

        val request = Request.Builder()
            .url("https://api.twilio.com/2010-04-01/Accounts/$TWILIO_ACCOUNT_SID/Messages.json")
            .post(formBody)
            .addHeader("Authorization", basicAuth)
            .build()

        httpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.e("Twilio_Gateway", "SMS Transmission Failed: ${e.message}")
            }

            override fun onResponse(call: Call, response: Response) {
                if (!response.isSuccessful) {
                    Log.e("Twilio_Gateway", "SMS API Error: ${response.body?.string()}")
                } else {
                    Log.d("Twilio_Gateway", "SMS Sent Successfully to $toPhone")
                }
                response.close()
            }
        })
    }

    private fun executeAtomicCollection(enteredPayment: Double) {
        binding.progressBar.visibility = View.VISIBLE
        val position = binding.spinnerSelectMerchant.selectedItemPosition
        val (storeId, storeName) = allocatedMerchantsList[position - 1]

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val finalBalanceResult = db.runTransaction { transaction ->
                    val storeRef = db.collection("stores").document(storeId)
                    val transRef = db.collection("transactions").document(UUID.randomUUID().toString())

                    val storeSnapshot = transaction.get(storeRef)
                    val freshBalance = storeSnapshot.getDouble("outstandingBalance") ?: 0.0

                    // Atomic Decrement
                    val finalBalance = freshBalance - enteredPayment
                    transaction.update(storeRef, "outstandingBalance", finalBalance)
                    transaction.update(storeRef, "daily_otp", FieldValue.delete())

                    // Log Transaction
                    val transData = hashMapOf(
                        "storeId" to storeId,
                        "storeName" to storeName,
                        "amount" to enteredPayment,
                        "salesmanId" to (sessionManager.getUserId() ?: ""),
                        "salesmanName" to (sessionManager.getUserName() ?: ""),
                        "timestamp" to System.currentTimeMillis(),
                        "type" to "CASH",
                        "reconciliationStatus" to "PENDING_VERIFICATION"
                    )
                    transaction.set(transRef, transData)
                    
                    finalBalance
                }.await()

                // Mark task as completed
                updateTaskStatusToCompleted(storeId)

                // 3. SEND TRANSACTION RECEIPT SMS
                sendPaymentReceiptSms(merchantPhone, enteredPayment, finalBalanceResult)

                withContext(Dispatchers.Main) {
                    Toast.makeText(this@CollectCashActivity, "Payment Verified & Credited Successfully! Balance is now: ₹$finalBalanceResult", Toast.LENGTH_LONG).show()
                    finish()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@CollectCashActivity, "Critical Transaction Failure: ${e.message}", Toast.LENGTH_LONG).show()
                }
            } finally {
                withContext(Dispatchers.Main) {
                    binding.progressBar.visibility = View.GONE
                }
            }
        }
    }

    private suspend fun updateTaskStatusToCompleted(storeId: String) {
        try {
            val taskQuery = db.collection("tasks")
                .whereEqualTo("salesmanEmail", currentWorkerEmail)
                .whereEqualTo("allocationDate", currentDateString)
                .whereEqualTo("storeId", storeId)
                .whereEqualTo("status", "PENDING")
                .get().await()

            if (!taskQuery.isEmpty) {
                val taskId = taskQuery.documents[0].id
                db.collection("tasks").document(taskId).update("status", "COMPLETED").await()
            }
        } catch (e: Exception) {
            Log.e("CollectCash", "Failed to mark task completed: ${e.message}")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        taskListenerRegistration?.remove()
    }
}
