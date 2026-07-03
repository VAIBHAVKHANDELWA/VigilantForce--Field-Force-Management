package com.fieldforce.vigilantforce.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.fieldforce.vigilantforce.data.local.dao.MerchantDao
import com.fieldforce.vigilantforce.data.local.dao.VisitDao
import com.fieldforce.vigilantforce.data.local.dao.TransactionDao
import com.fieldforce.vigilantforce.data.local.dao.UserDao
import com.fieldforce.vigilantforce.data.local.dao.AllocationDao
import com.fieldforce.vigilantforce.data.local.entities.MerchantEntity
import com.fieldforce.vigilantforce.data.local.entities.VisitEntity
import com.fieldforce.vigilantforce.data.local.entities.TransactionEntity
import com.fieldforce.vigilantforce.data.local.entities.UserEntity
import com.fieldforce.vigilantforce.data.local.entities.AllocationEntity

/**
 * Main database class for the VigilantForce application.
 */
@Database(
    entities = [
        MerchantEntity::class,
        VisitEntity::class,
        TransactionEntity::class,
        UserEntity::class,
        AllocationEntity::class
    ],
    version = 8,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun merchantDao(): MerchantDao
    abstract fun visitDao(): VisitDao
    abstract fun transactionDao(): TransactionDao
    abstract fun userDao(): UserDao
    abstract fun allocationDao(): AllocationDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * Returns the singleton instance of the database.
         */
        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "vigilant_force_db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
