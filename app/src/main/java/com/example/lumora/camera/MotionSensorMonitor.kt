package com.example.lumora.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MotionTelemetry(
    val rollDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
    val isLevel: Boolean = true,
    val steadinessScore: Float = 0.9f
)

class MotionSensorMonitor(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gravitySensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gyroSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    private val _telemetry = MutableStateFlow(MotionTelemetry())
    val telemetry: StateFlow<MotionTelemetry> = _telemetry.asStateFlow()

    private var smoothedRoll = 0f
    private var smoothedPitch = 0f
    private var smoothedGyroMag = 0f
    private var isStarted = false

    fun start() {
        if (isStarted) return
        gravitySensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
        gyroSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
        isStarted = true
    }

    fun stop() {
        if (!isStarted) return
        sensorManager.unregisterListener(this)
        isStarted = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER -> {
                val gx = event.values[0]
                val gy = event.values[1]
                val gz = event.values[2]
                val norm = sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(0.01f)
                val nx = gx / norm
                val ny = gy / norm
                val nz = gz / norm

                // Portrait roll angle around Z axis (0 = upright)
                val rawRoll = Math.toDegrees(atan2(nx.toDouble(), ny.toDouble())).toFloat()
                // Pitch forward/backward
                val rawPitch = Math.toDegrees(atan2(nz.toDouble(), sqrt((nx * nx + ny * ny).toDouble()))).toFloat()

                val alpha = 0.22f
                smoothedRoll += alpha * (rawRoll - smoothedRoll)
                smoothedPitch += alpha * (rawPitch - smoothedPitch)

                val isLevel = abs(smoothedRoll) <= 2.2f
                _telemetry.value = _telemetry.value.copy(
                    rollDegrees = smoothedRoll,
                    pitchDegrees = smoothedPitch,
                    isLevel = isLevel
                )
            }

            Sensor.TYPE_GYROSCOPE -> {
                val wx = event.values[0]
                val wy = event.values[1]
                val wz = event.values[2]
                val mag = sqrt(wx * wx + wy * wy + wz * wz)
                smoothedGyroMag = 0.7f * smoothedGyroMag + 0.3f * mag
                // rad/s below 0.06 is very steady; above 0.45 is moving
                val score = (1f - (smoothedGyroMag / 0.45f)).coerceIn(0f, 1f)
                _telemetry.value = _telemetry.value.copy(steadinessScore = score)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
