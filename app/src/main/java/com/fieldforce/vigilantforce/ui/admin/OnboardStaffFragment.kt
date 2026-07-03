package com.fieldforce.vigilantforce.ui.admin

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.fieldforce.vigilantforce.data.model.User
import com.fieldforce.vigilantforce.databinding.FragmentOnboardStaffBinding
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class OnboardStaffFragment : Fragment() {

    private var _binding: FragmentOnboardStaffBinding? = null
    private val binding get() = _binding!!

    private lateinit var auth: FirebaseAuth
    private val db = FirebaseFirestore.getInstance()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentOnboardStaffBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRoleSpinner()
        setupAuth()

        binding.btnRegister.setOnClickListener {
            registerEmployee()
        }
    }

    private fun setupRoleSpinner() {
        val roles = arrayOf("SALESMAN", "SUPERVISOR", "LOGISTICS")
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, roles)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        binding.spinnerRole.adapter = adapter
    }

    private fun setupAuth() {
        // To prevent logging out the current Admin, we use a secondary FirebaseApp instance
        val options = FirebaseOptions.Builder()
            .setApiKey("AIzaSyD9QqwWKdgF_q7BLIyffQJjBhGOGOCazhU")
            .setApplicationId("1:771986207251:android:72471393696385992685e6")
            .setProjectId("vigilantforce-e9312")
            .build()

        val secondaryApp = try {
            FirebaseApp.getInstance("SecondaryOnboarding")
        } catch (e: Exception) {
            FirebaseApp.initializeApp(requireContext(), options, "SecondaryOnboarding")
        }
        auth = FirebaseAuth.getInstance(secondaryApp)
    }

    private fun registerEmployee() {
        val name = binding.etName.text.toString().trim()
        val email = binding.etEmail.text.toString().trim()
        val password = binding.etPassword.text.toString().trim()
        val role = binding.spinnerRole.selectedItem.toString()

        if (name.isEmpty() || email.isEmpty() || password.isEmpty()) {
            Toast.makeText(context, "Please fill all fields", Toast.LENGTH_SHORT).show()
            return
        }

        binding.progressBar.visibility = View.VISIBLE
        binding.btnRegister.isEnabled = false

        auth.createUserWithEmailAndPassword(email, password)
            .addOnSuccessListener { result ->
                if (_binding == null) return@addOnSuccessListener
                val uid = result.user?.uid ?: ""
                saveUserToFirestore(uid, name, email, role)
            }
            .addOnFailureListener { e ->
                if (_binding == null) return@addOnFailureListener
                binding.progressBar.visibility = View.GONE
                binding.btnRegister.isEnabled = true
                Toast.makeText(context, "Auth Error: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun saveUserToFirestore(uid: String, name: String, email: String, role: String) {
        // UNIFIED FIRESTORE KEY SCHEMA
        val userMap = hashMapOf(
            "name" to name,
            "email" to email,
            "userRole" to role,
            "companyId" to "ADMIN_TENANT_ID", // Fallback or retrieve from session
            "isActive" to true
        )
        
        db.collection("users").document(uid)
            .set(userMap)
            .addOnSuccessListener {
                if (_binding == null) return@addOnSuccessListener
                binding.progressBar.visibility = View.GONE
                binding.btnRegister.isEnabled = true
                Toast.makeText(context, "Employee Registered Successfully", Toast.LENGTH_SHORT).show()
                clearFields()
                auth.signOut() // Sign out from the secondary app instance
            }
            .addOnFailureListener { e ->
                if (_binding == null) return@addOnFailureListener
                binding.progressBar.visibility = View.GONE
                binding.btnRegister.isEnabled = true
                Toast.makeText(context, "Firestore Error: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun clearFields() {
        binding.etName.text?.clear()
        binding.etEmail.text?.clear()
        binding.etPassword.text?.clear()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
