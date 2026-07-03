package com.fieldforce.vigilantforce.ui.salesman

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.fieldforce.vigilantforce.databinding.ItemOrderInventoryBinding
import java.text.NumberFormat
import java.util.*

data class Product(
    val id: String,
    val name: String,
    val category: String,
    val unitPrice: Double,
    var quantity: Int = 0
)

class InventoryAdapter(
    private val products: List<Product>,
    private val onQuantityChanged: (Int, Double) -> Unit
) : RecyclerView.Adapter<InventoryAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemOrderInventoryBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemOrderInventoryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val product = products[position]
        val currencyFormat = NumberFormat.getCurrencyInstance(Locale("en", "IN"))

        holder.binding.apply {
            tvProductName.text = product.name
            tvSkuCategory.text = "Category: ${product.category}"
            tvUnitPrice.text = currencyFormat.format(product.unitPrice)
            tvQuantity.text = product.quantity.toString()

            btnPlus.setOnClickListener {
                product.quantity++
                tvQuantity.text = product.quantity.toString()
                calculateTotals()
            }

            btnMinus.setOnClickListener {
                if (product.quantity > 0) {
                    product.quantity--
                    tvQuantity.text = product.quantity.toString()
                    calculateTotals()
                }
            }
        }
    }

    private fun calculateTotals() {
        var totalItems = 0
        var totalAmount = 0.0
        products.forEach {
            if (it.quantity > 0) {
                totalItems += it.quantity
                totalAmount += it.quantity * it.unitPrice
            }
        }
        onQuantityChanged(totalItems, totalAmount)
    }

    override fun getItemCount(): Int = products.size
    
    fun getOrderData(): Map<String, Int> {
        return products.filter { it.quantity > 0 }.associate { it.id to it.quantity }
    }
}
