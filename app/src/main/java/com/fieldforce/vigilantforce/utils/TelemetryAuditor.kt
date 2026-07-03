package com.fieldforce.vigilantforce.utils

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Monitors device sensors to verify agent activity and prevent fraud.
 */
class TelemetryAuditor : SensorEventListener {

    private var activityScore = 0.0
    private var lastResetTimestamp = System.currentTimeMillis()
    private var lastMotionTimestamp = System.currentTimeMillis()

    // Thresholds
    private val ACCEL_NOISE_THRESHOLD = 0.5 // m/s^2 deviation from gravity
    private val GYRO_NOISE_THRESHOLD = 0.1  // rad/s
    private val WINDOW_DURATION_MS = 5000L  // 5-second aggregation window

    override fun onSensorChanged(event: SensorEvent?) {
        event?.let {
            val x = it.values[0]
            val y = it.values[1]
            val z = it.values[2]
            val magnitude = sqrt((x * x + y * y + z * z).toDouble())

            val delta: Double = when (it.sensor.type) {
                Sensor.TYPE_ACCELEROMETER -> abs(magnitude - SensorManager.GRAVITY_EARTH.toDouble())
                Sensor.TYPE_GYROSCOPE -> magnitude
                else -> 0.0
            }

            val threshold = if (it.sensor.type == Sensor.TYPE_ACCELEROMETER) ACCEL_NOISE_THRESHOLD else GYRO_NOISE_THRESHOLD

            // If sensor delta exceeds noise floor, record as motion
            if (delta > threshold) {
                activityScore += delta
                lastMotionTimestamp = System.currentTimeMillis()
            }

            // Aggregate score over 5-second windows
            if (System.currentTimeMillis() - lastResetTimestamp > WINDOW_DURATION_MS) {
                activityScore = 0.0
                lastResetTimestamp = System.currentTimeMillis()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    /**
     * Checks if the agent has shown movement in the last 30 seconds.
     */
    fun isAgentMoving(): Boolean {
        val timeSinceLastMotion = System.currentTimeMillis() - lastMotionTimestamp
        return timeSinceLastMotion < 30000L
    }

    /**
     * Returns the current aggregated activity score.
     */
    fun getActivityScore(): Double = activityScore
}
