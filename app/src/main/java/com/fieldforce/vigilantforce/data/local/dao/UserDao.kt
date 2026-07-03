package com.fieldforce.vigilantforce.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.fieldforce.vigilantforce.data.local.entities.UserEntity

@Dao
interface UserDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUser(user: UserEntity)

    @Query("SELECT * FROM users WHERE phone_number = :phoneNumber")
    suspend fun getUserByPhone(phoneNumber: String): UserEntity?

    @Query("SELECT * FROM users")
    suspend fun getAllUsers(): List<UserEntity>

    @Query("SELECT * FROM users WHERE role = :role AND company_id = :companyId")
    suspend fun getUsersByRoleAndCompany(role: String, companyId: String): List<UserEntity>

    @Query("DELETE FROM users WHERE user_id = :id")
    suspend fun deleteUserById(id: Long)
}
