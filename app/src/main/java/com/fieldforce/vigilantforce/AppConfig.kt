package com.fieldforce.vigilantforce

/**
 * Global configuration for the application development lifecycle.
 */
object AppConfig {
    /**
     * Set to true to isolate the app from Firebase/Google Play Services.
     * When true, the app uses a purely local Room-based data layer and mock authentication.
     */
    const val MOCK_NETWORK_MODE = false
}
