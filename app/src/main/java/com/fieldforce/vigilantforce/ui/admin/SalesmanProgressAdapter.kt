package com.fieldforce.vigilantforce.ui.admin

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.fieldforce.vigilantforce.databinding.ItemSalesmanProgressBinding
import java.text.NumberFormat
import java.util.Locale

data class SalesmanProgress(
    val salesmanId: String,
    val salesmanName: String,
    val visitedCount: Int,
    val totalCount: Int,
    val unverifiedCash: Double = 0.0
) {
    val progress: Int
        get() = if (totalCount > 0) (visitedCount * 100) / totalCount else 0
}

class SalesmanProgressAdapter : ListAdapter<SalesmanProgress, SalesmanProgressAdapter.ViewHolder>(DiffCallback) {

    class ViewHolder(val binding: ItemSalesmanProgressBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemSalesmanProgressBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = getItem(position)
        val currencyFormat = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
        
        holder.binding.apply {
            tvSalesmanName.text = item.salesmanName
            tvProgressPercent.text = "${item.progress}%"
            progressIndicator.progress = item.progress
            tvProgressCount.text = "${item.visitedCount} / ${item.totalCount} Stores Checked In"
            tvUnverifiedCash.text = "Unverified Cash: ${currencyFormat.format(item.unverifiedCash)}"
        }
    }

    object DiffCallback : DiffUtil.ItemCallback<SalesmanProgress>() {
        override fun areItemsTheSame(oldItem: SalesmanProgress, newItem: SalesmanProgress): Boolean =
            oldItem.salesmanId == newItem.salesmanId

        override fun areContentsTheSame(oldItem: SalesmanProgress, newItem: SalesmanProgress): Boolean =
            oldItem == newItem
    }
}
