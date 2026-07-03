package com.fieldforce.vigilantforce.ui.salesman

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.fieldforce.vigilantforce.AppConfig
import com.fieldforce.vigilantforce.R
import com.fieldforce.vigilantforce.data.local.AppDatabase
import com.fieldforce.vigilantforce.data.local.entities.MerchantEntity
import com.fieldforce.vigilantforce.databinding.ActivityAddMerchantBinding
import com.fieldforce.vigilantforce.ui.map.MapPickerActivity
import com.fieldforce.vigilantforce.utils.UserSessionManager
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class AddMerchantActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAddMerchantBinding
    private lateinit var sessionManager: UserSessionManager
    private val firestore = FirebaseFirestore.getInstance()

    private var currentLat: Double = 0.0
    private var currentLon: Double = 0.0

    private val mapPickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val latitude = result.data!!.getDoubleExtra(MapPickerActivity.EXTRA_LATITUDE, 0.0)
            val longitude = result.data!!.getDoubleExtra(MapPickerActivity.EXTRA_LONGITUDE, 0.0)
            
            currentLat = latitude
            currentLon = longitude
            
            binding.tvLatitude.setText(currentLat.toString())
            binding.tvLongitude.setText(currentLon.toString())
            
            Toast.makeText(this, "Location coordinates locked successfully.", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAddMerchantBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sessionManager = UserSessionManager(this)

        setupToolbar()
        
        binding.btnOpenMapPicker.setOnClickListener {
            val intent = Intent(this, MapPickerActivity::class.java)
            mapPickerLauncher.launch(intent)
        }

        binding.btnSubmitMerchant.setOnClickListener {
            validateAndSubmit()
        }

        // 2. VISIBILITY TOGGLE LOGIC INDEPENDENCE
        binding.radioGroupMerchantType.setOnCheckedChangeListener { _, checkedId ->
            if (checkedId == R.id.radioVerified) {
                binding.verifiedFieldsContainer.visibility = View.VISIBLE
            } else {
                binding.verifiedFieldsContainer.visibility = View.GONE
            }
        }
    }

    private fun setupToolbar() {
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { finish() }
    }

    private fun validateAndSubmit() {
        val storeNameInput = binding.etStoreName.text.toString().trim()
        val ownerNameInput = binding.etOwnerName.text.toString().trim()
        val contactPhoneInput = binding.etContactPhone.text.toString().trim()

        // 2. SUBMISSION VALIDATION LOGIC
        if (storeNameInput.isEmpty() || ownerNameInput.isEmpty() || contactPhoneInput.isEmpty()) {
            Toast.makeText(this, "Please fill in Store Name, Owner Name, and Contact Phone!", Toast.LENGTH_SHORT).show()
            return
        }
        if (currentLat == 0.0 || currentLon == 0.0) {
            Toast.makeText(this, "Please open the Visual Map and pinpoint the store location first!", Toast.LENGTH_SHORT).show()
            return
        }

        val isVerifiedStore = binding.radioVerified.isChecked
        val statusString = if (isVerifiedStore) "VERIFIED" else "PROSPECT"

        binding.progressBar.visibility = View.VISIBLE

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                // 1. DYNAMIC PAYLOAD COMPILATION & ROUTING LOGIC
                val merchantPayload = hashMapOf<String, Any?>(
                    "storeId" to "${statusString}_${System.currentTimeMillis()}",
                    "companyId" to "LOCAL_ADMIN", // Auto-assigned by admin portal system context
                    "name" to storeNameInput,
                    "ownerName" to ownerNameInput,
                    "phone" to contactPhoneInput,
                    "latitude" to currentLat,
                    "longitude" to currentLon,
                    "onboarding_status" to statusString
                )

                // 3. SECURE MANUAL PAYLOAD EXTRACTION & SUBMISSION
                if (isVerifiedStore) {
                    // Gather the explicit manual input text fields entered by the Admin
                    val manualAddress = withContext(Dispatchers.Main) { binding.etBusinessAddress.text.toString().trim() }
                    val manualOtp = withContext(Dispatchers.Main) { binding.etInitialOtp.text.toString().trim() }
                    val manualBalance = withContext(Dispatchers.Main) { binding.etStartingBalance.text.toString().toDoubleOrNull() ?: 0.0 }

                    if (manualAddress.isEmpty() || manualOtp.length != 4) {
                        withContext(Dispatchers.Main) {
                            binding.progressBar.visibility = View.GONE
                            Toast.makeText(this@AddMerchantActivity, "Please provide a valid business address and a 4-digit OTP!", Toast.LENGTH_SHORT).show()
                        }
                        return@launch
                    }

                    merchantPayload["address"] = manualAddress
                    merchantPayload["daily_otp"] = manualOtp
                    merchantPayload["outstandingBalance"] = manualBalance
                } else {
                    // Standard baseline fallback metrics for cold lead prospects
                    merchantPayload["address"] = "Prospect Lead Address Placeholder"
                    merchantPayload["daily_otp"] = ""
                    merchantPayload["outstandingBalance"] = 0.0
                }

                // 3. COMMIT FILTERING TO CLOUD WORKSPACES
                if (AppConfig.MOCK_NETWORK_MODE) {
                    val db = AppDatabase.getDatabase(this@AddMerchantActivity)
                    db.merchantDao().insertMerchant(
                        MerchantEntity(
                            shopName = storeNameInput,
                            ownerName = ownerNameInput,
                            ownerPhone = contactPhoneInput,
                            latitude = currentLat,
                            longitude = currentLon,
                            status = if (isVerifiedStore) "ACTIVE" else "PROSPECT",
                            address = merchantPayload["address"] as String,
                            companyId = "LOCAL_ADMIN",
                            outstandingBalance = merchantPayload["outstandingBalance"] as Double,
                            syncStatus = "SYNCHRONIZED"
                        )
                    )
                } else {
                    val docId = merchantPayload["storeId"] as String
                    firestore.collection("stores").document(docId)
                        .set(merchantPayload).await()
                }

                withContext(Dispatchers.Main) {
                    binding.progressBar.visibility = View.GONE
                    val successMsg = if (isVerifiedStore) 
                        "Merchant onboarded as an active Verified Store!" 
                    else 
                        "Prospect lead captured successfully!"
                    
                    Toast.makeText(this@AddMerchantActivity, successMsg, Toast.LENGTH_SHORT).show()
                    
                    // Clear inputs
                    binding.etStoreName.text?.clear()
                    binding.etOwnerName.text?.clear()
                    binding.etContactPhone.text?.clear()

                    finish()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    binding.progressBar.visibility = View.GONE
                    Toast.makeText(this@AddMerchantActivity, "Onboarding Submission Error: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}
