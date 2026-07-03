package com.fieldforce.vigilantforce.ui.checkin

import android.location.Location
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.fieldforce.vigilantforce.data.local.entities.MerchantEntity
import com.fieldforce.vigilantforce.databinding.ItemMerchantBinding
import com.fieldforce.vigilantforce.utils.LocationValidator
import java.util.*

/**
 * Adapter for displaying a list of merchants with distance calculation.
 */
class MerchantAdapter(
    var merchants: List<MerchantEntity>,
    var deviceLocation: Location?,
    private val onCheckInClick: (Long) -> Unit
) : RecyclerView.Adapter<MerchantAdapter.MerchantViewHolder>() {

    class MerchantViewHolder(val binding: ItemMerchantBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MerchantViewHolder {
        val binding = ItemMerchantBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return MerchantViewHolder(binding)
    }

    override fun onBindViewHolder(holder: MerchantViewHolder, position: Int) {
        val merchant = merchants[position]
        holder.binding.apply {
            textShopName.text = merchant.shopName
            chipStatus.text = merchant.status

            val currentLoc = deviceLocation
            if (currentLoc != null) {
                val distance = LocationValidator.calculateDistance(
                    currentLoc.latitude,
                    currentLoc.longitude,
                    merchant.latitude,
                    merchant.longitude
                )
                textDistance.text = String.format(Locale.getDefault(), "%.0f meters away", distance)
            } else {
                textDistance.text = "Calculating distance..."
            }

            buttonAction.setOnClickListener {
                onCheckInClick(merchant.id)
            }
        }
    }

    override fun getItemCount(): Int = merchants.size

    fun updateData(newMerchants: List<MerchantEntity>, newLocation: Location?) {
        this.merchants = newMerchants
        this.deviceLocation = newLocation
        notifyDataSetChanged()
    }
}
