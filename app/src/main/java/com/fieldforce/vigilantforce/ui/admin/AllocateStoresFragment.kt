package com.fieldforce.vigilantforce.ui.admin

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.fieldforce.vigilantforce.R
import com.fieldforce.vigilantforce.data.model.Task
import com.fieldforce.vigilantforce.data.model.User
import com.fieldforce.vigilantforce.databinding.FragmentAllocateStoresBinding
import com.fieldforce.vigilantforce.utils.UserSessionManager
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

/**
 * Fragment for assigning stores to salesmen.
 * Refactored to utilize the standardized '/tasks' collection and schema.
 */
class AllocateStoresFragment : Fragment() {

    private var _binding: FragmentAllocateStoresBinding? = null
    private val binding get() = _binding!!

    private val firestore = FirebaseFirestore.getInstance()
    private lateinit var storeAdapter: StoreChecklistAdapter
    private lateinit var sessionManager: UserSessionManager
    private val salesmenList = mutableListOf<User>()
    
    private var storesListener: ListenerRegistration? = null
    private var selectedDate: String = ""
    private var currentTaskType = "PAYMENT"

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAllocateStoresBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sessionManager = UserSessionManager(requireContext())

        setupRecyclerView()
        setupDatePicker()
        setupTaskToggle()
        fetchSalesmen()
        loadStoreData()

        binding.btnAssign.setOnClickListener {
            assignRoute()
        }
    }

    private fun setupRecyclerView() {
        storeAdapter = StoreChecklistAdapter()
        binding.rvStores.adapter = storeAdapter
    }

    private fun setupTaskToggle() {
        binding.toggleTaskGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                currentTaskType = when (checkedId) {
                    R.id.btnCollectPayment -> "PAYMENT"
                    R.id.btnCollectOrder -> "ORDER"
                    R.id.btnOnboardPitch -> "PITCH"
                    else -> "PAYMENT"
                }
                storeAdapter.clearSelections()
                loadStoreData()
            }
        }
        binding.toggleTaskGroup.check(R.id.btnCollectPayment)
    }

    private fun setupDatePicker() {
        val datePicker = MaterialDatePicker.Builder.datePicker()
            .setTitleText("Select Allocation Date")
            .setSelection(MaterialDatePicker.todayInUtcMilliseconds())
            .build()

        binding.btnDatePicker.setOnClickListener {
            datePicker.show(parentFragmentManager, "DATE_PICKER")
        }

        datePicker.addOnPositiveButtonClickListener { selection ->
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            selectedDate = sdf.format(Date(selection))
            binding.tvSelectedDate.text = "Date: $selectedDate"
        }
    }

    private fun fetchSalesmen() {
        val companyId = sessionManager.getCompanyId() ?: return
        firestore.collection("users")
            .whereEqualTo("userRole", "SALESMAN")
            .whereEqualTo("companyId", companyId)
            .get()
            .addOnSuccessListener { result ->
                if (_binding == null) return@addOnSuccessListener
                salesmenList.clear()
                val names = mutableListOf<String>()
                for (doc in result) {
                    try {
                        val user = doc.toObject(User::class.java).copy(uid = doc.id)
                        salesmenList.add(user)
                        val name = doc.getString("name") ?: user.name
                        names.add(name)
                    } catch (e: Exception) {
                        Log.e("VigilantForce_Debug", "Error parsing salesman: ${e.message}")
                    }
                }
                val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, names)
                binding.actvSalesman.setAdapter(adapter)
            }
    }

    private fun loadStoreData() {
        Log.d("VigilantForce_Debug", "AllocateStores: Loading data with 'LOCAL_ADMIN' master key.")
        
        binding.progressBar.visibility = View.VISIBLE
        storesListener?.remove()

        // ALIGN STORE VISIBILITY FILTERING: Using the "LOCAL_ADMIN" system stamp
        storesListener = firestore.collection("stores")
            .whereEqualTo("companyId", "LOCAL_ADMIN")
            .addSnapshotListener { snapshot, error ->
                if (_binding == null) return@addSnapshotListener
                
                if (error != null) {
                    Log.e("VigilantForce_Debug", "Firestore query failed: ${error.message}")
                    binding.progressBar.visibility = View.GONE
                    return@addSnapshotListener
                }
                
                if (snapshot != null) {
                    val parsedStores = mutableListOf<StoreChecklistAdapter.StoreSelectionModel>()
                    
                    for (document in snapshot.documents) {
                        val parsedStoreName = document.getString("name") 
                            ?: document.getString("store_name") 
                            ?: "Unnamed Store (${document.id})"
                        
                        val status = document.getString("onboarding_status") ?: ""
                        
                        val shouldInclude = if (currentTaskType == "PITCH") {
                            status != "VERIFIED"
                        } else {
                            status == "VERIFIED"
                        }

                        if (shouldInclude) {
                            parsedStores.add(
                                StoreChecklistAdapter.StoreSelectionModel(
                                    id = document.id,
                                    name = parsedStoreName,
                                    ownerName = document.getString("ownerName") ?: "",
                                    balance = document.getDouble("outstandingBalance") ?: 0.0
                                )
                            )
                        }
                    }
                    updateStoreListUI(parsedStores)
                }
            }
    }

    private fun updateStoreListUI(stores: List<StoreChecklistAdapter.StoreSelectionModel>) {
        binding.progressBar.visibility = View.GONE
        
        if (stores.isEmpty()) {
            binding.tvEmptyState.visibility = View.VISIBLE
            binding.rvStores.visibility = View.GONE
        } else {
            binding.tvEmptyState.visibility = View.GONE
            binding.rvStores.visibility = View.VISIBLE
        }
        
        storeAdapter.updateData(stores, currentTaskType == "PAYMENT")
    }

    private fun assignRoute() {
        val companyId = sessionManager.getCompanyId() ?: return
        val salesmanName = binding.actvSalesman.text.toString()
        val salesman = salesmenList.find { it.name == salesmanName }
        val selectedMerchants = storeAdapter.getSelectedMerchants()

        if (salesman == null) {
            Toast.makeText(context, "Please select a valid salesman", Toast.LENGTH_SHORT).show()
            return
        }
        if (selectedDate.isEmpty()) {
            Toast.makeText(context, "Please select a date", Toast.LENGTH_SHORT).show()
            return
        }
        if (selectedMerchants.isEmpty()) {
            Toast.makeText(context, "Please select at least one store", Toast.LENGTH_SHORT).show()
            return
        }

        binding.progressBar.visibility = View.VISIBLE
        
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val batch = firestore.batch()
                selectedMerchants.forEach { store ->
                    val taskRef = firestore.collection("tasks").document()
                    
                    val task = Task(
                        taskId = taskRef.id,
                        salesmanEmail = salesman.email,
                        storeId = store.id,
                        storeName = store.name,
                        taskType = currentTaskType,
                        allocationDate = selectedDate,
                        status = "PENDING",
                        companyId = companyId
                    )
                    batch.set(taskRef, task)
                }

                batch.commit().await()
                
                withContext(Dispatchers.Main) {
                    binding.progressBar.visibility = View.GONE
                    Toast.makeText(context, "Route Assigned successfully for $currentTaskType", Toast.LENGTH_SHORT).show()
                    storeAdapter.clearSelections()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    binding.progressBar.visibility = View.GONE
                    Log.e("VigilantForce_Debug", "Batch Commit Failure: ${e.message}")
                    Toast.makeText(context, "Failed to assign route: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        storesListener?.remove()
        _binding = null
    }
}
