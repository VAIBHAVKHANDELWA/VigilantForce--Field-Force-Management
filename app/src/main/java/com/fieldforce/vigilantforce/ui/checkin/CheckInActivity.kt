package com.fieldforce.vigilantforce.ui.checkin

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.location.Geocoder
import android.location.Location
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.fieldforce.vigilantforce.data.local.AppDatabase
import com.fieldforce.vigilantforce.data.local.entities.MerchantEntity
import com.fieldforce.vigilantforce.databinding.ActivityCheckInBinding
import com.fieldforce.vigilantforce.ui.camera.WatermarkCameraActivity
import com.fieldforce.vigilantforce.ui.transaction.LogTransactionActivity
import com.fieldforce.vigilantforce.utils.LocationValidator
import com.fieldforce.vigilantforce.utils.MockLocationException
import com.fieldforce.vigilantforce.utils.TelemetryAuditor
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CheckInActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCheckInBinding
    private var currentMerchant: MerchantEntity? = null
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    
    // Anti-Fraud Sensor Auditing
    private lateinit var sensorManager: SensorManager
    private val telemetryAuditor = TelemetryAuditor()

    // 1. Location Permission Launcher
    private val requestLocationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            verifyLocationAndUnlockUI()
        } else {
            Toast.makeText(this, "Location permission required for security verification.", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    // 2. The Camera Permission Launcher
    private val requestCameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            scanCardLauncher.launch(null)
        } else {
            Toast.makeText(this, "Camera permission is required to scan cards.", Toast.LENGTH_SHORT).show()
        }
    }

    // 3. The ML Kit OCR Launcher
    private val scanCardLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            val image = InputImage.fromBitmap(bitmap, 0)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val rawText = visionText.text
                    val cleanText = rawText.replace(Regex("[\\s\\-\\(\\)\\.]"), "")
                    val phoneNumberRegex = Regex("\\+?\\d{10,13}")
                    val match = phoneNumberRegex.find(cleanText)

                    if (match != null) {
                        val extractedNumber = match.value
                        binding.textPhoneDetail.text = "Extracted Phone: $extractedNumber"

                        currentMerchant?.let { merchant ->
                            val database = AppDatabase.getDatabase(this@CheckInActivity)
                            lifecycleScope.launch(Dispatchers.IO) {
                                val updatedMerchant = merchant.copy(
                                    ownerPhone = extractedNumber,
                                    status = "NURTURE"
                                )
                                database.merchantDao().updateMerchant(updatedMerchant)

                                withContext(Dispatchers.Main) {
                                    Toast.makeText(this@CheckInActivity, "Lead Saved! Moved to Nurture Phase.", Toast.LENGTH_SHORT).show()
                                    finish()
                                }
                            }
                        }
                    } else {
                        binding.textPhoneDetail.text = "Raw OCR Text:\n$rawText"
                        Toast.makeText(this@CheckInActivity, "No valid number found in raw text.", Toast.LENGTH_LONG).show()
                    }
                }
                .addOnFailureListener { e ->
                    Toast.makeText(this, "Text recognition failed: ${e.message}", Toast.LENGTH_SHORT).show()
                }
        }
    }

    // 4. The Watermark Camera Launcher
    private val cameraLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val imageUri = result.data?.data
            binding.imageVerification.setImageURI(imageUri)

            currentMerchant?.let { merchant ->
                val database = AppDatabase.getDatabase(this@CheckInActivity)
                lifecycleScope.launch(Dispatchers.IO) {
                    val updatedMerchant = merchant.copy(status = "PHOTO_VERIFIED")
                    database.merchantDao().updateMerchant(updatedMerchant)

                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@CheckInActivity, "Photo Verified & Saved!", Toast.LENGTH_SHORT).show()
                        finish()
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCheckInBinding.inflate(layoutInflater)
        setContentView(binding.root)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(applicationContext)
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager

        // Lock UI by default
        binding.btnScanCard.visibility = View.GONE
        binding.btnLogTransaction.visibility = View.GONE

        val merchantId = intent.getLongExtra("MERCHANT_ID", -1)

        if (merchantId != -1L) {
            val database = AppDatabase.getDatabase(this)
            lifecycleScope.launch {
                database.merchantDao().getMerchantById(merchantId).collectLatest { merchant ->
                    currentMerchant = merchant
                    merchant?.let {
                        binding.textShopName.text = it.shopName
                        binding.textOwnerName.text = "Owner: ${it.ownerName}"
                        binding.textPhoneDetail.text = "Phone: ${it.ownerPhone}"
                        binding.textStatus.text = "Status: ${it.status}"

                        // Trigger Location Verification
                        checkPermissionsAndVerify()
                    }
                }
            }
        }

        binding.btnScanCard.setOnClickListener {
            if (!telemetryAuditor.isAgentMoving()) {
                Toast.makeText(this, "Motion not detected. Please handle your device to verify presence.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }

            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                scanCardLauncher.launch(null)
            } else {
                requestCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }

        binding.btnLogTransaction.setOnClickListener {
            if (!telemetryAuditor.isAgentMoving()) {
                Toast.makeText(this, "Motion not detected. Please handle your device to verify presence.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }

            val intent = Intent(this, LogTransactionActivity::class.java).apply {
                putExtra(LogTransactionActivity.EXTRA_MERCHANT_ID, currentMerchant?.id ?: -1L)
            }
            startActivity(intent)
            finish()
        }

        binding.btnTakePhoto.setOnClickListener {
            val intent = Intent(this, WatermarkCameraActivity::class.java).apply {
                putExtra(WatermarkCameraActivity.EXTRA_LATITUDE, currentMerchant?.latitude ?: 0.0)
                putExtra(WatermarkCameraActivity.EXTRA_LONGITUDE, currentMerchant?.longitude ?: 0.0)
            }
            cameraLauncher.launch(intent)
        }
    }

    override fun onResume() {
        super.onResume()
        sensorManager.registerListener(
            telemetryAuditor,
            sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER),
            SensorManager.SENSOR_DELAY_NORMAL
        )
        sensorManager.registerListener(
            telemetryAuditor,
            sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE),
            SensorManager.SENSOR_DELAY_NORMAL
        )
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(telemetryAuditor)
    }

    private fun checkPermissionsAndVerify() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            verifyLocationAndUnlockUI()
        } else {
            requestLocationPermissionLauncher.launch(arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ))
        }
    }

    @SuppressLint("MissingPermission")
    private fun verifyLocationAndUnlockUI() {
        fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
            .addOnSuccessListener { location: Location? ->
                if (location != null) {
                    lifecycleScope.launch {
                        try {
                            // 1. Mock Blocker
                            LocationValidator.validateLocationAuthenticity(location)

                            // 2. Dynamic Geocoding if coordinates are missing
                            currentMerchant?.let { merchant ->
                                var merchantLat = merchant.latitude
                                var merchantLng = merchant.longitude

                                if (merchantLat == 0.0 && merchantLng == 0.0) {
                                    val coords = withContext(Dispatchers.IO) {
                                        fetchCoordinatesFromAddress(merchant.address)
                                    }
                                    if (coords != null) {
                                        merchantLat = coords.first
                                        merchantLng = coords.second
                                        
                                        // Cache coordinates permanently
                                        val updatedMerchant = merchant.copy(
                                            latitude = merchantLat,
                                            longitude = merchantLng
                                        )
                                        withContext(Dispatchers.IO) {
                                            AppDatabase.getDatabase(this@CheckInActivity)
                                                .merchantDao().updateMerchant(updatedMerchant)
                                        }
                                        currentMerchant = updatedMerchant
                                    }
                                }

                                // 3. Geofence Check
                                if (merchantLat != 0.0 || merchantLng != 0.0) {
                                    val distance = LocationValidator.calculateDistance(
                                        location.latitude, location.longitude,
                                        merchantLat, merchantLng
                                    )

                                    if (distance <= 50.0) {
                                        updateUIButtons(merchant.status)
                                    } else {
                                        lockUI("Too far from merchant (${distance.toInt()}m). Please get closer.")
                                    }
                                } else {
                                    Toast.makeText(this@CheckInActivity, "Could not verify merchant location.", Toast.LENGTH_LONG).show()
                                }
                            }
                        } catch (e: MockLocationException) {
                            Toast.makeText(this@CheckInActivity, "SECURITY ALERT: Fake GPS detected.", Toast.LENGTH_LONG).show()
                            finish()
                        }
                    }
                } else {
                    Toast.makeText(this, "Unable to retrieve location. Try again.", Toast.LENGTH_SHORT).show()
                }
            }
    }

    private fun fetchCoordinatesFromAddress(address: String): Pair<Double, Double>? {
        return try {
            val geocoder = Geocoder(this)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val results = geocoder.getFromLocationName(address, 1)
                results?.firstOrNull()?.let { Pair(it.latitude, it.longitude) }
            } else {
                @Suppress("DEPRECATION")
                val results = geocoder.getFromLocationName(address, 1)
                results?.firstOrNull()?.let { Pair(it.latitude, it.longitude) }
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun updateUIButtons(status: String) {
        if (status == "PROSPECT") {
            binding.btnScanCard.visibility = View.VISIBLE
            binding.btnLogTransaction.visibility = View.GONE
        } else if (status == "ACTIVE") {
            binding.btnLogTransaction.visibility = View.VISIBLE
            binding.btnScanCard.visibility = View.GONE
        }
    }

    private fun lockUI(message: String) {
        binding.btnScanCard.visibility = View.GONE
        binding.btnLogTransaction.visibility = View.GONE
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }
}
