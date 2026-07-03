package com.fieldforce.vigilantforce.ui.salesman

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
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
import com.fieldforce.vigilantforce.AppConfig
import com.fieldforce.vigilantforce.R
import com.fieldforce.vigilantforce.data.local.AppDatabase
import com.fieldforce.vigilantforce.data.local.entities.MerchantEntity
import com.fieldforce.vigilantforce.data.model.Task
import com.fieldforce.vigilantforce.databinding.FragmentSalesmanDashboardBinding
import com.fieldforce.vigilantforce.databinding.ItemSalesmanTaskBinding
import com.fieldforce.vigilantforce.utils.LocationUtils
import com.fieldforce.vigilantforce.utils.UserSessionManager
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

/**
 * Fragment responsible for displaying the Salesman's tasks.
 * Upgraded with temporal filtering (TODAY, UPCOMING, COMPLETED).
 */
class SalesmanDashboardFragment : Fragment() {

    private var _binding: FragmentSalesmanDashboardBinding? = null
    private val binding get() = _binding!!

    private lateinit var sessionManager: UserSessionManager
    private lateinit var taskAdapter: TaskAdapter
    private var taskListenerRegistration: ListenerRegistration? = null
    private lateinit var fusedLocationClient: FusedLocationProviderClient

    private var allTasks = listOf<TaskUIModel>()
    private var currentTypeFilter = "ALL"
    private var currentTemporalFilter = "TODAY"

    data class TaskUIModel(
        val task: Task,
        val merchant: MerchantEntity?,
        var distance: Double = -1.0
    )

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            updateDistances()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSalesmanDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        sessionManager = UserSessionManager(requireContext())
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(requireActivity())
        
