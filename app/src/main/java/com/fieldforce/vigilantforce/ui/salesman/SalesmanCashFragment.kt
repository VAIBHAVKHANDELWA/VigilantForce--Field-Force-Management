package com.fieldforce.vigilantforce.ui.salesman

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.fieldforce.vigilantforce.data.local.AppDatabase
import com.fieldforce.vigilantforce.data.local.entities.TransactionEntity
import com.fieldforce.vigilantforce.databinding.FragmentSalesmanCashBinding
import com.fieldforce.vigilantforce.databinding.ItemCashTransactionBinding
import com.fieldforce.vigilantforce.utils.UserSessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.util.*

class SalesmanCashFragment : Fragment() {

    private var _binding: FragmentSalesmanCashBinding? = null
    private val binding get() = _binding!!

    private lateinit var sessionManager: UserSessionManager
    private lateinit var transactionAdapter: CashTransactionAdapter
    private val currencyFormat = NumberFormat.getCurrencyInstance(Locale("en", "IN"))

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSalesmanCashBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sessionManager = UserSessionManager(requireContext())
        
        setupRecyclerView()
        loadCashData()
    }

    private fun setupRecyclerView() {
        transactionAdapter = CashTransactionAdapter()
        binding.rvCashTransactions.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = transactionAdapter
        }
    }

    private fun loadCashData() {
        val userId = sessionManager.getUserId() ?: return
        binding.progressBar.visibility = View.VISIBLE

        lifecycleScope.launch {
            val db = AppDatabase.getDatabase(requireContext())
            
            // Fetching transactions for current salesman
            // NOTE: In a real app, you'd filter by date too.
            db.transactionDao().getAllTransactions().collect { transactions ->
                val filtered = transactions.filter { it.type == "CASH" } // Assuming some filter logic
                
                val totalCollected = filtered.sumOf { it.amount }
                val pending = filtered.filter { it.reconciliationStatus == "PENDING_VERIFICATION" }.sumOf { it.amount }
                val cleared = filtered.filter { it.reconciliationStatus == "CLEARED" }.sumOf { it.amount }

                withContext(Dispatchers.Main) {
                    binding.tvTotalCollectedToday.text = currencyFormat.format(totalCollected)
                    binding.tvPendingVerification.text = currencyFormat.format(pending)
                    binding.tvClearedLedgerBalance.text = currencyFormat.format(cleared)
                    
                    transactionAdapter.setItems(filtered)
                    binding.progressBar.visibility = View.GONE
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    inner class CashTransactionAdapter : RecyclerView.Adapter<CashTransactionAdapter.ViewHolder>() {
        private var items = listOf<TransactionEntity>()

        fun setItems(newItems: List<TransactionEntity>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val b = ItemCashTransactionBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return ViewHolder(b)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            holder.binding.tvAmount.text = currencyFormat.format(item.amount)
            holder.binding.tvSyncStatus.text = item.syncStatus
            
            // In a real app, you'd fetch the store name from the merchant ID
            holder.binding.tvStoreName.text = "Store #${item.merchantId}"
        }

        override fun getItemCount() = items.size

        inner class ViewHolder(val binding: ItemCashTransactionBinding) : RecyclerView.ViewHolder(binding.root)
    }
}
