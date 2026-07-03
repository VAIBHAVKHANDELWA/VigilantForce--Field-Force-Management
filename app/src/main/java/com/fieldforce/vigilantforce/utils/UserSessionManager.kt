package com.fieldforce.vigilantforce.utils

import android.content.Context
import android.content.SharedPreferences

/**
 * Manages user session using SharedPreferences.
 */
class UserSessionManager(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREF_NAME = "VigilantForcePrefs"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_PHONE_NUMBER = "phone_number"
        private const val KEY_ROLE = "role"
        private const val KEY_COMPANY_ID = "company_id"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"

        const val ROLE_ADMIN = "ADMIN"
        const val ROLE_SALESMAN = "SALESMAN"
    }

    fun saveSession(userId: String, phoneNumber: String, role: String, name: String = "", companyId: String = "") {
        prefs.edit().apply {
            putString(KEY_USER_ID, userId)
            putString(KEY_USER_NAME, if (name.isEmpty()) phoneNumber else name)
            putString(KEY_PHONE_NUMBER, phoneNumber)
            putString(KEY_ROLE, role)
            putString(KEY_COMPANY_ID, companyId)
            putBoolean(KEY_IS_LOGGED_IN, true)
            apply()
        }
    }

    fun isLoggedIn(): Boolean = prefs.getBoolean(KEY_IS_LOGGED_IN, false)

    fun getUserRole(): String? = prefs.getString(KEY_ROLE, null)

    fun getPhoneNumber(): String? = prefs.getString(KEY_PHONE_NUMBER, null)

    fun getUserEmail(): String? = prefs.getString(KEY_PHONE_NUMBER, null)

    fun getUserId(): String? = prefs.getString(KEY_USER_ID, null)

    fun getUserName(): String? = prefs.getString(KEY_USER_NAME, null)

    fun getCompanyId(): String? = prefs.getString(KEY_COMPANY_ID, null)

    fun logout() {
        prefs.edit().clear().apply()
    }
}
