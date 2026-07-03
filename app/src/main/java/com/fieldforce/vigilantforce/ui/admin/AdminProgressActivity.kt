package com.fieldforce.vigilantforce.ui.admin

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.fieldforce.vigilantforce.AppConfig
import com.fieldforce.vigilantforce.R
import com.fieldforce.vigilantforce.data.model.Task
import com.fieldforce.vigilantforce.databinding.ActivityAdminProgressBinding
import com.fieldforce.vigilantforce.databinding.ItemAdminTaskRowBinding
import com.fieldforce.vigilantforce.utils.UserSessionManager
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import java.text.NumberFormat
import java.util.*

class AdminProgressActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAdminProgressBinding
    private lateinit var adapter: AdminTaskAdapter
    private val db = FirebaseFirestore.getInstance()
    private lateinit var sessionManager: UserSessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAdminProgressBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sessionManager = UserSessionManager(this)
        setupUI()
        
        if (!AppConfig.MOCK_NETWORK_MODE) {
            startTrackingLiveTasks()
        } else {
            loadMockAdminData()
        }
    }

    private fun setupUI() {
        setSupportActionBar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener { finish() }
        
        adapter = AdminTaskAdapter { task -> showTaskDetailsDialog(task) }
        binding.rvAdminTasks.adapter = adapter
    }

    private fun startTrackingLiveTasks() {
        binding.progressBar.visibility = View.VISIBLE
        val companyId = sessionManager.getCompanyId() ?: "LOCAL_ADMIN"

        db.collection("tasks")
            .whereEqualTo("companyId", companyId)
            .orderBy("allocationDate", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, e ->
                binding.progressBar.visibility = View.GONE
                if (e != null || snapshot == null) return@addSnapshotListener

                val tasks = snapshot.toObjects(Task::class.java)
                adapter.submitList(tasks)
            }
    }

    private fun showTaskDetailsDialog(task: Task) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_admin_task_detail, null)
        val tvDetails = dialogView.findViewById<TextView>(R.id.tvDialogDetails)
        val ivPhoto = dialogView.findViewById<ImageView>(R.id.ivTaskPhoto)
        
        val currencyFormat = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
        
        val detailText = """
            Store: ${task.storeName}
            Worker: ${task.salesmanEmail}
            Type: ${task.taskType}
            Status: ${task.status}
            Collected: ${currencyFormat.format(task.collectedAmount)}
            Date: ${task.allocationDate}
        """.trimIndent()
        
        tvDetails.text = detailText
        
        // In a real app, use Glide/Coil to load task.photoUrl
        ivPhoto.setImageResource(android.R.drawable.ic_menu_camera)

        AlertDialog.Builder(this)
            .setTitle("Execution Audit Evidence")
            .setView(dialogView)
            .setPositiveButton("Close", null)
            .show()
    }

    private fun loadMockAdminData() {
        val mockTasks = listOf(
            Task("t1", "sales1@test.com", "s1", "Global Traders", "PAYMENT", "2024-10-14", "COMPLETED", 4500.0),
            Task("t2", "sales2@test.com", "s2", "New Age Elec", "ORDER", "2024-10-14", "PENDING"),
            Task("t3", "sales1@test.com", "s3", "Apex Pharma", "DELIVERY", "2024-10-15", "PENDING")
        )
        adapter.submitList(mockTasks)
    }

    inner class AdminTaskAdapter(private val onClick: (Task) -> Unit) : ListAdapter<Task, AdminTaskAdapter.ViewHolder>(TaskDiffCallback()) {

        inner class ViewHolder(val binding: ItemAdminTaskRowBinding) : RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            return ViewHolder(ItemAdminTaskRowBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val task = getItem(position)
            holder.binding.tvStoreName.text = task.storeName
            holder.binding.tvWorkerEmail.text = task.salesmanEmail
            holder.binding.tvTaskInfo.text = "${task.taskType} | ${task.allocationDate}"
            
            if (task.status == "COMPLETED") {
                holder.binding.tvStatusBadge.text = "COMPLETED"
                holder.binding.tvStatusBadge.setBackgroundColor(ContextCompat.getColor(this@AdminProgressActivity, android.R.color.holo_green_dark))
                holder.binding.tvAmount.visibility = View.VISIBLE
                val currencyFormat = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
                holder.binding.tvAmount.text = currencyFormat.format(task.collectedAmount)
            } else {
                holder.binding.tvStatusBadge.text = "PENDING"
                holder.binding.tvStatusBadge.setBackgroundColor(ContextCompat.getColor(this@AdminProgressActivity, android.R.color.holo_red_dark))
                holder.binding.tvAmount.visibility = View.GONE
            }

            holder.binding.root.setOnClickListener { onClick(task) }
        }
    }

    class TaskDiffCallback : DiffUtil.ItemCallback<Task>() {
        override fun areItemsTheSame(oldItem: Task, newItem: Task) = oldItem.taskId == newItem.taskId
        override fun areContentsTheSame(oldItem: Task, newItem: Task) = oldItem == newItem
    }
}