        setupUI()
        startSyncPipeline()
        checkLocationPermissions()
    }

    private fun setupUI() {
        binding.tvGreeting.text = "Hello, ${sessionManager.getUserName()}!"
        val sdf = SimpleDateFormat("EEEE, MMMM dd, yyyy", Locale.getDefault())
        binding.tvDate.text = sdf.format(Date())

        taskAdapter = TaskAdapter { task -> handleTaskClick(task) }
        binding.rvTaskChecklist.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = taskAdapter
        }

        // Temporal Filters (TODAY, UPCOMING, COMPLETED)
        binding.chipGroupTimeFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            currentTemporalFilter = when {
                checkedIds.contains(R.id.chipToday) -> "TODAY"
                checkedIds.contains(R.id.chipUpcoming) -> "UPCOMING"
                checkedIds.contains(R.id.chipCompleted) -> "COMPLETED"
                else -> "TODAY"
            }
            startSyncPipeline()
        }

        // Task Type Filters (PAYMENT, ORDER, etc.)
        binding.chipGroupFilters.setOnCheckedStateChangeListener { _, checkedIds ->
            currentTypeFilter = when {
                checkedIds.contains(R.id.chipPayments) -> "PAYMENT"
                checkedIds.contains(R.id.chipOrders) -> "ORDER"
                checkedIds.contains(R.id.chipPitches) -> "PITCH"
                else -> "ALL"
            }
            applyFiltersAndRender()
        }
    }

    private fun startSyncPipeline() {
        if (AppConfig.MOCK_NETWORK_MODE) {
            startLocalTaskSync()
        } else {
            startRealTimeTaskStreaming()
        }
    }

    /**
     * UPGRADED: LIVE SNAPSHOT SOCKET PIPELINE WITH TEMPORAL FILTERING
     */
    private fun startRealTimeTaskStreaming() {
        taskListenerRegistration?.remove()
        
        val email = sessionManager.getUserEmail() ?: ""
        if (email.isEmpty()) return

        val db = FirebaseFirestore.getInstance()
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        
        binding.progressBar.visibility = View.VISIBLE

        var query: Query = db.collection("tasks").whereEqualTo("salesmanEmail", email)

        when (currentTemporalFilter) {
            "TODAY" -> {
                query = query.whereEqualTo("allocationDate", todayStr).whereEqualTo("status", "PENDING")
            }
            "UPCOMING" -> {
                // Note: Firestore requires indexes for range filters on different fields. 
                // We assume indexes are present or simple filtering.
                query = query.whereGreaterThan("allocationDate", todayStr).whereEqualTo("status", "PENDING")
            }
            "COMPLETED" -> {
                query = query.whereEqualTo("status", "COMPLETED")
            }
        }

        taskListenerRegistration = query.addSnapshotListener { snapshot, exception ->
            if (_binding == null) return@addSnapshotListener
            binding.progressBar.visibility = View.GONE

            if (exception != null) {
                Log.e("VigilantForce_Sync", "Live task stream broken: ${exception.message}")
                return@addSnapshotListener
            }

            if (snapshot != null) {
                viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        val updatedTaskList = mutableListOf<TaskUIModel>()
                        val database = AppDatabase.getDatabase(requireContext())
                        
                        for (document in snapshot.documents) {
                            val task = document.toObject(Task::class.java)
                            if (task != null) {
                                task.taskId = document.id
                                
                                // Cross-reference with local merchant DB for geofencing
                                val merchant = withContext(Dispatchers.IO) {
                                    database.merchantDao().getMerchantByIdSync(task.storeId.toLongOrNull() ?: -1)
                                }
                                updatedTaskList.add(TaskUIModel(task, merchant))
                            }
                        }
                        
                        allTasks = updatedTaskList
                        applyFiltersAndRender()
                        updateDistances()

                    } catch (e: Exception) {
                        Log.e("VigilantForce_Sync", "Processing error: ${e.message}")
                    }
                }
            }
        }
    }

    private fun startLocalTaskSync() {
        // Fallback for Sandbox Mode
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val database = AppDatabase.getDatabase(requireContext())
        
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                // In sandbox, we just fetch all and filter in memory for simplicity
                val allLocalAllocations = withContext(Dispatchers.IO) {
                    database.allocationDao().getAllocationsCount() // Just to trigger DB check
                    // We'll use a simplified fetch for now as the Dao doesn't have complex temporal filters yet
                    database.allocationDao().getAllocationsForDate(todayStr, sessionManager.getCompanyId() ?: "")
                }
                
                // Convert to UI Models (Simplified for sandbox)
                allTasks = allLocalAllocations.map { entity ->
                    val task = Task(
                        taskId = entity.allocationId,
                        storeId = entity.storeId,
                        storeName = entity.storeName,
                        taskType = entity.taskType,
                        allocationDate = entity.dateString,
                        status = entity.status
                    )
                    TaskUIModel(task, null)
                }
                applyFiltersAndRender()
            } catch (e: Exception) {
                Log.e("VigilantForce_Sync", "Local sync failed: ${e.message}")
            }
        }
    }

    private fun applyFiltersAndRender() {
        val filteredList = if (currentTypeFilter == "ALL") {
            allTasks
        } else {
            allTasks.filter { it.task.taskType == currentTypeFilter }
        }
        
        taskAdapter.submitList(filteredList)

        if (filteredList.isEmpty()) {
            binding.tvNoTasksAlert.visibility = View.VISIBLE
            binding.tvNoTasksAlert.text = "No $currentTemporalFilter tasks found."
            binding.rvTaskChecklist.visibility = View.GONE
        } else {
            binding.tvNoTasksAlert.visibility = View.GONE
            binding.rvTaskChecklist.visibility = View.VISIBLE
        }
    }

    private fun checkLocationPermissions() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        } else {
            updateDistances()
        }
    }

    @SuppressLint("MissingPermission")
    private fun updateDistances() {
        if (currentTemporalFilter == "COMPLETED") return // No need to track distance for completed tasks

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val location = fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
                if (location != null) {
                    allTasks.forEach { model ->
                        model.merchant?.let { m ->
                            model.distance = LocationUtils.calculateDistance(
                                location.latitude, location.longitude,
                                m.latitude, m.longitude
                            )
                        }
                    }
                    taskAdapter.notifyDataSetChanged()
                }
            } catch (e: Exception) {
                Log.e("VigilantForce_Loc", "Distance update failed: ${e.message}")
            }
        }
    }

    private fun handleTaskClick(model: TaskUIModel) {
        if (model.task.status == "COMPLETED") {
            Toast.makeText(requireContext(), "Reviewing Completed Task", Toast.LENGTH_SHORT).show()
            // Optionally open summary
            return
        }
        
        if (currentTemporalFilter == "UPCOMING") {
            Toast.makeText(requireContext(), "Task not active until ${model.task.allocationDate}", Toast.LENGTH_SHORT).show()
            return
        }

        // Geofence check
        if (model.distance > 50 || model.distance < 0) {
            Toast.makeText(requireContext(), "Geofence Blocked: Move within 50m of the store.", Toast.LENGTH_LONG).show()
            return
        }

        val intent = Intent(requireContext(), StoreInteractionActivity::class.java).apply {
            putExtra("ALLOCATION_ID", model.task.taskId)
            putExtra("STORE_NAME", model.task.storeName)
            putExtra("TASK_TYPE", model.task.taskType)
            putExtra("MERCHANT_ID", model.task.storeId.toLongOrNull() ?: -1L)
        }
        startActivity(intent)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        taskListenerRegistration?.remove()
        _binding = null
    }

    inner class TaskAdapter(private val onClick: (TaskUIModel) -> Unit) : ListAdapter<TaskUIModel, TaskAdapter.ViewHolder>(TaskDiffCallback()) {

        inner class ViewHolder(private val binding: ItemSalesmanTaskBinding) : RecyclerView.ViewHolder(binding.root) {
            fun bind(item: TaskUIModel) {
                binding.tvStoreName.text = item.task.storeName
                binding.tvTaskType.text = "TYPE: ${item.task.taskType} | DATE: ${item.task.allocationDate}"
                
                if (item.task.status == "COMPLETED") {
                    binding.tvGeofenceStatus.text = "Work Submitted Successfully"
                    binding.tvGeofenceStatus.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.holo_green_dark))
                    binding.tvStatusBadge.text = "COMPLETED"
                    binding.tvStatusBadge.setBackgroundColor(ContextCompat.getColor(requireContext(), android.R.color.holo_green_dark))
                    binding.cardTask.alpha = 0.7f
                } else {
                    val distText = if (item.distance < 0) "Calculating distance..." else String.format("Distance: %.0fm", item.distance)
                    binding.tvGeofenceStatus.text = distText
                    binding.tvGeofenceStatus.setTextColor(if (item.distance in 0.0..50.0) 
                        ContextCompat.getColor(requireContext(), android.R.color.holo_green_dark) 
                        else ContextCompat.getColor(requireContext(), android.R.color.holo_red_dark))
                    
                    binding.tvStatusBadge.text = "PENDING"
                    binding.tvStatusBadge.setBackgroundColor(ContextCompat.getColor(requireContext(), android.R.color.holo_orange_dark))
                    binding.cardTask.alpha = 1.0f
                }

                binding.cardTask.setOnClickListener { onClick(item) }
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            return ViewHolder(ItemSalesmanTaskBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.bind(getItem(position))
        }
    }

    class TaskDiffCallback : DiffUtil.ItemCallback<TaskUIModel>() {
        override fun areItemsTheSame(oldItem: TaskUIModel, newItem: TaskUIModel) = oldItem.task.taskId == newItem.task.taskId
        override fun areContentsTheSame(oldItem: TaskUIModel, newItem: TaskUIModel) = oldItem == newItem
    }
}
