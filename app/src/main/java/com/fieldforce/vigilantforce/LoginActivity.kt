package com.fieldforce.vigilantforce

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.fieldforce.vigilantforce.data.local.AppDatabase
import com.fieldforce.vigilantforce.data.local.entities.UserEntity
import com.fieldforce.vigilantforce.databinding.ActivityLoginBinding
import com.fieldforce.vigilantforce.utils.UserSessionManager
import com.fieldforce.vigilantforce.utils.SandboxInitializer
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Entry point for Multi-Tenant Authentication.
 * Routes users to their respective role-based dashboards after identity verification.
 */
class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private lateinit var auth: FirebaseAuth
    private lateinit var firestore: FirebaseFirestore
    private lateinit var sessionManager: UserSessionManager
    private var isLoginMode = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sessionManager = UserSessionManager(this)
        auth = FirebaseAuth.getInstance()
        firestore = FirebaseFirestore.getInstance()

        if (AppConfig.MOCK_NETWORK_MODE) {
            lifecycleScope.launch {
                SandboxInitializer.initializeIfEmpty(this@LoginActivity)
            }
        }

        setupRoleSpinner()
        updateUI()

        binding.tvToggleMode.setOnClickListener {
            isLoginMode = !isLoginMode
            updateUI()
        }

        binding.btnAction.setOnClickListener {
            handleAuth()
        }
    }

    private fun setupRoleSpinner() {
        val roles = arrayOf(UserSessionManager.ROLE_ADMIN, UserSessionManager.ROLE_SALESMAN)
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, roles)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        binding.spinnerRole.adapter = adapter
    }

    private fun updateUI() {
        if (isLoginMode) {
            binding.tvTitle.text = "Login"
            binding.layoutName.visibility = View.GONE
            binding.layoutRole.visibility = View.GONE
            binding.btnAction.text = "Login"
            binding.tvToggleMode.text = "Don't have an account? Sign Up"
        } else {
            binding.tvTitle.text = "Sign Up"
            binding.layoutName.visibility = View.VISIBLE
            binding.layoutRole.visibility = View.VISIBLE
            binding.btnAction.text = "Sign Up"
            binding.tvToggleMode.text = "Already have an account? Login"
        }
    }

    private fun handleAuth() {
        val email = binding.editEmail.text.toString().trim()
        val password = binding.editPassword.text.toString().trim()
        val name = binding.editName.text.toString().trim()
        val role = binding.spinnerRole.selectedItem.toString()

        if (AppConfig.MOCK_NETWORK_MODE) {
            val sandboxRole = if (email.contains("admin", ignoreCase = true)) {
                UserSessionManager.ROLE_ADMIN
            } else {
                UserSessionManager.ROLE_SALESMAN
            }
            
            Toast.makeText(this, "Standalone Sandbox Mode: Locally Authenticated", Toast.LENGTH_SHORT).show()
            lifecycleScope.launch(Dispatchers.Main) {
                finalizeSessionAndNavigate("sandbox_uid_${System.currentTimeMillis()}", email, sandboxRole, "Sandbox User", "sandbox_company")
            }
            return
        }

        if (!validateInput(email, password, name)) return

        setLoadingState(true)

        lifecycleScope.launch {
            try {
                if (isLoginMode) {
                    // 1. STANDARD FIREBASE AUTHENTICATION
                    val result = auth.signInWithEmailAndPassword(email, password).await()
                    val user = result.user ?: throw Exception("Authentication Identity Missing")
                    
                    // 2. UNIFIED DUAL-ROLE QUERY BY UID (Bypassing "Email not found" bugs)
                    val document = firestore.collection("users").document(user.uid).get().await()
                    
                    if (document != null && document.exists()) {
                        val serverRole = document.getString("userRole") ?: UserSessionManager.ROLE_SALESMAN
                        val serverName = document.getString("name") ?: email.substringBefore("@")
                        val companyId = document.getString("companyId") ?: ""
                        
                        finalizeSessionAndNavigate(user.uid, email, serverRole, serverName, companyId)
                    } else {
                        throw Exception("Profile metadata record not found in directory database.")
                    }
                } else {
                    // LIVE PRODUCTION REGISTRATION (ADMINS)
                    val result = auth.createUserWithEmailAndPassword(email, password).await()
                    val userId = result.user?.uid ?: throw Exception("Registration Identity Failure")
                    
                    val companyId = "COMP_" + System.currentTimeMillis().toString().takeLast(6)

                    // Standardized Write for Multi-Tenant Directory
                    val userMap = hashMapOf(
                        "name" to name,
                        "email" to email,
                        "userRole" to role,
                        "companyId" to companyId,
                        "isActive" to true
                    )
                    firestore.collection("users").document(userId).set(userMap).await()
                    
                    finalizeSessionAndNavigate(userId, email, role, name, companyId)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    setLoadingState(false)
                    Toast.makeText(this@LoginActivity, "Auth Error: ${e.message}", Toast.LENGTH_LONG).show()
                    if (isLoginMode) auth.signOut()
                }
            }
        }
    }

    private fun setLoadingState(isLoading: Boolean) {
        binding.progressBar.visibility = if (isLoading) View.VISIBLE else View.GONE
        binding.btnAction.isEnabled = !isLoading
        binding.editEmail.isEnabled = !isLoading
        binding.editPassword.isEnabled = !isLoading
        binding.editName.isEnabled = !isLoading
        binding.spinnerRole.isEnabled = !isLoading
        binding.tvToggleMode.isEnabled = !isLoading
    }

    private fun validateInput(email: String, password: String, name: String): Boolean {
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.editEmail.error = "Invalid email format"
            return false
        }
        if (password.length < 6) {
            binding.editPassword.error = "Password must be at least 6 characters"
            return false
        }
        if (!isLoginMode && name.isEmpty()) {
            binding.editName.error = "Name is required"
            return false
        }
        return true
    }

    private suspend fun finalizeSessionAndNavigate(userId: String, email: String, role: String, name: String, companyId: String) {
        val database = AppDatabase.getDatabase(this)
        withContext(Dispatchers.IO) {
            var user = database.userDao().getUserByPhone(email)
            if (user == null) {
                user = UserEntity(phoneNumber = email, role = role, companyId = companyId)
                database.userDao().insertUser(user)
            } else if (user.role != role || user.companyId != companyId) {
                database.userDao().insertUser(user.copy(role = role, companyId = companyId))
            }
        }

        // Cache the verified session variables globally
        sessionManager.saveSession(userId, email, role, name, companyId)

        // FORCE MAIN THREAD EXECUTION SCOPE FOR TRANSITION
        withContext(Dispatchers.Main) {
            setLoadingState(false)
            
            // Verify activity state before executing transition
            if (!isFinishing && !isDestroyed) {
                // Routing to MainActivity which handles role-based UI internally
                val intent = Intent(this@LoginActivity, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                }
                startActivity(intent)
                finish()
            }
        }
    }
}
