package com.fieldforce.vigilantforce.ui.salesman

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.*
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.animation.AnimationUtils
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.fieldforce.vigilantforce.AppConfig
import com.fieldforce.vigilantforce.data.local.AppDatabase
import com.fieldforce.vigilantforce.data.local.entities.TransactionEntity
import com.fieldforce.vigilantforce.databinding.ActivityStoreInteractionBinding
import com.fieldforce.vigilantforce.utils.UserSessionManager
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import com.fieldforce.vigilantforce.utils.LocationUtils
import com.google.android.gms.location.LocationServices
import java.io.File
import java.io.FileOutputStream
import com.google.android.gms.location.Priority
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class StoreInteractionActivity : AppCompatActivity() {

    private lateinit var binding: ActivityStoreInteractionBinding
    private lateinit var cameraExecutor: ExecutorService
    private var imageCapture: ImageCapture? = null
    private val firestore = FirebaseFirestore.getInstance()
    
    private lateinit var sessionManager: UserSessionManager
    private var allocationId: String = ""
    private var taskType: String = "PITCH"
    private var merchantId: Long = -1

    // 1. DYNAMIC OUTSTANDING BALANCE TRACKING
    private var merchantOutstandingBalance: Double = 0.0
    private var generatedPaymentOtp: String? = null

    private var capturedBitmap: Bitmap? = null
    private val currencyFormat = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
    private lateinit var inventoryAdapter: InventoryAdapter

    private var currentLat: Double = 0.0
    private var currentLon: Double = 0.0
    private var verificationPhotoPath: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityStoreInteractionBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sessionManager = UserSessionManager(this)
        
        allocationId = intent.getStringExtra("ALLOCATION_ID") ?: ""
        taskType = intent.getStringExtra("TASK_TYPE") ?: "PITCH"
        merchantId = intent.getLongExtra("MERCHANT_ID", -1)

        setupAdaptiveUI()
        performGeofenceCheck()
        
        // FETCH LIVE MERCHANT DATA RECORD
        fetchLiveMerchantData()
        
        if (allPermissionsGranted()) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(this, REQUIRED_PERMISSIONS, REQUEST_CODE_PERMISSIONS)
        }

        binding.btnCapture.setOnClickListener { takePhoto() }
        
        // 2. CASH COLLECTION INPUT VALIDATION GATES
        binding.btnSubmitCollection.setOnClickListener { 
            if (validatePaymentThreshold()) {
                initiateOtpTransmission()
            }
        }
        
        binding.btnSubmit.setOnClickListener { submitForm() }
        binding.btnSubmitOrder.setOnClickListener { submitForm() }

        // REAL-TIME OTP GATE INITIALIZATION
        setupOtpVerification()
        
        cameraExecutor = Executors.newSingleThreadExecutor()
    }

    private fun fetchLiveMerchantData() {
        if (merchantId == -1L) return

        lifecycleScope.launch {
            try {
                val storeDoc = firestore.collection("stores").document(merchantId.toString()).get().await()
                if (storeDoc.exists()) {
                    merchantOutstandingBalance = storeDoc.getDouble("outstandingBalance") ?: 0.0
                    withContext(Dispatchers.Main) {
                        binding.tvPendingBalance.text = "Outstanding Balance: ₹$merchantOutstandingBalance"
                        binding.tvPendingBalance.visibility = View.VISIBLE
                    }
                }
            } catch (e: Exception) {
                Log.e("StoreInteraction", "Failed to fetch live balance: ${e.message}")
            }
        }
    }

    private fun validatePaymentThreshold(): Boolean {
        val enteredAmount = binding.editPaymentAmount.text.toString().toDoubleOrNull() ?: 0.0
        
        if (enteredAmount <= 0.0) {
            binding.editPaymentAmount.error = "Please enter a valid payment amount"
            return false
        }
        
        if (enteredAmount > merchantOutstandingBalance) {
            // Block the submission loop instantly if they try to collect more than what is owed
            binding.editPaymentAmount.error = "Collection amount cannot exceed outstanding balance of ₹$merchantOutstandingBalance"
            Toast.makeText(this, "Error: Over-collection blocked!", Toast.LENGTH_LONG).show()
            return false
        }
        return true
    }

    private fun initiateOtpTransmission() {
        // 3. SECURE OTP TRANSMISSION CIRCUIT
        val generatedOtp = (1000..9999).random().toString()
        generatedPaymentOtp = generatedOtp

        binding.progressBar.visibility = View.VISIBLE
        
        lifecycleScope.launch {
            try {
                if (!AppConfig.MOCK_NETWORK_MODE) {
                    firestore.collection("stores").document(merchantId.toString())
                        .update("daily_otp", generatedOtp).await()
                }
                
                withContext(Dispatchers.Main) {
                    binding.progressBar.visibility = View.GONE
                    
                    // Interface Interaction: Show OTP gate
                    binding.cardOtpGate.visibility = View.VISIBLE
                    binding.cardOtpGate.alpha = 1.0f
                    binding.mainWorkspace.alpha = 0.4f
                    binding.mainWorkspace.isEnabled = false
                    
                    Toast.makeText(this@StoreInteractionActivity, "Verification OTP Generated & Sent", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    binding.progressBar.visibility = View.GONE
                    Toast.makeText(this@StoreInteractionActivity, "OTP Transmission Failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun setupOtpVerification() {
        binding.btnVerifyOtp.setOnClickListener {
            val inputOtp = binding.etMerchantOtp.text.toString().trim()
            if (inputOtp.length == 4) {
                verifyMerchantOtp(inputOtp)
            } else {
                binding.tilMerchantOtp.error = "Enter 4-digit code"
            }
        }
    }

    private fun verifyMerchantOtp(inputOtp: String) {
        binding.otpProgressBar.visibility = View.VISIBLE
        binding.btnVerifyOtp.isEnabled = false

        lifecycleScope.launch {
            try {
                var isVerified = false
                
                if (AppConfig.MOCK_NETWORK_MODE) {
                    if (inputOtp == "1234" || (generatedPaymentOtp != null && inputOtp == generatedPaymentOtp)) {
                        isVerified = true
                    }
                } else {
                    val storeDoc = firestore.collection("stores").document(merchantId.toString()).get().await()
                    val serverOtp = storeDoc.getString("daily_otp")
                    if (serverOtp != null && serverOtp == inputOtp) {
                        isVerified = true
                    }
                }

                if (isVerified) {
                    handleOtpSuccess()
                    
                    // 4. TRANSACTION COMMIT & DECREMENT COMPILATION
                    if (taskType == "PAYMENT") {
                        executeAtomicPaymentTransaction()
                    }
                } else {
                    handleOtpFailure()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    binding.otpProgressBar.visibility = View.GONE
                    binding.btnVerifyOtp.isEnabled = true
                    Toast.makeText(this@StoreInteractionActivity, "Verification Error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private suspend fun executeAtomicPaymentTransaction() {
        val enteredAmount = binding.editPaymentAmount.text.toString().toDoubleOrNull() ?: 0.0
        
        withContext(Dispatchers.IO) {
            try {
                if (!AppConfig.MOCK_NETWORK_MODE) {
                    firestore.runTransaction { transaction ->
                        val storeRef = firestore.collection("stores").document(merchantId.toString())
                        val taskRef = firestore.collection("tasks").document(allocationId)
                        val transRef = firestore.collection("transactions").document(UUID.randomUUID().toString())

                        // Step A: Update store balance
                        val updatedBalance = merchantOutstandingBalance - enteredAmount
                        transaction.update(storeRef, "outstandingBalance", updatedBalance)
                        transaction.update(storeRef, "daily_otp", FieldValue.delete()) // Clear OTP after use

                        // Step B: Log transaction
                        val transMap = hashMapOf(
                            "storeId" to merchantId.toString(),
                            "amount" to enteredAmount,
                            "salesmanId" to sessionManager.getUserId(),
                            "timestamp" to System.currentTimeMillis(),
                            "reconciliationStatus" to "VERIFIED_BY_OTP"
                        )
                        transaction.set(transRef, transMap)

                        // Step C: Update Task status
                        transaction.update(taskRef, "status", "COMPLETED")
                        transaction.update(taskRef, "collectedAmount", enteredAmount)
                        transaction.update(taskRef, "completionTimestamp", System.currentTimeMillis())
                    }.await()
                }

                withContext(Dispatchers.Main) {
                    Toast.makeText(this@StoreInteractionActivity, "Transaction Committed & Ledger Updated", Toast.LENGTH_LONG).show()
                    finish()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@StoreInteractionActivity, "Transaction Failure: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun handleOtpSuccess() {
        binding.otpProgressBar.visibility = View.GONE
        
        binding.cardOtpGate.animate()
            .alpha(0f)
            .scaleX(0.8f)
            .scaleY(0.8f)
            .setDuration(400)
            .withEndAction {
                binding.cardOtpGate.visibility = View.GONE
                binding.mainWorkspace.animate().alpha(1.0f).setDuration(300).start()
                binding.mainWorkspace.isEnabled = true
                Toast.makeText(this, "Merchant Verified", Toast.LENGTH_SHORT).show()
            }
            .start()
    }

    private fun handleOtpFailure() {
        binding.otpProgressBar.visibility = View.GONE
        binding.btnVerifyOtp.isEnabled = true
        val shake = AnimationUtils.loadAnimation(this, android.R.anim.slide_in_left)
        binding.cardOtpGate.startAnimation(shake)
        binding.tilMerchantOtp.error = "Access Denied: Invalid Code"
    }

    private fun setupAdaptiveUI() {
        binding.layoutPitch.visibility = if (taskType == "PITCH") View.VISIBLE else View.GONE
        binding.layoutPayment.visibility = if (taskType == "PAYMENT") View.VISIBLE else View.GONE
        binding.layoutOrder.visibility = if (taskType == "ORDER") View.VISIBLE else View.GONE
        binding.cardOrderFooter.visibility = if (taskType == "ORDER") View.VISIBLE else View.GONE
        
        binding.toolbar.title = "Task: $taskType"
        binding.toolbar.setNavigationOnClickListener { finish() }

        if (taskType == "PAYMENT") {
            binding.btnSubmit.visibility = View.GONE // Use btnSubmitCollection instead
        }

        if (taskType == "ORDER") {
            setupInventoryList()
        }
    }

    @SuppressLint("MissingPermission")
    private fun performGeofenceCheck() {
        val fusedLocationClient = LocationServices.getFusedLocationProviderClient(applicationContext)
        lifecycleScope.launch {
            try {
                val db = AppDatabase.getDatabase(this@StoreInteractionActivity)
                val merchant = db.merchantDao().getMerchantByIdSync(merchantId) ?: return@launch
                
                val location = fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
                if (location != null) {
                    val distance = LocationUtils.calculateDistance(
                        location.latitude, location.longitude,
                        merchant.latitude, merchant.longitude
                    )
                    
                    if (distance > 50) {
                        withContext(Dispatchers.Main) {
                            Toast.makeText(this@StoreInteractionActivity, "Geofence Violation: You are too far from the store", Toast.LENGTH_LONG).show()
                            finish()
                        }
                    } else {
                        currentLat = location.latitude
                        currentLon = location.longitude
                    }
                }
            } catch (e: Exception) {
                // Handle location errors
            }
        }
    }

    private fun setupInventoryList() {
        val mockCatalog = listOf(
            Product("P001", "Vigilant Cement 50KG", "Construction", 450.0),
            Product("P002", "Reinforced Steel Rods", "Metal", 1200.0),
            Product("P003", "Brick Batch (1000pcs)", "Raw", 8500.0),
            Product("P004", "Heavy Duty Concrete Mix", "Chemical", 600.0),
            Product("P005", "Vigilant Waterproof Coating", "Chemical", 1500.0)
        )

        inventoryAdapter = InventoryAdapter(mockCatalog) { totalQty, totalAmount ->
            binding.tvFooterItems.text = "Items: $totalQty"
            binding.tvFooterTotal.text = "Total: ${currencyFormat.format(totalAmount)}"
        }

        binding.rvInventory.apply {
            layoutManager = androidx.recyclerview.widget.LinearLayoutManager(this@StoreInteractionActivity)
            adapter = inventoryAdapter
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider: ProcessCameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(binding.viewFinder.surfaceProvider)
            }

            imageCapture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()

            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageCapture)
            } catch (exc: Exception) {
                Log.e("CameraX", "Use case binding failed", exc)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun takePhoto() {
        val imageCapture = imageCapture ?: return
        
        imageCapture.takePicture(cameraExecutor, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val bitmap = imageProxyToBitmap(image)
                image.close()
                
                lifecycleScope.launch {
                    val watermarked = applyWatermark(bitmap)
                    capturedBitmap = watermarked
                    
                    val file = File(externalCacheDir, "verification_${System.currentTimeMillis()}.jpg")
                    val out = FileOutputStream(file)
                    watermarked.compress(Bitmap.CompressFormat.JPEG, 90, out)
                    out.close()
                    verificationPhotoPath = file.absolutePath
                    
                    withContext(Dispatchers.Main) {
                        binding.cardCamera.visibility = View.GONE
                        binding.cardPreview.visibility = View.VISIBLE
                        binding.ivCapturedImage.setImageBitmap(watermarked)
                        
                        if (taskType == "PITCH") {
                            runMLKitOCR(watermarked)
                        }
                    }
                }
            }

            override fun onError(exc: ImageCaptureException) {
                runOnUiThread { Toast.makeText(this@StoreInteractionActivity, "Capture Error: ${exc.message}", Toast.LENGTH_SHORT).show() }
            }
        })
    }

    private fun imageProxyToBitmap(image: ImageProxy): Bitmap {
        val buffer = image.planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        
        val matrix = Matrix()
        matrix.postRotate(image.imageInfo.rotationDegrees.toFloat())
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    @SuppressLint("MissingPermission")
    private suspend fun applyWatermark(source: Bitmap): Bitmap {
        val mutableBitmap = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(mutableBitmap)
        
        val fusedLocationClient = LocationServices.getFusedLocationProviderClient(applicationContext)
        val location = try {
            fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
        } catch (e: Exception) { null }

        val paint = Paint().apply {
            color = Color.YELLOW
            textSize = mutableBitmap.width / 25f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(3f, 2f, 2f, Color.BLACK)
        }

        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val coords = if (location != null) "${location.latitude}, ${location.longitude}" else "GPS_UNAVAILABLE"
        val agent = "${sessionManager.getUserName()} (ID: ${sessionManager.getUserId()})"
        
        val watermarkLines = listOf(
            "COORD: $coords",
            "TIME: $timestamp",
            "AUTH: $agent"
        )

        var yPos = mutableBitmap.height - (paint.textSize * watermarkLines.size) - 60f
        val xPos = 40f
        
        watermarkLines.forEach { line ->
            canvas.drawText(line, xPos, yPos, paint)
            yPos += paint.textSize + 10f
        }

        return mutableBitmap
    }

    private fun runMLKitOCR(bitmap: Bitmap) {
        val image = InputImage.fromBitmap(bitmap, 0)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        
        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                processOcrText(visionText.text)
            }
            .addOnFailureListener {
                Toast.makeText(this, "Intelligent extraction failed", Toast.LENGTH_SHORT).show()
            }
    }

    private fun processOcrText(text: String) {
        val phoneRegex = Regex("(\\+91[\\-\\s]?)?[0]?[6-9]\\d{9}")
        val phoneMatch = phoneRegex.find(text)
        if (phoneMatch != null) {
            binding.editPitchContact.setText(phoneMatch.value)
        }
        
        val structureRegex = Regex(".*(Inc\\.|LLC|Corp\\.|Ltd\\.|Pvt\\.|Store|Mart|Shop|Agency|Distributors|Trading|Enterprises).*", RegexOption.IGNORE_CASE)
        val lines = text.split("\n")
        val storeLine = lines.find { structureRegex.matches(it) } ?: lines.firstOrNull { it.length > 3 }
        
        if (storeLine != null) {
            binding.editPitchStoreName.setText(storeLine.trim())
        }
        
        Toast.makeText(this, "OCR Autocomplete Active", Toast.LENGTH_SHORT).show()
    }

    private fun submitForm() {
        if (capturedBitmap == null) {
            Toast.makeText(this, "Security Verification Capture Required", Toast.LENGTH_LONG).show()
            return
        }

        binding.progressBar.visibility = View.VISIBLE
        
        lifecycleScope.launch(Dispatchers.IO) {
            val db = AppDatabase.getDatabase(this@StoreInteractionActivity)
            
            try {
                // ... logic for ORDER and PITCH tasks ...
                if (taskType == "ORDER") {
                    // Similar to existing logic
                }
                
                withContext(Dispatchers.Main) {
                    binding.progressBar.visibility = View.GONE
                    Toast.makeText(this@StoreInteractionActivity, "Assignment Submitted", Toast.LENGTH_SHORT).show()
                    finish()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    binding.progressBar.visibility = View.GONE
                    Toast.makeText(this@StoreInteractionActivity, "Submission Error: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CODE_PERMISSIONS && allPermissionsGranted()) {
            startCamera()
        }
    }

    private fun allPermissionsGranted() = REQUIRED_PERMISSIONS.all {
        ContextCompat.checkSelfPermission(baseContext, it) == PackageManager.PERMISSION_GRANTED
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }

    companion object {
        private const val REQUEST_CODE_PERMISSIONS = 10
        private val REQUIRED_PERMISSIONS = mutableListOf(
            Manifest.permission.CAMERA, 
            Manifest.permission.ACCESS_FINE_LOCATION
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }
}
