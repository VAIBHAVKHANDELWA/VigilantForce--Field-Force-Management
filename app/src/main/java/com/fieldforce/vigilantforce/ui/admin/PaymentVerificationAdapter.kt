package com.fieldforce.vigilantforce.ui.admin

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.fieldforce.vigilantforce.data.model.Transaction
import com.fieldforce.vigilantforce.databinding.ItemPaymentVerificationBinding
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

class PaymentVerificationAdapter(
    private val onConfirm: (Transaction) -> Unit,
    private val onFlag: (Transaction) -> Unit
) : ListAdapter<Transaction, PaymentVerificationAdapter.ViewHolder>(DiffCallback) {

    private val currencyFormatter = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
    private val dateFormatter = SimpleDateFormat("MMMM dd, yyyy • hh:mm a", Locale.getDefault())

    class ViewHolder(val binding: ItemPaymentVerificationBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemPaymentVerificationBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = getItem(position)
        
        holder.binding.apply {
            tvStoreName.text = item.storeName
            tvAmount.text = currencyFormatter.format(item.amount)
            tvSalesmanInfo.text = "Collected by: ${item.salesmanName}"
            tvTimestamp.text = dateFormatter.format(Date(item.timestamp))

            btnConfirm.setOnClickListener { onConfirm(item) }
            btnFlag.setOnClickListener { onFlag(item) }
            
            // Items awaiting audit display a subtle warning outline if PENDING
            if (item.reconciliationStatus == "PENDING_VERIFICATION") {
                cardTransaction.strokeWidth = 2
                cardTransaction.setStrokeColor(android.content.res.ColorStateList.valueOf(
                    android.graphics.Color.parseColor("#FFC107") // Material Amber
                ))
            } else {
                cardTransaction.strokeWidth = 0
            }
        }
    }

    object DiffCallback : DiffUtil.ItemCallback<Transaction>() {
        override fun areItemsTheSame(oldItem: Transaction, newItem: Transaction): Boolean =
            oldItem.transactionId == newItem.transactionId

        override fun areContentsTheSame(oldItem: Transaction, newItem: Transaction): Boolean =
            oldItem == newItem
    }
}
