package com.fieldforce.vigilantforce.ui.admin

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.fieldforce.vigilantforce.R
import com.fieldforce.vigilantforce.databinding.FragmentAdminStoresBinding
import com.fieldforce.vigilantforce.databinding.ItemStoreDirectoryBinding
import com.fieldforce.vigilantforce.utils.BulkMerchantImporter
import com.fieldforce.vigilantforce.utils.UserSessionManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

/**
 * Admin screen for managing the merchant core directory.
 * Includes support for mass Excel imports with "LOCAL_ADMIN" filtering.
 */
class AdminStoresFragment : Fragment() {

    private var _binding: FragmentAdminStoresBinding? = null
    private val binding get() = _binding!!

    private lateinit var storeAdapter: StoreAdapter
    private var allStores = listOf<StoreUIModel>()
    private var currentFilter = FilterState.ALL
    private lateinit var sessionManager: UserSessionManager
    private val firestore = FirebaseFirestore.getInstance()

    enum class FilterState { ALL, FROZEN, LEADS }

    data class StoreUIModel(
        val id: String,
        val name: String,
        val ownerName: String,
        val balance: Double,
        val latitude: Double,
        val longitude: Double,
        val isFrozen: Boolean
    )

    private val excelPickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            result.data!!.data?.let { uri -> 
                executeMassImport(uri) 
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAdminStoresBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sessionManager = UserSessionManager(requireContext())

        setupRecyclerView()
        setupFilters()
        setupSearch()
        loadData()

        binding.fabBulkImport.setOnClickListener {
            openExcelFilePicker()
        }
    }

