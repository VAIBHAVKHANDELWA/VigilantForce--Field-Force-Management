package com.fieldforce.vigilantforce.ui.admin

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.fieldforce.vigilantforce.data.model.Allocation
import com.fieldforce.vigilantforce.data.model.Transaction
import com.fieldforce.vigilantforce.databinding.FragmentAdminDashboardBinding
import com.fieldforce.vigilantforce.utils.UserSessionManager
import com.google.firebase.firestore.FirebaseFirestore
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

class AdminDashboardFragment : Fragment() {

    private var _binding: FragmentAdminDashboardBinding? = null
    private val binding get() = _binding!!

    private val firestore = FirebaseFirestore.getInstance()
    private lateinit var progressAdapter: SalesmanProgressAdapter
    private lateinit var sessionManager: UserSessionManager
    
    private val todayDate: String
        get() = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentAdminDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sessionManager = UserSessionManager(requireContext())
        setupRecyclerView()
        startDashboardListeners()
    }

    private fun setupRecyclerView() {
        progressAdapter = SalesmanProgressAdapter()
        binding.rvSalesmanProgress.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = progressAdapter
        }
    }

    private fun startDashboardListeners() {
        val companyId = sessionManager.getCompanyId() ?: return
        try {
            firestore.collection("allocations")
                .whereEqualTo("dateString", todayDate)
                .whereEqualTo("companyId", companyId)
                .addSnapshotListener { allocationSnapshot, e ->
                    if (e != null) {
                        showError("Data Link Failure: ${e.message}")
                        return@addSnapshotListener
                    }
                    if (allocationSnapshot == null) return@addSnapshotListener
                    
                    val allocations = allocationSnapshot.toObjects(Allocation::class.java)
                    
                    firestore.collection("transactions")
                        .whereEqualTo("reconciliationStatus", "PENDING_VERIFICATION")
                        .whereEqualTo("companyId", companyId)
                        .addSnapshotListener { transactionSnapshot, te ->
                            if (te != null) {
                                showError("Transaction Feed Error: ${te.message}")
                                return@addSnapshotListener
                            }
                            if (transactionSnapshot == null) return@addSnapshotListener
                            
                            val transactions = transactionSnapshot.toObjects(Transaction::class.java)
                            
                            // Hide Shimmer and show data
                            if (_binding != null) {
                                binding.shimmerLayout.root.visibility = View.GONE
                                binding.rvSalesmanProgress.visibility = View.VISIBLE
                                calculateAndDisplayMetrics(allocations, transactions)
                            }
                        }
                }
        } catch (e: Exception) {
            showError("Dashboard Error: ${e.message}")
        }
    }

    private fun calculateAndDisplayMetrics(allocations: List<Allocation>, transactions: List<Transaction>) {
        try {
            if (_binding == null) return

            val progressMap = mutableMapOf<String, SalesmanProgress>()
            
            allocations.forEach { alloc ->
                val current = progressMap[alloc.salesmanId] ?: SalesmanProgress(
                    salesmanId = alloc.salesmanId,
                    salesmanName = alloc.salesmanName,
                    visitedCount = 0,
                    totalCount = 0,
                    unverifiedCash = 0.0
                )
                
                val updated = current.copy(
                    totalCount = current.totalCount + 1,
                    visitedCount = if (alloc.status == "COMPLETED") current.visitedCount + 1 else current.visitedCount
                )
                progressMap[alloc.salesmanId] = updated
            }

            transactions.forEach { trans ->
                val current = progressMap[trans.salesmanId]
                if (current != null) {
                    progressMap[trans.salesmanId] = current.copy(
                        unverifiedCash = current.unverifiedCash + trans.amount
                    )
                }
            }

            val progressList = progressMap.values.toList().sortedByDescending { it.progress }
            progressAdapter.submitList(progressList)

            val totalUnverified = transactions.sumOf { it.amount }
            val currencyFormat = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
            binding.tvTotalCollection.text = currencyFormat.format(totalUnverified)

            val activeAgents = progressList.count { it.visitedCount > 0 }
            binding.tvActiveAgents.text = "$activeAgents / ${progressList.size}"

            val totalTasks = allocations.size
            val completedTasks = allocations.count { it.status == "COMPLETED" }
            val overallProgress = if (totalTasks > 0) (completedTasks * 100) / totalTasks else 0
            binding.tvTotalProgress.text = "$overallProgress%"
        } catch (e: Exception) {
            showError("Data Mapping Error: ${e.message}")
        }
    }

    private fun showError(message: String) {
        if (_binding == null) return
        com.google.android.material.snackbar.Snackbar.make(binding.root, message, com.google.android.material.snackbar.Snackbar.LENGTH_LONG)
            .setAction("Retry") { startDashboardListeners() }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
