package com.fieldforce.vigilantforce.ui.admin

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.fieldforce.vigilantforce.databinding.ItemStoreChecklistBinding
import java.text.NumberFormat
import java.util.Locale

class StoreChecklistAdapter : RecyclerView.Adapter<StoreChecklistAdapter.StoreViewHolder>() {

    data class StoreSelectionModel(
        val id: String,
        val name: String,
        val ownerName: String = "",
        val balance: Double = 0.0,
        var isSelected: Boolean = false
    )

    private val stores = mutableListOf<StoreSelectionModel>()
    private var isPaymentTask = false

    class StoreViewHolder(val binding: ItemStoreChecklistBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StoreViewHolder {
        val binding = ItemStoreChecklistBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return StoreViewHolder(binding)
    }

    override fun onBindViewHolder(holder: StoreViewHolder, position: Int) {
        val store = stores[position]
        holder.binding.cbStore.text = store.name
        
        holder.binding.cbStore.setOnCheckedChangeListener(null)
        holder.binding.cbStore.isChecked = store.isSelected
        
        holder.binding.cbStore.setOnCheckedChangeListener { _, isChecked ->
            store.isSelected = isChecked
        }

        if (isPaymentTask) {
            holder.binding.tvBalance.visibility = View.VISIBLE
            val currencyFormat = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
            holder.binding.tvBalance.text = currencyFormat.format(store.balance)
        } else {
            holder.binding.tvBalance.visibility = View.GONE
        }
    }

    override fun getItemCount(): Int = stores.size

    fun updateData(newList: List<StoreSelectionModel>, isPayment: Boolean) {
        stores.clear()
        stores.addAll(newList)
        this.isPaymentTask = isPayment
        notifyDataSetChanged()
    }

    fun clearSelections() {
        stores.forEach { it.isSelected = false }
        notifyDataSetChanged()
    }
    
    fun getSelectedMerchants(): List<StoreSelectionModel> = stores.filter { it.isSelected }
}
