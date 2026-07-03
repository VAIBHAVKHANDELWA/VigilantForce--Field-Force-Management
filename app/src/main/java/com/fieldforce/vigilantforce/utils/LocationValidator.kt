package com.fieldforce.vigilantforce.utils

import android.location.Location
import android.os.Build

/**
 * Custom exception thrown when a mock location is detected.
 */
class MockLocationException(message: String) : SecurityException(message)

object LocationValidator {

    private const val EARTH_RADIUS_METERS = 6371000.0

    /**
     * Calculates the great-circle distance between two points on a sphere
     * using the Haversine formula.
     *
     * @param startLat Latitude of the starting point.
     * @param startLng Longitude of the starting point.
     * @param endLat Latitude of the destination point.
     * @param endLng Longitude of the destination point.
     * @return The distance between the two points in meters.
     */
    fun calculateDistance(
        startLat: Double,
        startLng: Double,
        endLat: Double,
        endLng: Double
    ): Double {
        val dLat = Math.toRadians(endLat - startLat)
        val dLng = Math.toRadians(endLng - startLng)

        val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
                Math.cos(Math.toRadians(startLat)) * Math.cos(Math.toRadians(endLat)) *
                Math.sin(dLng / 2) * Math.sin(dLng / 2)

        val c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))

        return EARTH_RADIUS_METERS * c
    }

    /**
     * Validates the authenticity of the provided [Location].
     *
     * Scans for developer mock location providers or simulated coordinates.
     * Throws [MockLocationException] if the location is found to be simulated.
     *
     * @param location The Android Location object to be validated.
     * @throws MockLocationException if mock provider is detected.
     */
    @Throws(MockLocationException::class)
    fun validateLocationAuthenticity(location: Location) {
        val isMock = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            location.isMock
        } else {
            @Suppress("DEPRECATION")
            location.isFromMockProvider
        }

        if (isMock) {
            throw MockLocationException("GPS Spoofing Detected: The application does not permit simulated locations.")
        }
    }
}
