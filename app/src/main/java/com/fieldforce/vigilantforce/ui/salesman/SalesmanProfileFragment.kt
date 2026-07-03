package com.fieldforce.vigilantforce.ui.salesman

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.fieldforce.vigilantforce.LoginActivity
import com.fieldforce.vigilantforce.data.local.AppDatabase
import com.fieldforce.vigilantforce.databinding.FragmentSalesmanProfileBinding
import com.fieldforce.vigilantforce.utils.UserSessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

class SalesmanProfileFragment : Fragment() {

    private var _binding: FragmentSalesmanProfileBinding? = null
    private val binding get() = _binding!!

    private lateinit var sessionManager: UserSessionManager
    private val currencyFormat = NumberFormat.getCurrencyInstance(Locale("en", "IN"))

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSalesmanProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sessionManager = UserSessionManager(requireContext())
        
        setupProfileInfo()
        loadPerformanceStats()
        
        binding.btnLogout.setOnClickListener {
            performLogout()
        }
    }

    private fun setupProfileInfo() {
        val name = sessionManager.getUserName() ?: "Sales Agent"
        val email = sessionManager.getPhoneNumber() ?: "" // Email is stored in phone field
        val companyId = sessionManager.getCompanyId() ?: ""
        
        binding.tvFullName.text = name
        binding.tvEmail.text = email
        binding.tvCompanyId.text = "Company ID: $companyId"
        binding.tvProfileInitial.text = name.take(1).uppercase()
    }

    private fun loadPerformanceStats() {
        val userId = sessionManager.getUserId() ?: return
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val companyId = sessionManager.getCompanyId() ?: ""

        lifecycleScope.launch {
            val db = AppDatabase.getDatabase(requireContext())
            
            // 1. Visit Efficiency (Route Progress)
            val allocations = db.allocationDao().getAllocationsForSalesman(userId, today, companyId).first()
            val totalTasks = allocations.size
            val visitedTasks = allocations.count { it.status == "COMPLETED" }
            
            // 2. Financial Volume (Total Value Secured This Month)
            val transactions = db.transactionDao().getAllTransactions().first()
            val monthlyTotal = transactions.sumOf { it.amount } // Simplification: all stored trans

            withContext(Dispatchers.Main) {
                binding.tvRouteProgress.text = "$visitedTasks / $totalTasks Visited"
                binding.progressRoute.max = if (totalTasks > 0) totalTasks else 100
                binding.progressRoute.progress = visitedTasks
                
                binding.tvTotalSecured.text = currencyFormat.format(monthlyTotal)
            }
        }
    }

    private fun performLogout() {
        sessionManager.logout()
        val intent = Intent(requireContext(), LoginActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        requireActivity().finish()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
