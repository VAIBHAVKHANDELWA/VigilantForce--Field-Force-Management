package com.fieldforce.vigilantforce.ui.admin

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.fieldforce.vigilantforce.data.model.Transaction
import com.fieldforce.vigilantforce.databinding.FragmentVerifyPaymentsBinding
import com.fieldforce.vigilantforce.utils.UserSessionManager
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class VerifyPaymentsFragment : Fragment() {

    private var _binding: FragmentVerifyPaymentsBinding? = null
    private val binding get() = _binding!!

    private val firestore = FirebaseFirestore.getInstance()
    private lateinit var verificationAdapter: PaymentVerificationAdapter
    private lateinit var sessionManager: UserSessionManager

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentVerifyPaymentsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sessionManager = UserSessionManager(requireContext())
        setupRecyclerView()
        loadPendingTransactions()
    }

    private fun setupRecyclerView() {
        verificationAdapter = PaymentVerificationAdapter(
            onConfirm = { confirmTransaction(it) },
            onFlag = { /* Logic for discrepancy marking */ }
        )
        binding.rvVerifyPayments.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = verificationAdapter
        }
    }

    private fun loadPendingTransactions() {
        val companyId = sessionManager.getCompanyId() ?: return
        binding.progressBar.visibility = View.VISIBLE
        firestore.collection("transactions")
            .whereEqualTo("reconciliationStatus", "PENDING_VERIFICATION")
            .whereEqualTo("companyId", companyId)
            .addSnapshotListener { snapshot, e ->
                if (_binding == null) return@addSnapshotListener
                binding.progressBar.visibility = View.GONE
                
                if (e != null || snapshot == null) {
                    binding.tvEmptyState.visibility = View.VISIBLE
                    return@addSnapshotListener
                }

                val transactions = snapshot.toObjects(Transaction::class.java)
                verificationAdapter.submitList(transactions)
                
                binding.tvEmptyState.visibility = if (transactions.isEmpty()) View.VISIBLE else View.GONE
            }
    }

    private fun confirmTransaction(transaction: Transaction) {
        lifecycleScope.launch {
            try {
                binding.progressBar.visibility = View.VISIBLE
                
                // Atomic transaction block
                firestore.runTransaction { transactionOp ->
                    // 1. Reference the transaction document
                    val transRef = firestore.collection("transactions").document(transaction.transactionId)
                    
                    // 2. Reference the merchant/store document
                    val storeRef = firestore.collection("stores").document(transaction.storeId)
                    val storeSnap = transactionOp.get(storeRef)
                    
                    if (!storeSnap.exists()) throw Exception("Store record not found")
                    
                    // 3. Read current outstanding balance
                    val currentBalance = storeSnap.getDouble("outstandingBalance") ?: 0.0
                    val newBalance = currentBalance - transaction.amount
                    
                    // 4. Perform updates
                    transactionOp.update(transRef, "reconciliationStatus", "VERIFIED_BY_ADMIN")
                    transactionOp.update(storeRef, "outstandingBalance", newBalance)
                    
                    null
                }.await()

                Toast.makeText(requireContext(), "Payment Verified & Ledger Updated", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(requireContext(), "Verification Failed: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                binding.progressBar.visibility = View.GONE
            }
        }
    }

    private fun flagTransaction(transaction: Transaction) {
        // Implementation for flagging discrepancies
        firestore.collection("transactions").document(transaction.transactionId)
            .update("reconciliationStatus", "FLAGGED_DISCREPANCY")
            .addOnSuccessListener {
                Toast.makeText(requireContext(), "Transaction flagged for review", Toast.LENGTH_SHORT).show()
            }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
