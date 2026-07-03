package com.fieldforce.vigilantforce.ui.map

import android.app.Activity
import android.content.Intent
import android.location.Geocoder
import android.os.Bundle
import android.util.Log
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.fieldforce.vigilantforce.R
import com.fieldforce.vigilantforce.databinding.ActivityMapPickerBinding
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

class MapPickerActivity : AppCompatActivity(), OnMapReadyCallback {

    private lateinit var binding: ActivityMapPickerBinding
    private lateinit var googleMap: GoogleMap

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMapPickerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val mapFragment = supportFragmentManager
            .findFragmentById(R.id.mapFragment) as SupportMapFragment
        mapFragment.getMapAsync(this)

        setupSearch()

        binding.btnConfirmPin.setOnClickListener {
            val centerTargetLatLng = googleMap.cameraPosition.target
            val resultIntent = Intent().apply {
                putExtra(EXTRA_LATITUDE, centerTargetLatLng.latitude)
                putExtra(EXTRA_LONGITUDE, centerTargetLatLng.longitude)
            }
            setResult(Activity.RESULT_OK, resultIntent)
            finish()
        }
    }

    private fun setupSearch() {
        binding.btnSearchAddress.setOnClickListener {
            performSearch()
        }

        binding.etMapSearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                performSearch()
                true
            } else {
                false
            }
        }
    }

    private fun performSearch() {
        val query = binding.etMapSearch.text.toString().trim()
        if (query.isEmpty()) {
            Toast.makeText(this, "Please enter a location to search.", Toast.LENGTH_SHORT).show()
            return
        }

        // Execute Geocoder on background IO thread
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val geocoder = Geocoder(this@MapPickerActivity)
                @Suppress("DEPRECATION")
                val addresses = geocoder.getFromLocationName(query, 1)
                
                withContext(Dispatchers.Main) {
                    if (!addresses.isNullOrEmpty()) {
                        val address = addresses[0]
                        val targetLatLng = LatLng(address.latitude, address.longitude)
                        // Smoothly fly the Google Map viewport camera straight to that target coordinate location
                        googleMap.animateCamera(CameraUpdateFactory.newLatLngZoom(targetLatLng, 16f))
                    } else {
                        Toast.makeText(this@MapPickerActivity, "Location not found.", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: IOException) {
                withContext(Dispatchers.Main) {
                    Log.e("VigilantForce_Maps", "Geocoder Error: ${e.message}")
                    Toast.makeText(this@MapPickerActivity, "Search error. Please check your connection.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onMapReady(map: GoogleMap) {
        googleMap = map
        
        // Initial Viewport: Default landmark
        val defaultLocation = LatLng(27.1767, 78.0081)
        googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(defaultLocation, 15f))
        
        googleMap.uiSettings.apply {
            isZoomControlsEnabled = true
            isMyLocationButtonEnabled = true
            isCompassEnabled = true
        }
    }

    companion object {
        const val EXTRA_LATITUDE = "selected_latitude"
        const val EXTRA_LONGITUDE = "selected_longitude"
    }
}
