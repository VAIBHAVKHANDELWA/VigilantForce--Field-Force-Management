package com.fieldforce.vigilantforce.ui.admin

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.fieldforce.vigilantforce.AppConfig
import com.fieldforce.vigilantforce.data.local.AppDatabase
import com.fieldforce.vigilantforce.data.local.entities.UserEntity
import com.fieldforce.vigilantforce.databinding.DialogAddSalesmanBinding
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.fieldforce.vigilantforce.databinding.FragmentManageStaffBinding
import com.fieldforce.vigilantforce.databinding.ItemSalesmanCrewBinding
import com.fieldforce.vigilantforce.utils.UserSessionManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class ManageStaffFragment : Fragment() {

    private var _binding: FragmentManageStaffBinding? = null
    private val binding get() = _binding!!

    private lateinit var sessionManager: UserSessionManager
    private lateinit var staffAdapter: StaffAdapter
    private val firestore = FirebaseFirestore.getInstance()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentManageStaffBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sessionManager = UserSessionManager(requireContext())

        setupRecyclerView()
        loadStaffData()

        binding.fabAddStaff.setOnClickListener {
            showAddStaffDialog()
        }
    }

    private fun setupRecyclerView() {
        staffAdapter = StaffAdapter { doc ->
            confirmRevokeAccess(doc)
        }
        binding.rvStaff.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = staffAdapter
        }
    }

    private fun loadStaffData() {
        val companyId = sessionManager.getCompanyId() ?: return
        binding.progressBar.visibility = View.VISIBLE

        // FIX SALESFORCE STAFF TAB RECYCLERVIEW ADAPTER: Listening to Firestore /users
        firestore.collection("users")
            .whereEqualTo("companyId", companyId)
            .whereEqualTo("userRole", UserSessionManager.ROLE_SALESMAN)
            .addSnapshotListener { snapshot, e ->
                if (_binding == null) return@addSnapshotListener
                binding.progressBar.visibility = View.GONE
                
                if (e != null) {
                    Log.e("ManageStaff", "Firestore Sync Error: ${e.message}")
                    binding.tvEmptyState.visibility = View.VISIBLE
                    return@addSnapshotListener
                }

                if (snapshot == null || snapshot.isEmpty) {
                    staffAdapter.setList(emptyList())
                    binding.tvEmptyState.visibility = View.VISIBLE
                } else {
                    staffAdapter.setList(snapshot.documents)
                    binding.tvEmptyState.visibility = View.GONE
                }
            }
    }

    private fun showAddStaffDialog() {
        val dialog = BottomSheetDialog(requireContext())
        val dialogBinding = DialogAddSalesmanBinding.inflate(layoutInflater)
        dialog.setContentView(dialogBinding.root)

        dialogBinding.btnOnboard.setOnClickListener {
            val name = dialogBinding.etName.text.toString().trim()
            val gmail = dialogBinding.etGmail.text.toString().trim()
            val contact = dialogBinding.etContact.text.toString().trim()

            if (name.isNotEmpty() && gmail.isNotEmpty() && contact.isNotEmpty()) {
                onboardSalesman(name, gmail, contact, dialog)
            } else {
                Toast.makeText(context, "Please fill all fields", Toast.LENGTH_SHORT).show()
            }
        }
        dialog.show()
    }

    private fun onboardSalesman(name: String, email: String, contact: String, dialog: BottomSheetDialog) {
        val companyId = sessionManager.getCompanyId() ?: ""
        binding.progressBar.visibility = View.VISIBLE

        val generatedPassword = name.lowercase().replace("\\s".toRegex(), "")

        if (generatedPassword.length < 6) {
            binding.progressBar.visibility = View.GONE
            Toast.makeText(context, "Name must result in at least 6 characters for password safety", Toast.LENGTH_LONG).show()
            return
        }

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val options = FirebaseApp.getInstance().options
                val secondaryAppName = "SecondaryRegisterApp_${System.currentTimeMillis()}"
                val secondaryApp = FirebaseApp.initializeApp(requireContext(), options, secondaryAppName)
                val secondaryAuth = FirebaseAuth.getInstance(secondaryApp)

                val authResult = secondaryAuth.createUserWithEmailAndPassword(email, generatedPassword).await()
                val newSalesmanUid = authResult.user?.uid ?: throw Exception("Auth Node Creation Failed")

                // UNIFIED FIRESTORE KEY SCHEMA: Using "userRole" and standard keys
                val userMap = hashMapOf(
                    "name" to name,
                    "email" to email,
                    "userRole" to UserSessionManager.ROLE_SALESMAN,
                    "companyId" to companyId,
                    "isActive" to true
                )

                if (!AppConfig.MOCK_NETWORK_MODE) {
                    firestore.collection("users").document(newSalesmanUid).set(userMap).await()
                }

                // Local Cache Write for session safety
                val db = AppDatabase.getDatabase(requireContext())
                db.userDao().insertUser(
                    UserEntity(
                        phoneNumber = email,
                        role = UserSessionManager.ROLE_SALESMAN,
                        companyId = companyId
                    )
                )

                secondaryApp.delete()

                withContext(Dispatchers.Main) {
                    binding.progressBar.visibility = View.GONE
                    dialog.dismiss()
                    Toast.makeText(context, "Salesman $name Onboarded! Default Password: $generatedPassword", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    binding.progressBar.visibility = View.GONE
                    Toast.makeText(context, "Onboarding Error: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun confirmRevokeAccess(doc: DocumentSnapshot) {
        val name = doc.getString("name") ?: "this agent"
        AlertDialog.Builder(requireContext())
            .setTitle("Revoke Access")
            .setMessage("Are you sure you want to permanently revoke access for $name?")
            .setPositiveButton("Revoke") { _, _ ->
                revokeAccess(doc)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun revokeAccess(doc: DocumentSnapshot) {
        binding.progressBar.visibility = View.VISIBLE
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                if (!AppConfig.MOCK_NETWORK_MODE) {
                    doc.reference.update("isActive", false).await()
                }

                // Local Wipe by finding matching email
                val email = doc.getString("email") ?: ""
                val db = AppDatabase.getDatabase(requireContext())
                val localUser = db.userDao().getUserByPhone(email)
                if (localUser != null) {
                    db.userDao().deleteUserById(localUser.id)
                }

                withContext(Dispatchers.Main) {
                    binding.progressBar.visibility = View.GONE
                    Toast.makeText(context, "Access Revoked", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    binding.progressBar.visibility = View.GONE
                    Toast.makeText(context, "Action Failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    inner class StaffAdapter(private val onRevoke: (DocumentSnapshot) -> Unit) : RecyclerView.Adapter<StaffAdapter.ViewHolder>() {
        private var items = listOf<DocumentSnapshot>()

        fun setList(list: List<DocumentSnapshot>) {
            items = list
            notifyDataSetChanged()
        }

        inner class ViewHolder(val binding: ItemSalesmanCrewBinding) : RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val b = ItemSalesmanCrewBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return ViewHolder(b)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val doc = items[position]
            
            // FIX SALESFORCE STAFF TAB RECYCLERVIEW ADAPTER: Read exact keys "name" and "email"
            try {
                holder.binding.tvSalesmanName.text = doc.getString("name") ?: "Unknown Agent"
                holder.binding.tvSalesmanEmail.text = doc.getString("email") ?: "No Email"
                holder.binding.tvSalesmanId.text = "Company ID: ${doc.getString("companyId") ?: "N/A"}"
                
                holder.binding.btnRevoke.setOnClickListener { onRevoke(doc) }
            } catch (e: Exception) {
                holder.binding.tvSalesmanName.text = "Mapping Error"
            }
        }

        override fun getItemCount(): Int = items.size
    }
}