    private fun openExcelFilePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        }
        excelPickerLauncher.launch(intent)
    }

    private fun executeMassImport(fileUri: Uri) {
        binding.importProgressBar.visibility = View.VISIBLE
        binding.fabBulkImport.isEnabled = false

        lifecycleScope.launch {
            BulkMerchantImporter.executeMassImport(
                contentResolver = requireContext().contentResolver,
                fileUri = fileUri,
                onProgress = { processed ->
                    Log.d("VigilantForce_Debug", "Import Progress: $processed records")
                },
                onComplete = { count ->
                    binding.importProgressBar.visibility = View.GONE
                    binding.fabBulkImport.isEnabled = true
                    
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Mass Import Complete!")
                        .setMessage("$count stores have been successfully parsed and saved as 'LOCAL_ADMIN' records.")
                        .setPositiveButton("OK", null)
                        .show()
                },
                onError = { error ->
                    binding.importProgressBar.visibility = View.GONE
                    binding.fabBulkImport.isEnabled = true
                    Toast.makeText(context, "Mass Import Error: $error", Toast.LENGTH_LONG).show()
                }
            )
        }
    }

    private fun setupRecyclerView() {
        storeAdapter = StoreAdapter()
        binding.recyclerViewStores.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = storeAdapter
        }
    }

    private fun setupFilters() {
        binding.chipGroupFilters.setOnCheckedStateChangeListener { _, checkedIds ->
            currentFilter = when {
                checkedIds.contains(R.id.chipFrozen) -> FilterState.FROZEN
                checkedIds.contains(R.id.chipLeads) -> FilterState.LEADS
                else -> FilterState.ALL
            }
            applyFilters()
        }
    }

    private fun setupSearch() {
        binding.editSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                applyFilters()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun loadData() {
        Log.d("VigilantForce_Debug", "AdminStores: Fetching stores with 'LOCAL_ADMIN' master key.")

        // ALIGN STORE VISIBILITY FILTERING: Using the unified master key
        firestore.collection("stores")
            .whereEqualTo("companyId", "LOCAL_ADMIN")
            .addSnapshotListener { snapshot, e ->
                if (_binding == null) return@addSnapshotListener

                if (e != null) {
                    Log.e("VigilantForce_Debug", "Firestore Fetch Error: ${e.message}")
                    return@addSnapshotListener
                }

                if (snapshot != null) {
                    Log.d("VigilantForce_Debug", "AdminStores: Total 'LOCAL_ADMIN' documents: ${snapshot.size()}")

                    allStores = snapshot.documents.map { doc ->
                        val name = doc.getString("name") 
                            ?: doc.getString("store_name") 
                            ?: "Unnamed Store (${doc.id})"
                        
                        val owner = doc.getString("ownerName") ?: "Unknown Owner"
                        val lat = doc.getDouble("latitude") ?: 0.0
                        val lon = doc.getDouble("longitude") ?: 0.0
                        val status = doc.getString("onboarding_status") ?: ""
                        
                        StoreUIModel(
                            id = doc.id,
                            name = name,
                            ownerName = owner,
                            balance = doc.getDouble("outstandingBalance") ?: 0.0,
                            latitude = lat,
                            longitude = lon,
                            isFrozen = status == "VERIFIED"
                        )
                    }
                    applyFilters()
                }
            }
    }

    private fun applyFilters() {
        val query = binding.editSearch.text.toString().lowercase(Locale.getDefault())
        val filteredList = allStores.filter { store ->
            val matchesQuery = store.name.lowercase(Locale.getDefault()).contains(query) ||
                    store.ownerName.lowercase(Locale.getDefault()).contains(query)
            
            val matchesFilter = when (currentFilter) {
                FilterState.ALL -> true
                FilterState.FROZEN -> store.isFrozen
                FilterState.LEADS -> !store.isFrozen
            }
            
            matchesQuery && matchesFilter
        }
        storeAdapter.submitList(filteredList)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    inner class StoreAdapter : ListAdapter<StoreUIModel, StoreAdapter.StoreViewHolder>(StoreDiffCallback()) {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StoreViewHolder {
            val binding = ItemStoreDirectoryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return StoreViewHolder(binding)
        }

        override fun onBindViewHolder(holder: StoreViewHolder, position: Int) {
            holder.bind(getItem(position))
        }

        inner class StoreViewHolder(private val binding: ItemStoreDirectoryBinding) : RecyclerView.ViewHolder(binding.root) {
            fun bind(item: StoreUIModel) {
                binding.tvStoreName.text = item.name
                
                if (item.isFrozen) {
                    binding.badgeStatus.text = "VERIFIED"
                    binding.badgeStatus.setChipBackgroundColorResource(android.R.color.holo_green_light)
                    binding.badgeStatus.setTextColor(ContextCompat.getColor(itemView.context, android.R.color.white))
                    
                    binding.tvOwnerName.visibility = View.VISIBLE
                    binding.tvOwnerName.text = "Owner: ${item.ownerName}"
                    
                    binding.tvBalance.visibility = View.VISIBLE
                    val currencyFormat = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
                    binding.tvBalance.text = "Balance: ${currencyFormat.format(item.balance)}"

                    binding.tvCoordinates.visibility = View.VISIBLE
                    binding.tvCoordinates.text = String.format(Locale.getDefault(), "Target: %.4f° N, %.4f° E", item.latitude, item.longitude)
                } else {
                    binding.badgeStatus.text = "PROSPECT"
                    binding.badgeStatus.setChipStrokeColorResource(android.R.color.holo_orange_light)
                    binding.badgeStatus.setChipStrokeWidth(2f)
                    binding.badgeStatus.setTextColor(ContextCompat.getColor(itemView.context, android.R.color.black))
                    
                    binding.tvOwnerName.visibility = View.GONE
                    binding.tvBalance.visibility = View.GONE
                    
                    binding.tvCoordinates.visibility = View.VISIBLE
                    binding.tvCoordinates.text = String.format(Locale.getDefault(), "Target: %.4f° N, %.4f° E", item.latitude, item.longitude)
                }
            }
        }
    }

    class StoreDiffCallback : DiffUtil.ItemCallback<StoreUIModel>() {
        override fun areItemsTheSame(oldItem: StoreUIModel, newItem: StoreUIModel): Boolean = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: StoreUIModel, newItem: StoreUIModel): Boolean = oldItem == newItem
    }
}
