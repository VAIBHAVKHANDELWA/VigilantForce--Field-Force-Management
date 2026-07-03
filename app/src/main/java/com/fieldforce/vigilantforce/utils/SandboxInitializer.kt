package com.fieldforce.vigilantforce.utils

import android.content.Context
import com.fieldforce.vigilantforce.data.local.AppDatabase
import com.fieldforce.vigilantforce.data.local.entities.AllocationEntity
import com.fieldforce.vigilantforce.data.local.entities.MerchantEntity
import com.fieldforce.vigilantforce.data.local.entities.UserEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

object SandboxInitializer {
    private const val SANDBOX_COMPANY = "sandbox_company"

    suspend fun initializeIfEmpty(context: Context) = withContext(Dispatchers.IO) {
        val db = AppDatabase.getDatabase(context)
        
        if (db.userDao().getAllUsers().isEmpty()) {
            populateMockUsers(db)
        }
        
        if (db.merchantDao().getAllMerchants(SANDBOX_COMPANY).isEmpty()) {
            populateMockMerchants(db)
        }
        
        if (db.allocationDao().getAllocationsCount() == 0) {
            populateMockAllocations(db)
        }
    }

    private suspend fun populateMockUsers(db: AppDatabase) {
        val salesmen = listOf(
            UserEntity(phoneNumber = "sales1@test.com", role = UserSessionManager.ROLE_SALESMAN, companyId = SANDBOX_COMPANY),
            UserEntity(phoneNumber = "sales2@test.com", role = UserSessionManager.ROLE_SALESMAN, companyId = SANDBOX_COMPANY),
            UserEntity(phoneNumber = "sales3@test.com", role = UserSessionManager.ROLE_SALESMAN, companyId = SANDBOX_COMPANY),
            UserEntity(phoneNumber = "sales4@test.com", role = UserSessionManager.ROLE_SALESMAN, companyId = SANDBOX_COMPANY),
            UserEntity(phoneNumber = "sales5@test.com", role = UserSessionManager.ROLE_SALESMAN, companyId = SANDBOX_COMPANY),
            UserEntity(phoneNumber = "admin@test.com", role = UserSessionManager.ROLE_ADMIN, companyId = SANDBOX_COMPANY)
        )
        salesmen.forEach { db.userDao().insertUser(it) }
    }

    private suspend fun populateMockMerchants(db: AppDatabase) {
        val merchants = mutableListOf<MerchantEntity>()
        for (i in 1..25) {
            merchants.add(
                MerchantEntity(
                    shopName = "Store #$i",
                    ownerName = "Owner $i",
                    ownerPhone = "98765432$i",
                    latitude = 28.6139 + (i * 0.001),
                    longitude = 77.2090 + (i * 0.001),
                    status = if (i % 3 == 0) "PROSPECT" else "ACTIVE",
                    companyId = SANDBOX_COMPANY,
                    address = "$i Main Street, Industrial Area"
                )
            )
        }
        merchants.forEach { db.merchantDao().insertMerchant(it) }
    }

    private suspend fun populateMockAllocations(db: AppDatabase) {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val allocations = mutableListOf<AllocationEntity>()
        val merchants = db.merchantDao().getAllMerchants(SANDBOX_COMPANY)
        
        for (i in 0 until 10) {
            val merchant = merchants[i % merchants.size]
            allocations.add(
                AllocationEntity(
                    allocationId = "mock_alloc_$i",
                    salesmanId = "sandbox_sales_1",
                    salesmanName = "Mock Salesman 1",
                    storeId = merchant.id.toString(),
                    storeName = merchant.shopName,
                    dateString = today,
                    companyId = SANDBOX_COMPANY,
                    taskType = when (i % 3) {
                        0 -> "PAYMENT"
                        1 -> "ORDER"
                        else -> "PITCH"
                    },
                    status = if (i % 4 == 0) "COMPLETED" else "PENDING"
                )
            )
        }
        db.allocationDao().insertAllocations(allocations)
    }
}
