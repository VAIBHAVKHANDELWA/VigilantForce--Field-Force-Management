package com.fieldforce.vigilantforce.ui.admin

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.fieldforce.vigilantforce.databinding.FragmentAdminReportsBinding
import com.fieldforce.vigilantforce.AppConfig
import com.fieldforce.vigilantforce.data.local.AppDatabase
import com.fieldforce.vigilantforce.utils.UserSessionManager
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

class AdminReportsFragment : Fragment() {

    private var _binding: FragmentAdminReportsBinding? = null
    private val binding get() = _binding!!

    private val db = FirebaseFirestore.getInstance()
    private val currencyFormatter = NumberFormat.getCurrencyInstance(Locale.Builder().setLanguage("en").setRegion("IN").build())
    private lateinit var sessionManager: UserSessionManager

    // SAF File Creation Launcher
    private val createExcelLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val fileUri = result.data!!.data
            if (fileUri != null) {
                compileFirestoreDataToExcel(fileUri)
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAdminReportsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sessionManager = UserSessionManager(requireContext())

        fetchMetrics()

        binding.btnRefresh.setOnClickListener {
            fetchMetrics()
        }

        binding.btnExportExcel.setOnClickListener {
            triggerExcelExport()
        }
    }

    private fun triggerExcelExport() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            putExtra(Intent.EXTRA_TITLE, "VigilantForce_Merchants_${System.currentTimeMillis()}.xlsx")
        }
        createExcelLauncher.launch(intent)
    }

    private fun compileFirestoreDataToExcel(fileUri: Uri) {
        binding.progressBar.visibility = View.VISIBLE
        binding.btnExportExcel.isEnabled = false

        lifecycleScope.launch(Dispatchers.IO) {
            val companyId = sessionManager.getCompanyId() ?: ""
            try {
                // 1. Fetch Merchant Collection from Firestore
                val snapshot = db.collection("stores")
                    .whereEqualTo("companyId", companyId)
                    .get()
                    .await()

                // 2. Build Spreadsheet Workbook via Apache POI
                val workbook = XSSFWorkbook()
                val sheet = workbook.createSheet("Verified Merchants")

                // Create Header Row
                val headerRow = sheet.createRow(0)
                val headers = listOf("Store Name", "Owner Name", "Phone Number", "Latitude", "Longitude", "Onboarding Status")
                for (i in headers.indices) {
                    headerRow.createCell(i).setCellValue(headers[i])
                }

                // 3. Robust Data Parsing & Cell population
                var rowIndex = 1
                for (doc in snapshot.documents) {
                    val row = sheet.createRow(rowIndex++)
                    
                    // Robust Key Fallbacks for schema shifts
                    val storeName = doc.getString("name") ?: doc.getString("shopName") ?: doc.getString("store_name") ?: "N/A"
                    val ownerName = doc.getString("ownerName") ?: doc.getString("owner_name") ?: "N/A"
                    val phoneNumber = doc.getString("phone") ?: doc.getString("ownerPhone") ?: doc.getString("contact_phone") ?: "N/A"
                    val lat = doc.getDouble("latitude") ?: 0.0
                    val lng = doc.getDouble("longitude") ?: 0.0
                    val status = doc.getString("onboarding_status") ?: doc.getString("status") ?: "VERIFIED"

                    row.createCell(0).setCellValue(storeName)
                    row.createCell(1).setCellValue(ownerName)
                    row.createCell(2).setCellValue(phoneNumber)
                    row.createCell(3).setCellValue(lat)
                    row.createCell(4).setCellValue(lng)
                    row.createCell(5).setCellValue(status)
                }

                // 4. Stream Safe Write via ContentResolver
                requireContext().contentResolver.openOutputStream(fileUri).use { outputStream ->
                    if (outputStream != null) {
                        workbook.write(outputStream)
                    }
                }
                workbook.close()

                withContext(Dispatchers.Main) {
                    binding.progressBar.visibility = View.GONE
                    binding.btnExportExcel.isEnabled = true
                    Toast.makeText(requireContext(), "Excel Spreadsheet Generated Successfully!", Toast.LENGTH_LONG).show()
                    openGeneratedFile(fileUri)
                }

            } catch (e: Exception) {
                Log.e("ExportExcel", "Failed to generate spreadsheet: ${e.message}")
                withContext(Dispatchers.Main) {
                    binding.progressBar.visibility = View.GONE
                    binding.btnExportExcel.isEnabled = true
                    Toast.makeText(requireContext(), "Export Failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun openGeneratedFile(uri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Log.e("ExportExcel", "Open error: ${e.message}")
            Toast.makeText(requireContext(), "No app found to open Excel files.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun fetchMetrics() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val companyId = sessionManager.getCompanyId() ?: ""
                val outstanding: Double
                val collections: Double
                val pending: Double

                if (AppConfig.MOCK_NETWORK_MODE) {
                    val db = AppDatabase.getDatabase(requireContext())
                    outstanding = withContext(Dispatchers.IO) {
                        db.merchantDao().getAllMerchants(companyId).sumOf { it.ownerPhone.toDoubleOrNull() ?: 0.0 }
                    }
                    collections = 12500.0
                    pending = 3400.0
                } else {
                    outstanding = calculateTotalOutstanding(companyId)
                    collections = calculateCollectionsToday(companyId)
                    pending = calculatePendingVerification(companyId)
                }

                if (_binding != null) {
                    binding.tvTotalOutstanding.text = currencyFormatter.format(outstanding)
                    binding.tvCollectionsToday.text = currencyFormatter.format(collections)
                    binding.tvPendingVerification.text = currencyFormatter.format(pending)
                }
            } catch (e: Exception) {
                if (_binding != null) {
                    Toast.makeText(context, "Error fetching metrics: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private suspend fun calculateTotalOutstanding(companyId: String): Double {
        val snapshot = db.collection("stores")
            .whereEqualTo("companyId", companyId)
            .get().await()
        return snapshot.documents.sumOf { it.getDouble("outstandingBalance") ?: 0.0 }
    }

    private suspend fun calculateCollectionsToday(companyId: String): Double {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val snapshot = db.collection("transactions")
            .whereEqualTo("companyId", companyId)
            .whereEqualTo("dateString", today)
            .get().await()
        return snapshot.documents.sumOf { it.getDouble("amount") ?: 0.0 }
    }

    private suspend fun calculatePendingVerification(companyId: String): Double {
        val snapshot = db.collection("transactions")
            .whereEqualTo("companyId", companyId)
            .whereEqualTo("status", "PENDING_VERIFICATION")
            .get().await()
        return snapshot.documents.sumOf { it.getDouble("amount") ?: 0.0 }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
