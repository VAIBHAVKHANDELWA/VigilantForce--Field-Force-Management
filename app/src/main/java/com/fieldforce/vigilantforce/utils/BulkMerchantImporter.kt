package com.fieldforce.vigilantforce.utils

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.lang.Exception

/**
 * Utility engine for mass importing merchant records from Excel into Firestore.
 * Updated to reflect the removal of the 'companyId' column and apply "LOCAL_ADMIN" hardening.
 */
object BulkMerchantImporter {

    suspend fun executeMassImport(
        contentResolver: ContentResolver,
        fileUri: Uri,
        onProgress: (Int) -> Unit,
        onComplete: (Int) -> Unit,
        onError: (String) -> Unit
    ) {
        withContext(Dispatchers.IO) {
            var recordsProcessed = 0
            try {
                val inputStream = contentResolver.openInputStream(fileUri)
                val workbook = XSSFWorkbook(inputStream)
                val sheet = workbook.getSheetAt(0)

                val db = FirebaseFirestore.getInstance()
                var writeBatch = db.batch()

                // REFACTORED EXCEL SHEET MAP: Column indices shifted left due to removal of companyId column
                for (rowIndex in 1..sheet.lastRowNum) {
                    val row = sheet.getRow(rowIndex) ?: continue

                    // Column A (0): 'store_id'
                    val rawStoreId = row.getCell(0)?.toString()?.trim() ?: ""
                    
                    // Column B (1): 'store_name'
                    val storeName = try {
                        row.getCell(1)?.stringCellValue?.trim()
                    } catch (e: Exception) {
                        row.getCell(1)?.toString()?.trim()
                    } ?: continue

                    if (storeName.isEmpty()) continue

                    // Column C (2): 'owner_name'
                    val ownerName = try {
                        row.getCell(2)?.stringCellValue?.trim()
                    } catch (e: Exception) {
                        row.getCell(2)?.toString()?.trim()
                    } ?: "N/A"

                    // Column D (3): 'contact_number'
                    val contactNumber = row.getCell(3)?.toString()?.trim() ?: ""
                    
                    // Column E (4): 'business_address'
                    val businessAddress = try {
                        row.getCell(4)?.stringCellValue?.trim()
                    } catch (e: Exception) {
                        row.getCell(4)?.toString()?.trim()
                    } ?: ""

                    // Column F (5): 'outstanding_balance'
                    val outstandingBalance = try {
                        row.getCell(5)?.numericCellValue ?: 0.0
                    } catch (e: Exception) {
                        row.getCell(5)?.toString()?.toDoubleOrNull() ?: 0.0
                    }

                    // Column G (6): 'latitude'
                    val latVal = try {
                        row.getCell(6)?.numericCellValue ?: 0.0
                    } catch (e: Exception) {
                        row.getCell(6)?.toString()?.toDoubleOrNull() ?: 0.0
                    }

                    // Column H (7): 'longitude'
                    val lngVal = try {
                        row.getCell(7)?.numericCellValue ?: 0.0
                    } catch (e: Exception) {
                        row.getCell(7)?.toString()?.toDoubleOrNull() ?: 0.0
                    }

                    // Column I (8): 'daily_otp'
                    val dailyOtp = row.getCell(8)?.toString()?.trim() ?: ""
                    
                    // Column J (9): 'onboarding_status'
                    val onboardingStatus = try {
                        row.getCell(9)?.stringCellValue?.trim()
                    } catch (e: Exception) {
                        row.getCell(9)?.toString()?.trim()
                    } ?: "VERIFIED"

                    // UPDATED PARSING & AUTOMATIC STAMPING LIFE-CYCLE
                    val storeDocumentRef = db.collection("stores").document()
                    val merchantMap = hashMapOf(
                        "storeId" to rawStoreId,
                        "companyId" to "LOCAL_ADMIN", // AUTOMATIC LOCAL SYSTEM HARDENING STAMP
                        "name" to storeName,
                        "ownerName" to ownerName,
                        "phone" to contactNumber,
                        "address" to businessAddress,
                        "outstandingBalance" to outstandingBalance,
                        "latitude" to latVal,
                        "longitude" to lngVal,
                        "daily_otp" to dailyOtp,
                        "onboarding_status" to onboardingStatus
                    )

                    writeBatch.set(storeDocumentRef, merchantMap)
                    recordsProcessed++

                    if (recordsProcessed % 500 == 0) {
                        writeBatch.commit().await()
                        writeBatch = db.batch()
                        withContext(Dispatchers.Main) { onProgress(recordsProcessed) }
                    }
                }

                if (recordsProcessed % 500 != 0) {
                    writeBatch.commit().await()
                }

                workbook.close()
                inputStream?.close()

                withContext(Dispatchers.Main) {
                    onComplete(recordsProcessed)
                }

            } catch (e: Exception) {
                Log.e("BulkMerchantImporter", "Import Failed: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    onError(e.message ?: "Unknown Parsing Error")
                }
            }
        }
    }
}
